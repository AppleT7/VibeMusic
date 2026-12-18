package com.vibemusic.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.RemoteViews
import com.vibemusic.app.MainActivity
import com.vibemusic.app.R
import com.vibemusic.app.player.PlaybackService

object VibeWidgetUpdater {
    private const val PREF_WIDGET = "vibemusic_widget"

    fun saveAndRefresh(context: Context, title: String, artist: String, isPlaying: Boolean) {
        context.getSharedPreferences(PREF_WIDGET, Context.MODE_PRIVATE).edit()
            .putString("title", title.ifBlank { "VibeMusic" })
            .putString("artist", artist.ifBlank { "Музыка с тобой" })
            .putBoolean("playing", isPlaying)
            .apply()
        refreshAll(context)
    }

    fun refreshAll(context: Context) {
        val mgr = AppWidgetManager.getInstance(context)
        val sp = context.getSharedPreferences(PREF_WIDGET, Context.MODE_PRIVATE)
        val title = sp.getString("title", "VibeMusic") ?: "VibeMusic"
        val artist = sp.getString("artist", "Нажмите для запуска") ?: "Нажмите для запуска"
        val playing = sp.getBoolean("playing", false)

        val compactIds = mgr.getAppWidgetIds(ComponentName(context, VibeWidgetCompactProvider::class.java))
        if (compactIds.isNotEmpty()) {
            val rv = buildViews(context, R.layout.widget_compact, title, artist, playing)
            mgr.updateAppWidget(compactIds, rv)
        }

        val cardIds = mgr.getAppWidgetIds(ComponentName(context, VibeWidgetCardProvider::class.java))
        if (cardIds.isNotEmpty()) {
            val rv = buildViews(context, R.layout.widget_card, title, artist, playing)
            mgr.updateAppWidget(cardIds, rv)
        }
    }

    private fun buildViews(
        context: Context,
        layoutId: Int,
        title: String,
        artist: String,
        isPlaying: Boolean
    ): RemoteViews {
        val rv = RemoteViews(context.packageName, layoutId)
        rv.setTextViewText(R.id.widget_title, title)
        rv.setTextViewText(R.id.widget_artist, artist)
        rv.setImageViewResource(
            R.id.widget_btn_play,
            if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        )

        val openIntent = PendingIntent.getActivity(
            context, 10,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        rv.setOnClickPendingIntent(R.id.widget_root, openIntent)

        rv.setOnClickPendingIntent(R.id.widget_btn_play, broadcastPi(context, ACTION_PLAY_PAUSE, 11))
        rv.setOnClickPendingIntent(R.id.widget_btn_next, broadcastPi(context, ACTION_NEXT, 12))
        if (layoutId == R.layout.widget_card) {
            rv.setOnClickPendingIntent(R.id.widget_btn_prev, broadcastPi(context, ACTION_PREV, 13))
            val waveOpen = PendingIntent.getActivity(
                context, 14,
                Intent(context, MainActivity::class.java).apply { putExtra("extra_action", "play_my_wave") },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            rv.setOnClickPendingIntent(R.id.widget_btn_wave, waveOpen)
        }
        return rv
    }

    private fun broadcastPi(context: Context, action: String, code: Int): PendingIntent {
        val intent = Intent(context, VibeWidgetCompactProvider::class.java).apply { this.action = action }
        return PendingIntent.getBroadcast(
            context, code, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    const val ACTION_PLAY_PAUSE = "com.vibemusic.app.WIDGET_PLAY_PAUSE"
    const val ACTION_NEXT = "com.vibemusic.app.WIDGET_NEXT"
    const val ACTION_PREV = "com.vibemusic.app.WIDGET_PREV"
}

open class BaseVibeWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        VibeWidgetUpdater.refreshAll(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val cmd = when (intent.action) {
            VibeWidgetUpdater.ACTION_PLAY_PAUSE -> PlaybackService.CMD_PLAY_PAUSE
            VibeWidgetUpdater.ACTION_NEXT -> PlaybackService.CMD_NEXT
            VibeWidgetUpdater.ACTION_PREV -> PlaybackService.CMD_PREV
            else -> null
        }
        if (cmd != null) {
            val svc = Intent(context, PlaybackService::class.java).apply { action = cmd }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(svc)
                } else {
                    context.startService(svc)
                }
            }
        }
    }
}

class VibeWidgetCompactProvider : BaseVibeWidgetProvider()
class VibeWidgetCardProvider : BaseVibeWidgetProvider()
