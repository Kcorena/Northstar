package com.kcorena.gpsjoystick.location

import android.os.Process
import android.os.SystemClock
import com.kcorena.gpsjoystick.domain.LocationState
import com.kcorena.gpsjoystick.domain.MovementEngine
import com.kcorena.gpsjoystick.domain.RouteEngine
import java.io.File
import kotlin.math.roundToInt

object RootLocationDaemonMain {
    private const val TickMillis = 200L

    @JvmStatic
    fun main(arguments: Array<String>) {
        require(Process.myUid() == 0) { "root daemon must run as UID 0" }
        val directory = File(arguments.single())
        val controlFile = File(directory, "control")
        val stateFile = File(directory, "state")
        val errorFile = File(directory, "error")
        val pidFile = File(directory, "pid")
        val repositionFile = File(directory, "reposition")
        val routeFile = File(directory, "route")
        pidFile.writeText(Process.myPid().toString())
        errorFile.writeText("")

        var snapshot = DaemonSnapshot.decode(stateFile.readText())
            ?: error("missing initial daemon state")
        var state = snapshot.toLocationState()
        var appliedControlGeneration = snapshot.appliedControlGeneration
        var appliedRepositionGeneration = DaemonReposition
            .decode(repositionFile.readText())
            ?.generation
            ?: 0L
        var providersPrepared = false
        val initialRoute = DaemonRoute.decode(routeFile.readText())
        var appliedRouteGeneration = initialRoute?.generation ?: 0L
        var routeWaypoints = if (initialRoute?.active == true) {
            initialRoute.waypoints
        } else {
            emptyList()
        }
        var routeWaypointIndex = 0
        var completedRoute = 0L

        try {
            while (true) {
                val tickStarted = SystemClock.elapsedRealtime()
                val control = DaemonControl.decode(controlFile.readText())
                if (control != null && control.generation > appliedControlGeneration) {
                    appliedControlGeneration = control.generation
                    state = state.copy(
                        bearingDegrees = LocationState.normalizeBearing(control.bearingDegrees),
                        configuredSpeedMetersPerSecond = (control.speedMetersPerSecond * 2.0)
                            .roundToInt().coerceIn(1, 10) / 2.0,
                        running = control.enabled && control.running,
                        simulationEnabled = control.enabled,
                    )
                }
                val route = DaemonRoute.decode(routeFile.readText())
                if (route != null && route.generation > appliedRouteGeneration) {
                    appliedRouteGeneration = route.generation
                    if (!route.active && routeWaypoints.isNotEmpty()) state = state.copy(running = false)
                    completedRoute = 0L
                    routeWaypoints = if (route.active) route.waypoints else emptyList()
                    routeWaypointIndex = 0
                }
                val reposition = DaemonReposition.decode(repositionFile.readText())
                if (reposition != null && reposition.generation > appliedRepositionGeneration) {
                    appliedRepositionGeneration = reposition.generation
                    state = state.copy(
                        point = reposition.point,
                        wallTimeMillis = System.currentTimeMillis(),
                        elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos(),
                        generation = state.generation + 1,
                    )
                }

                if (!state.simulationEnabled) break
                if (!providersPrepared) {
                    RootLocationCommands.prepare.forEach(::requireCommandSuccess)
                    providersPrepared = true
                }

                val nowElapsed = SystemClock.elapsedRealtimeNanos()
                val nowWall = System.currentTimeMillis()
                if (routeWaypoints.isNotEmpty()) {
                    val progress = RouteEngine.advance(
                        previous = state,
                        waypoints = routeWaypoints,
                        nextWaypointIndex = routeWaypointIndex,
                        nowElapsedRealtimeNanos = nowElapsed,
                        nowWallTimeMillis = nowWall,
                    )
                    state = progress.state
                    routeWaypointIndex = progress.nextWaypointIndex
                    if (progress.finished) {
                        completedRoute = appliedRouteGeneration
                        routeWaypoints = emptyList()
                    }
                } else if (completedRoute == 0L) {
                    state = MovementEngine.advance(state, nowElapsed, nowWall)
                }
                RootLocationCommands.publish(state.toLocationSample()).forEach(::requireCommandSuccess)
                // Do not step past the endpoint while the UI acknowledges completion.
                if (completedRoute != 0L) state = state.copy(running = false)
                snapshot = DaemonSnapshot.from(state, appliedControlGeneration).copy(completedRoute = completedRoute)
                stateFile.writeText(snapshot.encode())

                val remaining = TickMillis - (SystemClock.elapsedRealtime() - tickStarted)
                if (remaining > 0L) Thread.sleep(remaining)
            }
        } catch (error: Throwable) {
            errorFile.writeText(error.message ?: error.javaClass.simpleName)
        } finally {
            if (providersPrepared) {
                RootLocationCommands.stop.forEach { runCommand(it) }
            }
            state = state.copy(simulationEnabled = false, running = false)
            stateFile.writeText(DaemonSnapshot.from(state, appliedControlGeneration).encode())
            pidFile.writeText("")
        }
    }

    private fun requireCommandSuccess(command: String) {
        val result = runCommand(command)
        check(result.exitCode == 0) {
            "location command failed (${result.exitCode}): ${result.output.ifBlank { command }}"
        }
    }

    private fun runCommand(command: String): RootCommandResult {
        val parts = command.split(' ')
        val process = ProcessBuilder(listOf("/system/bin/cmd") + parts.drop(1))
            .redirectErrorStream(true)
            .start()
        val output = process.inputStream.bufferedReader().use { it.readText() }
        return RootCommandResult(process.waitFor(), output.trim())
    }
}
