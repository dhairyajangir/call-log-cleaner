package com.calllogcleaner

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.provider.CallLog.Calls
import android.util.Log

/**
 * Stays running while auto-clean is on and cleans the moment the call log changes,
 * so a call disappears right after it ends. Android requires a notification for this.
 */
class WatchService : Service() {
    private val thread = HandlerThread("call-log-watch")
    private lateinit var handler: Handler
    private var observer: ContentObserver? = null

    private val cleanTask = Runnable {
        if (!shouldRun(this)) return@Runnable
        try {
            Cleaner.clean(applicationContext)
        } catch (e: Exception) {
            Log.e(TAG, "Cleaning failed", e)
        }
    }

    override fun onCreate() {
        super.onCreate()
        thread.start()
        handler = Handler(thread.looper)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Must be called first: Android crashes a foreground service that never shows its notification.
        showNotification()
        if (!shouldRun(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (observer == null) {
            observer = object : ContentObserver(handler) {
                override fun onChange(selfChange: Boolean) = requestClean()
            }.also { contentResolver.registerContentObserver(Calls.CONTENT_URI, true, it) }
        }
        // Catches up on anything logged while the service was not running.
        requestClean()
        return START_STICKY
    }

    override fun onDestroy() {
        observer?.let { contentResolver.unregisterContentObserver(it) }
        observer = null
        thread.quitSafely()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /** Several change events for one call collapse into a single cleaning run. */
    private fun requestClean() {
        handler.removeCallbacks(cleanTask)
        handler.post(cleanTask)
    }

    private fun showNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.channel_name), NotificationManager.IMPORTANCE_LOW),
        )
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text))
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        private const val TAG = "WatchService"
        private const val CHANNEL = "watch"
        private const val NOTIFICATION_ID = 1

        private fun shouldRun(context: Context): Boolean =
            Prefs(context).autoClean && Cleaner.hasPermission(context)

        /** Starts or stops the service to match the user's settings. */
        fun sync(context: Context) {
            val intent = Intent(context, WatchService::class.java)
            if (!shouldRun(context)) {
                context.stopService(intent)
                return
            }
            try {
                context.startForegroundService(intent)
            } catch (e: IllegalStateException) {
                // Android 12+ may refuse a start from the background. Opening the app starts it.
                Log.w(TAG, "Could not start from the background", e)
            }
        }
    }
}
