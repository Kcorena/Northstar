package com.kcorena.gpsjoystick.location

import com.kcorena.gpsjoystick.R
import android.content.Context
import com.kcorena.gpsjoystick.domain.LocationState
import com.kcorena.gpsjoystick.domain.GeoPoint
import java.util.concurrent.atomic.AtomicLong
import com.kcorena.gpsjoystick.domain.WalkPlan

class RootDaemonClient(context: Context) {
    val storage = RootDaemonStorage(context.filesDir)
    private val sourceApk = context.applicationInfo.sourceDir
    private val controlGeneration = AtomicLong(
        maxOf(storage.readSnapshot()?.appliedControlGeneration ?: 0L,
            DaemonControl.decode(storage.controlFile.readText())?.generation ?: 0L) + 1L,
    )
    private val repositionGeneration = AtomicLong(
        (DaemonReposition.decode(storage.repositionFile.readText())?.generation ?: 0L) + 1L,
    )
    @Volatile
    private var sessionBaseline = repositionGeneration.get() - 1L
    private val routeGeneration = AtomicLong(
        (DaemonRoute.decode(storage.routeFile.readText())?.generation ?: 0L) + 1L,
    )
    @Volatile
    var latestControlGeneration: Long = 0L
        private set
    private var rootSession: RootShellSession? = null

    fun start(initialState: LocationState) {
        storage.clearError()
        storage.setFixDeadline(0)
        storage.writeInitialState(DaemonSnapshot.from(initialState))
        updateControls(initialState.copy(simulationEnabled = true))

        val session = openRootSession().also { rootSession = it }
        val pid = shellQuote(storage.pidFile.absolutePath)
        val apk = shellQuote(sourceApk)
        val directory = shellQuote(storage.directory.absolutePath)
        val className = RootLocationDaemonMain::class.java.name
        val command = "if [ -s $pid ] && kill -0 \"\$(cat $pid)\" 2>/dev/null; then " +
            "echo already-running; else CLASSPATH=$apk nohup app_process /system/bin $className " +
            "$directory $sessionBaseline >/dev/null 2>&1 & echo started; fi"
        session.requireSuccess(command)

        repeat(30) {
            val snapshot = storage.readSnapshot()
            if (snapshot?.enabled == true && storage.pidFile.readText().trim().isNotEmpty()) return
            storage.readError()?.let { throw RootCommandException(it) }
            Thread.sleep(100L)
        }
        throw RootCommandException(R.string.daemon_timeout)
    }

    @Synchronized
    fun updateControls(state: LocationState) {
        val generation = controlGeneration.getAndIncrement()
        storage.writeControl(
            DaemonControl(
                generation = generation,
                enabled = state.simulationEnabled,
                running = state.running,
                bearingDegrees = state.bearingDegrees,
                speedMetersPerSecond = state.configuredSpeedMetersPerSecond,
            ),
        )
        latestControlGeneration = generation
    }

    fun readSnapshot(): DaemonSnapshot? = storage.readSnapshot()

    // The daemon reads controls before the reposition file on every tick.
    // Acknowledging a later control guarantees it also read the new position.
    @Volatile
    var repositionFence = 0L
        private set

    @Synchronized
    fun reposition(state: LocationState) {
        storage.writeReposition(
            DaemonReposition(
                generation = repositionGeneration.getAndIncrement(),
                point = state.point,
            ),
        )
        updateControls(state)
        repositionFence = latestControlGeneration
    }

    fun startRoute(points: List<GeoPoint>, plan: WalkPlan): Long {
        val generation = routeGeneration.getAndIncrement()
        updatePlan(generation, points, plan)
        return generation
    }

    fun updatePlan(id: Long, points: List<GeoPoint>, plan: WalkPlan) {
        storage.writeRoute(DaemonRoute(id, true, points.drop(1), points.first(), plan))
    }

    fun cancelRoute() {
        storage.writeRoute(
            DaemonRoute(
                generation = routeGeneration.getAndIncrement(),
                active = false,
                waypoints = emptyList(),
            ),
        )
    }

    fun stop() {
        sessionBaseline = repositionGeneration.get() - 1L
        val current = storage.readSnapshot()?.toLocationState()
            ?: LocationState(point = com.kcorena.gpsjoystick.domain.GeoPoint(0.0, 0.0))
        updateControls(current.withSimulationEnabled(false))

        for (attempt in 1..25) {
            if (storage.pidFile.readText().isBlank()) break
            Thread.sleep(100L)
        }

        val session = rootSession ?: openRootSession().also { rootSession = it }
        val pid = storage.pidFile.readText().trim().toIntOrNull()
        if (pid != null && pid > 1) {
            // Never signal a recycled PID. A late daemon is asked to stop again
            // via the control file on retry.
            val alive = session.execute("kill -0 $pid 2>/dev/null")
            if (alive.exitCode == 0) throw RootCommandException(R.string.daemon_running)
            storage.pidFile.writeText("")
        }
        verifyProviders(session::execute)
        val last = readSnapshot()?.toLocationState() ?: current
        storage.writeSnapshot(DaemonSnapshot.from(last.withSimulationEnabled(false), latestControlGeneration))
        storage.clearError()
    }

    fun recordFailedStart(state: LocationState) {
        sessionBaseline = repositionGeneration.get() - 1L
        val stopped = state.withSimulationEnabled(false)
        updateControls(stopped)
        if (storage.pidFile.readText().trim().isEmpty()) {
            storage.writeSnapshot(DaemonSnapshot.from(stopped, latestControlGeneration))
        }
    }

    fun disconnect() {
        rootSession?.close()
        rootSession = null
    }

    private fun openRootSession(): RootShellSession {
        val session = try {
            RootShellSession.open()
        } catch (_: java.io.IOException) {
            throw RootCommandException(R.string.root_unavailable)
        }
        val identity = try {
            session.execute("id -u")
        } catch (failure: Exception) {
            session.close()
            if (failure is RootCommandException) throw failure
            throw RootCommandException(R.string.root_denied)
        }
        if (identity.exitCode != 0 || identity.output.lineSequence().lastOrNull() != "0") {
            session.close()
            throw RootCommandException(R.string.grant_root)
        }
        return session
    }

    private fun RootShellSession.requireSuccess(command: String) {
        val result = execute(command)
        if (result.exitCode != 0) {
            throw RootCommandException(R.string.command_failed, result.output.takeIf { it.isNotBlank() })
        }
    }

    private fun shellQuote(value: String): String = "'${value.replace("'", "'\\''")}'"
}
