package com.kcorena.gpsjoystick.location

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
        throw RootCommandException("root 守护进程启动超时")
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

        repeat(15) {
            if (storage.pidFile.readText().trim().isEmpty()) {
                disconnect()
                return
            }
            Thread.sleep(100L)
        }

        val session = rootSession ?: openRootSession().also { rootSession = it }
        RootLocationCommands.stop.forEach { command ->
            try {
                session.execute(command)
            } catch (_: Exception) {
                // The daemon may already have removed the providers.
            }
        }
        val pidPath = shellQuote(storage.pidFile.absolutePath)
        session.execute("if [ -s $pidPath ]; then kill \"\$(cat $pidPath)\" 2>/dev/null || true; fi")
        storage.pidFile.writeText("")
        storage.writeSnapshot(
            DaemonSnapshot.from(current.withSimulationEnabled(false), latestControlGeneration),
        )
        disconnect()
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
        val session = RootShellSession.open()
        val identity = try {
            session.execute("id -u")
        } catch (failure: Exception) {
            session.close()
            if (failure is RootCommandException) throw failure
            throw RootCommandException("Magisk 拒绝了 root 请求，请授权 Northstar 后重试")
        }
        if (identity.exitCode != 0 || identity.output.lineSequence().lastOrNull() != "0") {
            session.close()
            throw RootCommandException("未获得 root 权限，请在 Magisk 中授权 Northstar")
        }
        return session
    }

    private fun RootShellSession.requireSuccess(command: String) {
        val result = execute(command)
        if (result.exitCode != 0) {
            throw RootCommandException(result.output.ifBlank { "root 守护进程命令执行失败" })
        }
    }

    private fun shellQuote(value: String): String = "'${value.replace("'", "'\\''")}'"
}
