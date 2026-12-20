package com.auraplayer.ui.components

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.auraplayer.R
import com.auraplayer.data.model.MediaModel
import com.auraplayer.util.AppLog
import java.io.File
import java.io.FileOutputStream

/**
 * Renderiza la tarjeta Kira compartible (Canvas → Bitmap → cache → FileProvider).
 * Estética: fondo negro, título Cinzel, artista Barlow, sello rojo, REGLA #XX y
 * firma blackletter "KIRA" (sin logotipos oficiales ni arte con copyright).
 */
object KiraShareCardRenderer {
    private const val TAG = "KiraShareCardRenderer"
    private const val WIDTH = 1080
    private const val HEIGHT = 1350

    fun shareKiraCard(
        context: Context,
        song: MediaModel,
        lMode: Boolean = false
    ): Boolean = shareKiraCard(
        context = context,
        title = song.title,
        artist = song.artist,
        trackId = song.rawTrackId.ifBlank { song.id.toString().ifBlank { song.path } },
        album = song.album,
        source = song.source.ifBlank { song.realSourceName },
        lMode = lMode
    )

    fun shareKiraCard(
        context: Context,
        title: String,
        artist: String,
        trackId: String,
        album: String = "",
        source: String = "",
        lMode: Boolean = false
    ): Boolean {
        return try {
            val data = KiraShareCardFormatter.format(
                title = title,
                artist = artist,
                trackId = trackId,
                album = album,
                source = source,
                lMode = lMode
            )
            val bitmap = renderBitmap(context, data)
            val dir = File(context.cacheDir, "kira_cards").apply { if (!exists()) mkdirs() }
            val file = File(dir, "kira_card_${data.ruleNumber}.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 96, out)
                out.flush()
            }
            runCatching { bitmap.recycle() }

            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, data.shareText)
                clipData = ClipData.newUri(context.contentResolver, "Kira Card", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Compartir Tarjeta Kira").apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        } catch (e: Exception) {
            AppLog.e(TAG, "No se pudo generar o compartir la tarjeta Kira", e)
            false
        }
    }

    internal fun renderBitmap(context: Context, data: KiraShareCardData): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val bone = Color.parseColor("#E6DFD3")
        val muted = Color.parseColor("#6E6A66")
        val red = Color.parseColor("#B31217")
        val teal = Color.parseColor("#2A9D8F")
        val void = Color.parseColor("#050505")
        val panel = Color.parseColor("#0E0E10")

        val cinzel = runCatching { ResourcesCompat.getFont(context, R.font.cinzel) }.getOrNull() ?: Typeface.SERIF
        val barlow = runCatching { ResourcesCompat.getFont(context, R.font.barlow_condensed_bold) }.getOrNull()
            ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        val barlowRegular = runCatching { ResourcesCompat.getFont(context, R.font.barlow_condensed_medium) }.getOrNull()
            ?: Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val blackletter = runCatching { ResourcesCompat.getFont(context, R.font.pirata_one) }.getOrNull()
            ?: Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC)

        // Fondo negro + halo sutil
        canvas.drawColor(void)
        val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = red
            alpha = 26
        }
        canvas.drawCircle(WIDTH * 0.5f, HEIGHT * 0.62f, WIDTH * 0.46f, halo)
        val panelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = panel }
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), panelPaint)
        // Scanlines estáticas muy sutiles (sin animación)
        val scan = Paint().apply { color = Color.WHITE; alpha = 5; strokeWidth = 1f }
        var sy = 0f
        while (sy < HEIGHT) {
            canvas.drawLine(0f, sy, WIDTH.toFloat(), sy, scan)
            sy += 6f
        }

        // Marco con esquinas chamferadas
        val frame = Path().apply {
            val m = 38f
            val cut = 34f
            moveTo(m + cut, m)
            lineTo(WIDTH - m - cut, m)
            lineTo(WIDTH - m, m + cut)
            lineTo(WIDTH - m, HEIGHT - m - cut)
            lineTo(WIDTH - m - cut, HEIGHT - m)
            lineTo(m + cut, HEIGHT - m)
            lineTo(m, HEIGHT - m - cut)
            lineTo(m, m + cut)
            close()
        }
        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = bone
            alpha = 60
        }
        canvas.drawPath(frame, framePaint)

        // Corner ticks
        val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = red
        }
        canvas.drawLine(60f, 60f, 120f, 60f, tick)
        canvas.drawLine(60f, 60f, 60f, 120f, tick)
        canvas.drawLine(WIDTH - 60f, HEIGHT - 60f, WIDTH - 120f, HEIGHT - 60f, tick)
        canvas.drawLine(WIDTH - 60f, HEIGHT - 60f, WIDTH - 60f, HEIGHT - 120f, tick)

        // HUD superior
        val hud = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.MONOSPACE
            textSize = 26f
            letterSpacing = 0.12f
            color = muted
        }
        canvas.drawText("AUTH//KIRA // SYS://SHARE-CARD", 92f, 118f, hud)

        val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = 38f
            letterSpacing = 0.14f
            color = red
        }
        canvas.drawText(data.ruleLabel, 92f, 188f, rulePaint)

        // Título Cinzel (máx. 2 líneas)
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(cinzel, Typeface.BOLD)
            textSize = 92f
            color = bone
            textAlign = Paint.Align.CENTER
        }
        val titleLines = wrapText(data.title, titlePaint, (WIDTH - 200).toFloat(), maxLines = 2)
        var titleY = 360f
        titleLines.forEach { line ->
            canvas.drawText(line, WIDTH / 2f, titleY, titlePaint)
            titleY += 106f
        }

        // Artista Barlow
        val artistPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = barlow
            textSize = 56f
            color = Color.parseColor("#F5F5F0")
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.06f
        }
        canvas.drawText(data.artist.uppercase(), WIDTH / 2f, titleY + 26f, artistPaint)

        // Álbum / fuente
        val meta = listOf(data.album, data.source).filter { it.isNotBlank() }.joinToString("  //  ")
        if (meta.isNotBlank()) {
            val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = barlowRegular
                textSize = 34f
                color = muted
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(meta.uppercase(), WIDTH / 2f, titleY + 84f, metaPaint)
        }

        // Sello rojo JUDGED
        val sealCx = WIDTH / 2f
        val sealCy = 870f
        val sealRadius = 148f
        val sealFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(36, Color.red(red), Color.green(red), Color.blue(red)) }
        canvas.drawCircle(sealCx, sealCy, sealRadius, sealFill)
        val sealStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 9f
            color = red
        }
        canvas.drawCircle(sealCx, sealCy, sealRadius, sealStroke)
        val sealInner = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = red
            alpha = 150
        }
        canvas.drawCircle(sealCx, sealCy, sealRadius - 22f, sealInner)
        val sealText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(cinzel, Typeface.BOLD)
            textSize = 58f
            color = red
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.12f
        }
        canvas.drawText(data.sealText, sealCx, sealCy + 20f, sealText)
        val sealSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.MONOSPACE
            textSize = 22f
            color = bone
            textAlign = Paint.Align.CENTER
            alpha = 170
        }
        canvas.drawText("† SEALED †", sealCx, sealCy + 70f, sealSub)

        // Línea divisoria con acento teal mínimo
        val divider = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = 2f
            color = teal
            alpha = 160
        }
        canvas.drawLine(120f, 1105f, WIDTH - 120f, 1105f, divider)

        // Firma blackletter pequeña "KIRA" (sin logo oficial)
        val signature = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = blackletter
            textSize = 76f
            color = bone
            textAlign = Paint.Align.RIGHT
            alpha = 220
        }
        canvas.drawText(data.signature, WIDTH - 100f, 1212f, signature)

        val footer = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.MONOSPACE
            textSize = 22f
            color = muted
            letterSpacing = 0.08f
        }
        canvas.drawText(data.footer, 100f, 1250f, footer)
        val small = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.MONOSPACE
            textSize = 19f
            color = muted
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("HUMAN WORLD // 40s RULE", WIDTH - 100f, 1276f, small)

        return bitmap
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float, maxLines: Int): List<String> {
        if (text.isBlank()) return listOf("")
        val words = text.split(Regex("\\s+"))
        val lines = mutableListOf<String>()
        var current = ""
        for (word in words) {
            val candidate = if (current.isBlank()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth) {
                current = candidate
            } else {
                if (current.isNotBlank()) lines += current
                current = word
                if (lines.size == maxLines - 1) break
            }
        }
        if (lines.size < maxLines && current.isNotBlank()) lines += current
        if (lines.isEmpty()) lines += words.firstOrNull().orEmpty()
        // Si quedó texto pendiente en la última línea, recorta con elipsis.
        val consumed = lines.joinToString(" ").split(Regex("\\s+")).filter { it.isNotBlank() }.size
        if (consumed < words.size && lines.isNotEmpty()) {
            var last = lines.last()
            while (last.isNotEmpty() && paint.measureText("$last…") > maxWidth) {
                last = last.dropLast(1).trimEnd()
            }
            lines[lines.lastIndex] = last + "…"
        }
        return lines.take(maxLines)
    }
}
