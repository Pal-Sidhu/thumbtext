// SPDX-License-Identifier: Apache-2.0
package com.paulsidhu.thumbtext

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log

/**
 * Keeps one connection open to the user's ntfy topic and hands each message to [SendPipeline].
 * Runs as a foreground service (with a visible notification) so Android keeps it alive.
 */
class ListenerService : Service() {

    @Volatile
    private var stopping = false
    private var worker: Thread? = null

    @Volatile
    private var stream: NtfyStream? = null

    private lateinit var settings: AppSettings
    private lateinit var pipeline: SendPipeline
    private lateinit var seen: SeenIds

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        settings = AppSettings(this)
        pipeline = Graph.pipeline(this)
        seen = SeenIds(PrefsStore(this, "seen"))
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Android requires startForeground quickly after startForegroundService, so do it first.
        enterForeground(getString(R.string.status_starting))

        if (!settings.canListen()) {
            publishStatus(getString(R.string.status_not_set_up))
            stopSelf()
            return START_NOT_STICKY
        }
        if (worker == null) {
            stopping = false
            worker = Thread({ runLoop() }, "ntfy-listener").also {
                it.isDaemon = true
                it.start()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        stopping = true
        stream?.cancel()
        worker?.interrupt()
        worker = null
        settings.status = getString(R.string.status_stopped)
        super.onDestroy()
    }

    // ---- connection loop -------------------------------------------------------------------

    private fun runLoop() {
        var backoffSeconds = 2L
        while (!stopping) {
            var opened = false
            try {
                val server = SettingsRules.normaliseServer(settings.server) ?: break
                val token = settings.token.ifEmpty { null }
                val url = NtfyStream.buildUrl(server, settings.topic, sinceSeconds())

                publishStatus(getString(R.string.status_connecting))
                val current = NtfyStream(url, token)
                stream = current
                current.listen { event ->
                    if (event.type == "open") {
                        opened = true
                        publishStatus(getString(R.string.status_listening))
                    }
                    handleEvent(event)
                }
                if (!stopping) publishStatus(getString(R.string.status_reconnecting))
            } catch (e: HttpStatusException) {
                if (!stopping) {
                    publishStatus(getString(R.string.status_server_refused, e.code))
                    // A refusal will not fix itself in seconds, so wait longer.
                    backoffSeconds = maxOf(backoffSeconds, 60L)
                }
            } catch (e: Exception) {
                if (!stopping) publishStatus(getString(R.string.status_offline))
            }

            if (stopping) break
            if (opened) backoffSeconds = 2L
            try {
                Thread.sleep(backoffSeconds * 1000)
            } catch (e: InterruptedException) {
                // The service is being stopped; the loop condition ends the thread.
            }
            backoffSeconds = minOf(backoffSeconds * 2, 60L)
        }
    }

    /**
     * Where to catch up from after a dropped connection. Never older than the max message age,
     * and null on the very first connection (live messages only).
     */
    private fun sinceSeconds(): Long? {
        val last = settings.lastEventTime
        if (last <= 0L) return null
        val oldestWanted = System.currentTimeMillis() / 1000 - Limits.MAX_MESSAGE_AGE_SECONDS
        return maxOf(last, oldestWanted)
    }

    private fun handleEvent(event: NtfyEvent) {
        try {
            when (event.type) {
                "message" -> {
                    val id = event.id
                    val body = event.message
                    if (id != null && body != null && seen.markIfNew(id)) {
                        pipeline.handleIncoming(body, event.timeSeconds)
                    }
                    event.timeSeconds?.let { settings.advanceCheckpoint(it) }
                }
                "open", "keepalive" -> event.timeSeconds?.let { settings.advanceCheckpoint(it) }
                else -> Unit
            }
        } catch (e: Exception) {
            // One bad message must never stop the listener. Log the error type only, never the content.
            Log.w(TAG, "Could not handle an event: ${e.javaClass.simpleName}")
        }
    }

    // ---- notification ----------------------------------------------------------------------

    private fun publishStatus(text: String) {
        settings.status = text
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun enterForeground(text: String) {
        val notification = buildNotification(text)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(text: String): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(text)
            .setContentIntent(openApp)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.channel_name),
            NotificationManager.IMPORTANCE_LOW,
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    companion object {
        private const val TAG = "SmsRelay"
        private const val CHANNEL_ID = "listener"
        private const val NOTIFICATION_ID = 1

        fun start(context: Context) {
            try {
                context.startForegroundService(Intent(context, ListenerService::class.java))
            } catch (e: Exception) {
                // Android can refuse to start a foreground service from the background.
                AppSettings(context).status = context.getString(R.string.status_could_not_start)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ListenerService::class.java))
        }
    }
}
