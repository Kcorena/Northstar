package com.kcorena.gpsjoystick.location

import android.os.Process
import android.os.SystemClock
import com.kcorena.gpsjoystick.domain.LocationState
import com.kcorena.gpsjoystick.domain.MovementEngine
import com.kcorena.gpsjoystick.domain.RouteWalk
import com.kcorena.gpsjoystick.domain.WalkStatus
import com.kcorena.gpsjoystick.domain.WalkPlan
import java.io.File
import kotlin.math.roundToInt

object RootLocationDaemonMain {
    private const val TickMillis = 200L

    @JvmStatic
    fun main(arguments: Array<String>) {
        require(Process.myUid() == 0) { "root daemon must run as UID 0" }
        val directory = File(arguments.first())
        val controlFile = File(directory, "control")
        val stateFile = File(directory, "state")
        val errorFile = File(directory, "error")
        val pidFile = File(directory, "pid")
        val repositionFile = File(directory, "reposition")
        val routeFile = File(directory, "route")
        val fixDeadline = File(directory, "device-fix-until")
        val fixReady = File(directory, "device-fix-ready")
        var releasedFor = ""
        pidFile.writeText(Process.myPid().toString())
        errorFile.writeText("")

        var snapshot = DaemonSnapshot.decode(stateFile.readText())
            ?: error("missing initial daemon state")
        var state = snapshot.toLocationState()
        var appliedControlGeneration = snapshot.appliedControlGeneration
        // A new request can arrive while Android is waiting for root access.
        var appliedRepositionGeneration = arguments.getOrNull(1)?.toLongOrNull()
            ?: DaemonReposition.decode(repositionFile.readText())?.generation ?: 0L
        var providersPrepared = false
        val initialRoute = DaemonRoute.decode(routeFile.readText())
        var appliedRouteGeneration = initialRoute?.generation ?: 0L
        fun DaemonRoute.walk() = if (active && waypoints.isNotEmpty()) RouteWalk(origin ?: state.point, waypoints) else null
        var walk = initialRoute?.walk()
        var plan = initialRoute?.plan ?: WalkPlan()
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
                if (!state.simulationEnabled) break
                // Let Android obtain a fix without restarting the foreground service
                // or overlay. The deadline also covers a lost UI process.
                val request = if (fixDeadline.exists()) fixDeadline.readText() else ""
                if (waitingForDevice(request, tickStarted)) {
                    if (providersPrepared) {
                        RootLocationCommands.stop.forEach(::requireCommandSuccess)
                        providersPrepared = false
                    }
                    // The requester must subscribe AFTER both remove calls have completed.
                    if (request != releasedFor) {
                        fixReady.writeText(request)
                        releasedFor = request
                    }
                    state = state.copy(elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos())
                    Thread.sleep(TickMillis)
                    continue
                }
                val route = DaemonRoute.decode(routeFile.readText())
                if (route != null && route.generation > appliedRouteGeneration) {
                    appliedRouteGeneration = route.generation
                    if (!route.active && walk != null) state = state.copy(running = false)
                    completedRoute = 0L
                    walk = route.walk()
                }
                if (route != null && route.generation == appliedRouteGeneration) plan = route.plan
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

                if (!providersPrepared) {
                    providersPrepared = true
                    RootLocationCommands.prepare.forEach(::requireCommandSuccess)
                }

                val nowElapsed = SystemClock.elapsedRealtimeNanos()
                val nowWall = System.currentTimeMillis()
                if (walk != null) {
                    state = walk.tick(state, plan, nowElapsed, nowWall)
                    if (walk.finished) {
                        completedRoute = appliedRouteGeneration
                        walk = null
                    }
                } else if (completedRoute == 0L) {
                    state = MovementEngine.advance(state, nowElapsed, nowWall)
                }
                RootLocationCommands.publish(state.toLocationSample()).forEach(::requireCommandSuccess)
                // Do not step past the endpoint while the UI acknowledges completion.
                if (completedRoute != 0L) state = state.copy(running = false)
                snapshot = DaemonSnapshot.from(state, appliedControlGeneration).copy(
                    completedRoute = completedRoute,
                    currentRoute = if (walk != null) appliedRouteGeneration else 0L,
                    walkStatus = walk?.status ?: WalkStatus(),
                )
                stateFile.writeText(snapshot.encode())

                val remaining = TickMillis - (SystemClock.elapsedRealtime() - tickStarted)
                if (remaining > 0L) Thread.sleep(remaining)
            }
        } catch (error: Throwable) {
            errorFile.writeText(error.message ?: error.javaClass.simpleName)
        } finally {
            if (providersPrepared) {
                val failed = RootLocationCommands.stop.map { command ->
                    runCatching { runCommand(command).exitCode == 0 }.getOrDefault(false)
                }.any { !it }
                if (failed && errorFile.readText().isBlank()) errorFile.writeText("Mock provider cleanup failed")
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
