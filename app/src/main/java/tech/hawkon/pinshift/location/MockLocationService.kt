package tech.hawkon.pinshift.location

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import tech.hawkon.pinshift.MainActivity
import tech.hawkon.pinshift.PinShiftApplication
import tech.hawkon.pinshift.R
import java.util.Locale

/**
 * Keeps the process alive while a simulated location is active and exposes a
 * notification with an immediate stop action. Actual location writes live in
 * [MockLocationRuntime]; this service only owns the foreground lifecycle.
 */
class MockLocationService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var serviceSessionId = 0L
    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF && app.runtime.isRunning) {
                app.runtime.stop()
            }
        }
    }
    private val app: PinShiftApplication
        get() = application as PinShiftApplication

    override fun onCreate() {
        super.onCreate()
        createChannel()
        ContextCompat.registerReceiver(
            this,
            screenOffReceiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        serviceScope.launch {
            app.runtime.state
                .map { Triple(it.running, it.placeName, it.point) }
                .distinctUntilChanged()
                .collect { (running, name, point) ->
                    if (running) {
                        val manager = getSystemService(NotificationManager::class.java)
                        manager?.notify(NOTIFICATION_ID, buildNotification(name, point))
                    }
                    // Coordinate updates arrive every 200 ms while moving;
                    // keep the ongoing notification readable and cheap.
                    delay(1_000L)
                }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            app.runtime.stop()
            stopSelf()
            return START_NOT_STICKY
        }
        if (!app.runtime.isRunning) {
            stopSelf()
            return START_NOT_STICKY
        }
        serviceSessionId = app.runtime.currentSessionId
        val state = app.runtime.state.value
        val notification = buildNotification(state.placeName, state.point)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
        } else {
            @Suppress("DEPRECATION")
            startForeground(NOTIFICATION_ID, notification)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        serviceScope.cancel()
        try {
            unregisterReceiver(screenOffReceiver)
        } catch (_: Throwable) {
            // Receiver may not have been registered if creation failed.
        }
        val sessionId = serviceSessionId
        serviceSessionId = 0L
        if (app.runtime.isRunning && app.runtime.currentSessionId == sessionId) {
            app.runtime.stop()
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.notification_channel_description)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(placeName: String, point: tech.hawkon.pinshift.core.model.GeoPoint?): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val openPending = PendingIntent.getActivity(
            this,
            1,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = Intent(this, MockLocationService::class.java).setAction(ACTION_STOP)
        val stopPending = PendingIntent.getService(
            this,
            2,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = if (point != null) {
            getString(
                R.string.notification_text,
                placeName.ifBlank { getString(R.string.notification_unnamed) },
                point.latitude,
                point.longitude,
            )
        } else {
            getString(R.string.notification_preparing)
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_pinshift)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openPending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(R.drawable.ic_stat_pinshift, getString(R.string.notification_stop), stopPending)
            .build()
    }

    companion object {
        const val ACTION_START = "tech.hawkon.pinshift.action.START_MOCK"
        const val ACTION_STOP = "tech.hawkon.pinshift.action.STOP_MOCK"
        private const val CHANNEL_ID = "mock_location"
        private const val NOTIFICATION_ID = 4101
    }
}
