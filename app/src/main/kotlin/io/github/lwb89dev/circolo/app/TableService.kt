package io.github.lwb89dev.circolo.app

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.lwb89dev.circolo.R
import io.github.lwb89dev.circolo.feature.online.HostSession
import io.github.lwb89dev.circolo.feature.online.TableSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Calls [start] every time the table the app is at becomes one hosted here. */
suspend fun whileHosting(current: Flow<TableSession<*, *, *, *>?>, start: () -> Unit) {
    current.collect { if (it is HostSession<*, *, *, *>) start() }
}

/**
 * Keeps this phone answering while a table is hosted on it and the app is in the background: the game runs here, and
 * without it Android would sooner or later freeze the app and leave the others waiting. It shows a notification for
 * as long as it runs.
 *
 * It ends by itself when the table is closed: it is never stopped from outside, because Android ends the app if a
 * service started this way is stopped before it has shown its notification.
 */
class TableService : Service() {
    private val scope: CoroutineScope = MainScope()
    private var watching = false
    private val wakeLock by lazy {
        getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "circolo:table")
            .apply { setReferenceCounted(false) }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Match the foreground service type to the connection being kept alive.
        val session = (application as CircoloApp).container.tables.current.value
        val canConnect = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        val type = when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q -> 0
            session?.nearby == true && canConnect -> ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            else -> 0
        }
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification(),
            type,
        )
        if (!watching) {
            watching = true
            watch()
        }
        return START_NOT_STICKY
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun watch() {
        val tables = (application as CircoloApp).container.tables
        scope.launch(Dispatchers.Main) {
            tables.current.collectLatest { session ->
                if (session !is HostSession<*, *, *, *>) {
                    stopSelf()
                    return@collectLatest
                }
                // Awake while the table moves. After a quarter of an hour with nothing happening the phone may sleep.
                merge(session.state.map { }, session.updates.map { }).collect { wakeLock.acquire(AWAKE_MILLIS) }
            }
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val tables = (application as CircoloApp).container.tables
        if (tables.current.value?.nearby != true) {
            stopSelf()
            return
        }
        scope.launch {
            tables.leave()
            stopSelf()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        if (wakeLock.isHeld) wakeLock.release()
        super.onDestroy()
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.table_service_channel), NotificationManager.IMPORTANCE_LOW),
        )
        val back = Intent(this, MainActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_table)
            .setContentTitle(getString(R.string.table_service_title))
            .setContentText(getString(R.string.table_service_text))
            .setContentIntent(PendingIntent.getActivity(this, 0, back, PendingIntent.FLAG_IMMUTABLE))
            .setOngoing(true)
            .setSilent(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    companion object {
        private const val CHANNEL = "table"
        private const val NOTIFICATION_ID = 1
        private const val AWAKE_MILLIS = 15 * 60_000L

        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, TableService::class.java))
            } catch (_: IllegalStateException) {
                // Android does not let an app that is not on screen start one: it starts when the app is back.
            }
        }
    }
}
