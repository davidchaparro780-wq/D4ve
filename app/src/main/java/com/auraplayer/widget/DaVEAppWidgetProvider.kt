package com.auraplayer.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import androidx.media3.common.Player
import com.auraplayer.MainActivity
import com.auraplayer.R
import com.auraplayer.audio.SleepTimerManager
import com.auraplayer.data.model.MediaIdentity
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.repository.FavoritesManager
import com.auraplayer.data.repository.SettingsManager
import com.auraplayer.service.PlaybackService
import com.auraplayer.util.WidgetStyleLogic

/**
 * Widget de escritorio Death Note HUD para DaVE Player.
 *
 * - Fondo #050505/#0E0E10, tipografía bone #E6DFD3 y acento blood red #B31217.
 * - Muestra título + artista, carátula (placeholder seguro si no hay), controles
 *   play/pausa, siguiente y favorito, y countdown `HORA DE MUERTE // MM:SS`
 *   cuando el temporizador de sueño está activo.
 * - Estado vacío: `// SIN REPRODUCCIÓN`.
 * - Al tocar el widget abre la app directamente en Now Playing.
 */
open class DaVEAppWidgetProvider : AppWidgetProvider() {

    open val layoutRes: Int get() = R.layout.widget_dave_compact

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        if (appWidgetIds.isNotEmpty()) {
            widgetsPresentCached = true
            lastWidgetPresenceCheckMs = System.currentTimeMillis()
        }
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId, layoutRes, currentSongCached, isPlayingCached, isFavoriteCached)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        // El provider está exportado únicamente para recibir APPWIDGET_UPDATE del
        // launcher. Las acciones internas las atiende DaVEAppWidgetActionReceiver
        // (exported=false); así otra app no puede invocar play/pausa/favorito.
        super.onReceive(context, intent)
    }

    companion object {

        const val ACTION_PLAY_PAUSE = "com.auraplayer.widget.ACTION_PLAY_PAUSE"
        const val ACTION_NEXT = "com.auraplayer.widget.ACTION_NEXT"
        const val ACTION_PREV = "com.auraplayer.widget.ACTION_PREV"
        const val ACTION_FAVORITE = "com.auraplayer.widget.ACTION_FAVORITE"
        const val EXTRA_OPEN_NOW_PLAYING = "com.auraplayer.widget.EXTRA_OPEN_NOW_PLAYING"

        private fun resolveSongId(player: Player?): Long? {
            val item = player?.currentMediaItem ?: return null
            return MediaIdentity.parseId(item.mediaId)
                ?: item.mediaMetadata?.extras
                    ?.takeIf { it.containsKey("online_id") }
                    ?.getLong("online_id")
                    ?.takeIf { it < 0L }
        }

        /** Gestiona únicamente las acciones internas del widget (receiver no exportado). */
        internal fun handleWidgetAction(context: Context, intent: Intent) {
            val player: Player? = MainActivity.activeController ?: PlaybackService.activePlayer
            when (intent.action) {
                ACTION_PLAY_PAUSE -> {
                    if (player != null) {
                        if (player.isPlaying) player.pause() else player.play()
                    } else {
                        try {
                            val launchIntent = Intent(context, MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                putExtra(EXTRA_OPEN_NOW_PLAYING, true)
                            }
                            context.startActivity(launchIntent)
                        } catch (_: Exception) {}
                    }
                }
                ACTION_NEXT -> {
                    player?.seekToNextMediaItem()
                }
                ACTION_PREV -> {
                    player?.seekToPreviousMediaItem()
                }
                ACTION_FAVORITE -> {
                    val songId = resolveSongId(player) ?: currentSongCached?.id?.takeIf { it != 0L }
                    if (songId != null) {
                        val nowFavorite = FavoritesManager(context).toggleFavorite(songId)
                        val song = currentSongCached ?: player?.currentMediaItem?.let { item ->
                            MediaModel(
                                id = songId,
                                title = item.mediaMetadata?.title?.toString().orEmpty(),
                                artist = item.mediaMetadata?.artist?.toString().orEmpty(),
                                album = item.mediaMetadata?.albumTitle?.toString().orEmpty(),
                                duration = player.duration.coerceAtLeast(0L),
                                path = "",
                                uri = Uri.EMPTY,
                                artworkUri = item.mediaMetadata?.artworkUri
                            )
                        }
                        favoriteSongIdCached = songId
                        isFavoriteCached = nowFavorite
                        updateAllWidgets(
                            context,
                            song?.copy(id = songId),
                            player?.isPlaying ?: isPlayingCached,
                            nowFavorite
                        )
                    }
                }
            }
        }

        private var currentSongCached: MediaModel? = null
        private var isPlayingCached: Boolean = false
        private var isFavoriteCached: Boolean = false
        private var currentPositionCached: Long = 0L
        private var favoriteSongIdCached: Long = Long.MIN_VALUE
        @Volatile private var widgetsPresentCached: Boolean = false
        @Volatile private var lastWidgetPresenceCheckMs: Long = 0L
        private const val WIDGET_PRESENCE_TTL_MS = 5000L
        private val artworkCache = object : android.util.LruCache<String, Bitmap>(8) {
            override fun sizeOf(key: String, value: Bitmap): Int = 1
        }

        /** Evita lecturas de favoritos y RemoteViews cuando no hay widgets colocados. */
        private fun hasAnyWidget(context: Context): Boolean {
            val now = System.currentTimeMillis()
            if (now - lastWidgetPresenceCheckMs < WIDGET_PRESENCE_TTL_MS) {
                return widgetsPresentCached
            }
            val manager = AppWidgetManager.getInstance(context)
            val present = if (manager == null) {
                false
            } else {
                listOf(
                    DaVEAppWidgetProvider::class.java,
                    DaVEAppWidgetSquareProvider::class.java
                ).any { providerClass ->
                    try {
                        manager.getAppWidgetIds(ComponentName(context, providerClass)).isNotEmpty()
                    } catch (_: Exception) {
                        false
                    }
                }
            }
            widgetsPresentCached = present
            lastWidgetPresenceCheckMs = now
            return present
        }

        fun updateWidgetFromPlayer(context: Context, player: Player?) {
            if (player == null) return
            val mediaItem = player.currentMediaItem
            val metadata = mediaItem?.mediaMetadata
            val title = metadata?.title?.toString()?.trim().orEmpty()
            val artist = metadata?.artist?.toString()?.trim().orEmpty()
            val artworkUri = metadata?.artworkUri
            val isPlaying = player.isPlaying
            val resolvedId = resolveSongId(player) ?: 0L
            val song = if (title.isBlank() && mediaItem == null) {
                null
            } else {
                MediaModel(
                    id = resolvedId,
                    title = title.ifBlank { "// SIN REPRODUCCIÓN" },
                    artist = artist,
                    album = metadata?.albumTitle?.toString() ?: "",
                    duration = player.duration.coerceAtLeast(0L),
                    path = "",
                    uri = Uri.EMPTY,
                    artworkUri = artworkUri
                )
            }
            currentPositionCached = player.currentPosition.coerceAtLeast(0L)
            currentSongCached = song
            isPlayingCached = isPlaying
            if (!hasAnyWidget(context)) return
            val songId = resolveSongId(player)
            val isFav = if (songId != null && songId == favoriteSongIdCached) {
                isFavoriteCached
            } else {
                songId?.let { FavoritesManager(context).isFavorite(it) } == true
            }
            updateAllWidgets(context, song, isPlaying, isFav)
        }

        fun updateAllWidgets(context: Context, song: MediaModel?, isPlaying: Boolean, isFavorite: Boolean = false) {
            currentSongCached = song
            isPlayingCached = isPlaying
            isFavoriteCached = isFavorite
            favoriteSongIdCached = song?.id ?: Long.MIN_VALUE

            val appWidgetManager = AppWidgetManager.getInstance(context) ?: return
            val targets = listOf(
                DaVEAppWidgetProvider::class.java to R.layout.widget_dave_compact,
                DaVEAppWidgetSquareProvider::class.java to R.layout.widget_dave_square
            )
            for ((providerClass, layout) in targets) {
                val ids = try {
                    appWidgetManager.getAppWidgetIds(ComponentName(context, providerClass))
                } catch (_: Exception) {
                    null
                } ?: continue
                for (appWidgetId in ids) {
                    updateWidget(context, appWidgetManager, appWidgetId, layout, song, isPlaying, isFavorite)
                }
            }
        }

        /** Re-pinta los widgets con el estilo configurado (p. ej. tras cambiar de tema). */
        fun refreshAll(context: Context) {
            updateAllWidgets(context, currentSongCached, isPlayingCached, isFavoriteCached)
        }

        private fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            layoutRes: Int,
            song: MediaModel?,
            isPlaying: Boolean,
            isFavorite: Boolean = false
        ) {
            val views = RemoteViews(context.packageName, layoutRes)
            val settings = SettingsManager.getInstance(context)
            val palette = WidgetStyleLogic.styleFor(settings.widgetStyle)
            val showArtwork = settings.widgetShowArtwork
            val showSecondaryText = settings.widgetShowSecondaryText
            val bgRes = when (palette.key) {
                "oled" -> R.drawable.widget_bg_oled
                "crimson" -> R.drawable.widget_bg_crimson
                "violet" -> R.drawable.widget_bg_violet
                "light" -> R.drawable.widget_bg_light
                else -> R.drawable.widget_bg
            }
            views.setInt(R.id.widget_root, "setBackgroundResource", bgRes)
            views.setTextColor(R.id.widget_song_title, palette.textPrimary)
            views.setTextColor(R.id.widget_song_artist, palette.textSecondary)
            views.setTextColor(R.id.widget_label, palette.accent)
            views.setTextColor(R.id.widget_sleep_countdown, palette.accent)

            val timedDeadline = SleepTimerManager.globalTimedDeadlineMs
            val endOfTrack = SleepTimerManager.globalEndOfTrackActive
            val state = WidgetStateMapper.map(
                songTitle = song?.title,
                songArtist = song?.artist,
                isPlaying = isPlaying,
                timedDeadlineMs = timedDeadline,
                endOfTrackActive = endOfTrack
            )

            views.setTextViewText(R.id.widget_song_title, state.title)
            views.setTextViewText(R.id.widget_song_artist, state.artist)
            views.setViewVisibility(R.id.widget_song_artist, if (showSecondaryText) View.VISIBLE else View.GONE)
            views.setViewVisibility(R.id.widget_album_art, if (showArtwork) View.VISIBLE else View.GONE)

            if (state.showCountdown && state.countdownLabel != null) {
                views.setViewVisibility(R.id.widget_sleep_countdown, View.VISIBLE)
                views.setTextViewText(R.id.widget_sleep_countdown, state.countdownLabel)
            } else {
                views.setViewVisibility(R.id.widget_sleep_countdown, View.GONE)
            }

            views.setImageViewResource(
                R.id.widget_btn_play_pause,
                if (state.playPauseIcon == WidgetPlayPauseIcon.PAUSE) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
            )

            // Carátula con placeholder seguro (nunca lanza excepción hacia el launcher).
            val placeholder = R.drawable.ic_widget_music
            if (showArtwork) {
                val artworkUri = song?.artworkUri?.takeIf { !state.isEmpty }
                val artwork = artworkUri?.let { uri -> runCatching { loadThumbnailBitmap(context, uri) }.getOrNull() }
                if (artwork != null) {
                    views.setImageViewBitmap(R.id.widget_album_art, artwork)
                } else {
                    views.setImageViewResource(R.id.widget_album_art, placeholder)
                }
            }

            // Tap en el widget: abrir la app directamente en Now Playing.
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_OPEN_NOW_PLAYING, true)
            }
            val openAppPending = PendingIntent.getActivity(
                context, 0, openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openAppPending)

            views.setOnClickPendingIntent(
                R.id.widget_btn_play_pause,
                getBroadcastPendingIntent(context, ACTION_PLAY_PAUSE, 1)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_next,
                getBroadcastPendingIntent(context, ACTION_NEXT, 2)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_prev,
                getBroadcastPendingIntent(context, ACTION_PREV, 3)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_favorite,
                getBroadcastPendingIntent(context, ACTION_FAVORITE, 4)
            )

            val maxProgress = song?.duration?.takeIf { it > 0 }?.toInt() ?: 100
            val progress = if (song == null || state.isEmpty) 0 else currentPositionCached.toInt().coerceIn(0, maxProgress)
            views.setProgressBar(R.id.widget_progress, maxProgress, progress, false)

            views.setImageViewResource(
                R.id.widget_btn_favorite,
                if (isFavorite) R.drawable.ic_widget_favorite else R.drawable.ic_widget_favorite_border
            )

            try {
                appWidgetManager.updateAppWidget(appWidgetId, views)
            } catch (_: Exception) {
                // El launcher puede rechazar actualizaciones durante el apagado; se ignora.
            }
        }

        private fun getBroadcastPendingIntent(context: Context, action: String, requestCode: Int): PendingIntent {
            val intent = Intent(context, DaVEAppWidgetActionReceiver::class.java).apply {
                this.action = action
            }
            return PendingIntent.getBroadcast(
                context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun loadThumbnailBitmap(context: Context, uri: Uri): Bitmap? {
            val density = context.resources.displayMetrics.density
            val cacheKey = "${uri}@$density"
            artworkCache.get(cacheKey)?.let { cached ->
                if (!cached.isRecycled) return cached
            }
            val src = com.auraplayer.util.AudioArtworkResolver.resolveBitmap(context, uri, targetSize = 256) ?: return null
            val rounded = getRoundedCornerBitmap(src, 6f, context)
            artworkCache.put(cacheKey, rounded)
            return rounded
        }

        private fun getRoundedCornerBitmap(bitmap: Bitmap, cornerRadiusDp: Float, context: Context): Bitmap {
            return try {
                val density = context.resources.displayMetrics.density
                val radiusPx = cornerRadiusDp * density
                val output = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
                val canvas = android.graphics.Canvas(output)
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
                val rect = android.graphics.Rect(0, 0, bitmap.width, bitmap.height)
                val rectF = android.graphics.RectF(rect)

                canvas.drawRoundRect(rectF, radiusPx, radiusPx, paint)
                paint.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_IN)
                canvas.drawBitmap(bitmap, rect, rect, paint)
                output
            } catch (_: Exception) {
                bitmap
            }
        }
    }
}

/**
 * Receptor interno de los botones del widget. No está exportado, de modo que
 * otras apps no pueden pausar, saltar ni marcar favoritos mediante broadcasts.
 */
class DaVEAppWidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        DaVEAppWidgetProvider.handleWidgetAction(context, intent)
    }
}
