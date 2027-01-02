package com.kcorena.gpsjoystick.location

import com.kcorena.gpsjoystick.AppLanguage
import com.kcorena.gpsjoystick.tr
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.os.SystemClock
import com.kcorena.gpsjoystick.MainActivity
import com.kcorena.gpsjoystick.NorthstarApplication
import com.kcorena.gpsjoystick.R
import com.kcorena.gpsjoystick.SessionMode
import com.kcorena.gpsjoystick.ui.JoystickOverlayController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LocationPublishingService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var app: NorthstarApplication
    private val daemon by lazy { app.daemonClient }
    private var androidMode = false
    private var synchronizationJob: Job? = null
    @Volatile private var explicitStop = false
    private var retainErrorOnDestroy = false
    private lateinit var overlay: JoystickOverlayController

    override fun onCreate() {
        super.onCreate()
        app = application as NorthstarApplication
        androidMode = app.usesAndroid
        overlay = JoystickOverlayController(this, app)
        serviceScope.launch(Dispatchers.Main.immediate) {
            app.controller.state.collect { state ->
                overlay.updateState(state.bearingDegrees, state.running)
            }
        }
        serviceScope.launch(Dispatchers.Main.immediate) {
            app.activeRoute.collect { overlay.updateRoute(it.isNotEmpty()) }
        }
        serviceScope.launch(Dispatchers.Main.immediate) {
            app.foregroundDialogs.collect { overlay.coveredByDialog(it > 0) }
        }
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        serviceScope.launch(Dispatchers.Main.immediate) {
            androidx.compose.runtime.snapshotFlow { AppLanguage.locale }.drop(1).collect {
                overlay.refreshLanguage()
                createNotificationChannel()
                getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification())
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP || app.sessionMode == SessionMode.STOPPING) {
            requestExplicitStop()
            return START_NOT_STICKY
        }
        if (explicitStop || app.sessionMode != SessionMode.ON) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        when (intent?.action) {
            ACTION_START, ACTION_SHOW_OVERLAY -> overlay.show()
            ACTION_HIDE_OVERLAY -> overlay.hide()
        }
        if (synchronizationJob?.isActive != true && !explicitStop) {
            app.controller.setSimulationEnabled(true)
            if (androidMode) startAndroidPublishing() else startSynchronization()
        }
        return if (androidMode) START_NOT_STICKY else START_STICKY
    }

    override fun onDestroy() {
        overlay.hide()
        serviceScope.cancel()
        if (!androidMode && !explicitStop) daemon.disconnect()
        if (!retainErrorOnDestroy && !explicitStop) {
            if (androidMode) {
                app.cancelRoute()
                app.controller.setSimulationEnabled(false)
                app.controller.setExternalAuthority(false)
                app.updateDeliveryStatus(stopAndroidPublishing())
            } else app.updateDeliveryStatus(DeliveryStatus.Inactive)
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startAndroidPublishing() {
        app.updateDeliveryStatus(DeliveryStatus.Starting)
        app.controller.setExternalAuthority(true)
        synchronizationJob = serviceScope.launch(Dispatchers.Main.immediate) {
            try {
                while (isActive && !explicitStop && app.sessionMode == SessionMode.ON) {
                    val start = SystemClock.elapsedRealtime()
                    val deadline = app.requestedFix
                    if (deadline > start && deadline - start <= FIX_WINDOW_MS) {
                        if (deadline != app.releasedFix) {
                            withContext(Dispatchers.IO) { app.mockProviders.release() }
                            app.releasedFix = deadline
                        }
                    } else {
                        val sample = app.advanceAndroidLocation()
                        withContext(Dispatchers.IO) {
                            synchronized(app.mockProviders) {
                                if (isActive && !explicitStop) app.mockProviders.publish(sample)
                            }
                        }
                        if (!explicitStop && app.sessionMode == SessionMode.ON) {
                            app.updateDeliveryStatus(DeliveryStatus.Publishing)
                        }
                    }
                    delay((200L - (SystemClock.elapsedRealtime() - start)).coerceAtLeast(1L))
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                if (explicitStop) return@launch
                retainErrorOnDestroy = true
                app.updateDeliveryStatus(DeliveryStatus.Stopping)
                overlay.hide()
                app.cancelRoute()
                app.controller.setSimulationEnabled(false)
                app.controller.setExternalAuthority(false)
                val cleanup = withContext(Dispatchers.IO) { stopAndroidPublishing() }
                if (explicitStop) return@launch
                val reason = if (error is SecurityException) R.string.mock_permission else R.string.mock_failed
                app.updateDeliveryStatus(if (cleanup is DeliveryStatus.StopFailed) cleanup else DeliveryStatus.Error(reason))
                stopSelf()
            }
        }
    }

    private fun stopAndroidPublishing(): DeliveryStatus {
        app.requestedFix = 0
        app.releasedFix = 0
        return try {
            app.mockProviders.release()
            val state = app.controller.state.value.withSimulationEnabled(false)
            app.daemonStorage.writeSnapshot(DaemonSnapshot.from(state))
            app.rememberMode(SessionMode.OFF)
            DeliveryStatus.Inactive
        } catch (error: Exception) {
            app.rememberMode(SessionMode.FAILED)
            DeliveryStatus.StopFailed(if (error is SecurityException) R.string.mock_retry else R.string.stop_failed)
        }
    }

    private fun startSynchronization() {
        app.updateDeliveryStatus(DeliveryStatus.Starting)
        app.controller.setExternalAuthority(true)
        synchronizationJob = serviceScope.launch {
            try {
                daemon.start(app.controller.state.value)
                if (explicitStop || !isActive) return@launch
                app.updateDeliveryStatus(DeliveryStatus.Publishing)

                var writing = false
                launch(Dispatchers.Main.immediate) {
                    app.controller.state
                        .map {
                            ControlValues(
                                enabled = it.simulationEnabled,
                                running = it.running,
                                bearing = it.bearingDegrees,
                                speed = it.configuredSpeedMetersPerSecond,
                            )
                        }
                        .distinctUntilChanged()
                        .collect {
                            writing = true
                            val requested = app.controller.state.value
                            withContext(Dispatchers.IO) { daemon.updateControls(requested) }
                            writing = false
                        }
                }

                while (isActive) {
                    daemon.storage.readError()?.let { throw RootCommandException(it) }
                    daemon.readSnapshot()?.let { snapshot ->
                        // A tick can predate a drag even before the command writer wakes up.
                        // Only a live route can supply a new heading or finish a walk.
                        withContext(Dispatchers.Main.immediate) {
                            if (!snapshot.includesTeleport(daemon.repositionFence)) return@withContext
                            app.updateWalkStatus(snapshot.currentRoute, snapshot.walkStatus)
                            app.finishIfCurrent(snapshot.completedRoute)
                            app.controller.applyTick(
                                snapshot.toLocationState(),
                                routeActive = app.activeRoute.value.isNotEmpty(),
                                acknowledged = !writing && snapshot.appliedControlGeneration >= daemon.latestControlGeneration,
                            )
                        }
                    }
                    delay(200L)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                daemon.disconnect()
                retainErrorOnDestroy = true
                withContext(Dispatchers.Main.immediate) { app.cancelRoute() }
                app.controller.setSimulationEnabled(false)
                app.controller.setExternalAuthority(false)
                try {
                    daemon.recordFailedStart(app.controller.state.value)
                    if (daemon.storage.pidFile.readText().isBlank()) app.rememberMode(SessionMode.OFF)
                } catch (_: Exception) {
                    // Preserve the original startup or synchronization error.
                }
                app.updateDeliveryStatus(
                    DeliveryStatus.Error((error as? RootCommandException)?.reason ?: R.string.service_failed, error.message),
                )
                stopSelf()
            }
        }
    }

    private fun requestExplicitStop() {
        if (explicitStop) return
        explicitStop = true
        overlay.hide()
        app.updateDeliveryStatus(DeliveryStatus.Stopping)
        synchronizationJob?.cancel()
        app.controller.setSimulationEnabled(false)
        serviceScope.launch {
            synchronizationJob?.join()
            val result = if (androidMode) stopAndroidPublishing() else try {
                daemon.stop()
                app.rememberMode(SessionMode.OFF)
                DeliveryStatus.Inactive
            } catch (e: Exception) {
                app.rememberMode(SessionMode.FAILED)
                val failure = e as? RootCommandException
                DeliveryStatus.StopFailed(failure?.reason ?: R.string.stop_failed, failure?.message)
            } finally {
                daemon.disconnect()
            }
            withContext(Dispatchers.Main.immediate) {
                app.controller.setExternalAuthority(false)
                app.controller.setSimulationEnabled(false)
                stopSelf()
                app.updateDeliveryStatus(result)
            }
        }
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            tr(R.string.channel),
            NotificationManager.IMPORTANCE_LOW,
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification() = android.app.Notification.Builder(this, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_stat_northstar)
        .setContentTitle(tr(R.string.notification_title))
        .setContentText(tr(R.string.notification_body))
        .setOngoing(true)
        .setContentIntent(
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            ),
        )
        .build()

    private data class ControlValues(
        val enabled: Boolean,
        val running: Boolean,
        val bearing: Double,
        val speed: Double,
    )

    companion object {
        const val ACTION_START = "com.kcorena.gpsjoystick.action.START_PUBLISHING"
        const val ACTION_STOP = "com.kcorena.gpsjoystick.action.STOP_PUBLISHING"
        const val ACTION_SHOW_OVERLAY = "com.kcorena.gpsjoystick.action.SHOW_OVERLAY"
        const val ACTION_HIDE_OVERLAY = "com.kcorena.gpsjoystick.action.HIDE_OVERLAY"
        private const val CHANNEL_ID = "virtual_location"
        private const val NOTIFICATION_ID = 1001
    }
}
