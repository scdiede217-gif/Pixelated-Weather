/*
 * This file is part of Breezy Weather.
 * Licensed under the GNU Lesser General Public License, version 3 or later.
 */
package org.breezyweather.remoteviews.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import org.breezyweather.R
import org.breezyweather.background.receiver.widget.WidgetPixelWeatherProvider

/**
 * Drives the pre-rendered pixel scene frames into RemoteViews. Android widgets have no
 * native per-frame animation API, so this foreground service refreshes the bitmap.
 */
class PixelWeatherAnimationService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var frameIndex = 0
    private val animate = object : Runnable {
        override fun run() {
            synchronized(frameLock) {
                val frames = currentFrames
                if (frames.isNullOrEmpty()) {
                    stopSelf()
                    return
                }
                val manager = AppWidgetManager.getInstance(this@PixelWeatherAnimationService)
                val ids = manager.getAppWidgetIds(
                    ComponentName(this@PixelWeatherAnimationService, WidgetPixelWeatherProvider::class.java)
                )
                if (ids.isEmpty()) {
                    stopSelf()
                    return
                }
                val frame = frames[frameIndex % frames.size]
                ids.forEach { id ->
                    val views = RemoteViews(packageName, R.layout.widget_remote)
                    views.setImageViewBitmap(R.id.widget_remote_drawable, frame)
                    manager.partiallyUpdateAppWidget(id, views)
                }
                frameIndex = (frameIndex + 1) % frames.size
            }
            handler.postDelayed(this, FRAME_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        handler.removeCallbacks(animate)
        if (!currentFrames.isNullOrEmpty()) {
            handler.post(animate)
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        synchronized(frameLock) {
            currentFrames?.forEach { if (!it.isRecycled) it.recycle() }
            currentFrames = null
        }
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.pixel_weather_animation_channel),
                NotificationManager.IMPORTANCE_LOW
            ).apply { description = getString(R.string.pixel_weather_animation_description) }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.weather_clear_day_mini_light)
            .setContentTitle(getString(R.string.pixel_weather_animation_title))
            .setContentText(getString(R.string.pixel_weather_animation_description))
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()

    companion object {
        private const val CHANNEL_ID = "pixel_weather_animation"
        private const val NOTIFICATION_ID = 7302
        private const val FRAME_INTERVAL_MS = 100L
        private val frameLock = Any()

        @Volatile private var currentFrames: Array<Bitmap>? = null

        /** Starts the foreground service immediately from the widget broadcast. */
        fun prepare(context: Context) {
            val intent = Intent(context, PixelWeatherAnimationService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        /** Supplies frames after background weather retrieval and rendering complete. */
        fun start(context: Context, frames: Array<Bitmap>) {
            synchronized(frameLock) {
                currentFrames?.forEach { if (!it.isRecycled) it.recycle() }
                currentFrames = frames
            }
            // prepare() already promoted the service while the widget broadcast was active.
            val intent = Intent(context, PixelWeatherAnimationService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, PixelWeatherAnimationService::class.java))
        }
    }
}
