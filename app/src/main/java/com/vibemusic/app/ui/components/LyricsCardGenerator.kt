package com.vibemusic.app.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object LyricsCardGenerator {

    suspend fun shareLyricsCard(
        context: Context,
        title: String,
        artist: String,
        artworkUri: String?,
        lines: List<String>,
        accentColor: Int,
        bgColor: Int
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val width = 1080
            val height = 1350
            val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)

            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, width.toFloat(), height.toFloat(),
                    intArrayOf(bgColor, (accentColor and 0x00FFFFFF) or (0x44 shl 24), 0xFF0A0A0A.toInt()),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

            val cardRect = RectF(72f, 110f, width - 72f, height - 110f)
            val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xCC181818.toInt()
            }
            canvas.drawRoundRect(cardRect, 48f, 48f, cardPaint)

            // Header artwork + song info
            val artBmp = loadArtworkBitmap(context, artworkUri)
            val artRect = RectF(132f, 170f, 272f, 310f)
            if (artBmp != null) {
                val scaled = Bitmap.createScaledBitmap(artBmp, 140, 140, true)
                canvas.save()
                val clipPath = android.graphics.Path().apply {
                    addRoundRect(artRect, 24f, 24f, android.graphics.Path.Direction.CW)
                }
                canvas.clipPath(clipPath)
                canvas.drawBitmap(scaled, artRect.left, artRect.top, null)
                canvas.restore()
            } else {
                val placeholderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
                canvas.drawRoundRect(artRect, 24f, 24f, placeholderPaint)
            }

            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFFFFFFF.toInt()
                textSize = 42f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFB3B3B3.toInt()
                textSize = 32f
            }
            canvas.drawText(title.take(26), 302f, 226f, titlePaint)
            canvas.drawText(artist.take(30), 302f, 276f, artistPaint)

            // Quote text
            val quoteText = lines.take(4).joinToString("\n")
            val lyricPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFFFFFFF.toInt()
                textSize = when {
                    quoteText.length > 140 -> 44f
                    quoteText.length > 80 -> 52f
                    else -> 60f
                }
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val layout = StaticLayout.Builder.obtain(
                quoteText,
                0,
                quoteText.length,
                lyricPaint,
                (width - 264)
            )
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(14f, 1.0f)
                .build()

            canvas.save()
            val yStart = 390f + ((height - 620f - layout.height) / 2f).coerceAtLeast(0f)
            canvas.translate(132f, yStart)
            layout.draw(canvas)
            canvas.restore()

            val brandPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentColor
                textSize = 30f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText("VibeMusic", 132f, height - 158f, brandPaint)

            val shareDir = File(context.cacheDir, "shared").apply { mkdirs() }
            val outFile = File(shareDir, "lyric_card_${System.currentTimeMillis()}.png")
            FileOutputStream(outFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 96, out)
            }
            bmp.recycle()

            val uri = FileProvider.getUriForFile(context, "com.vibemusic.app.fileprovider", outFile)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            withContext(Dispatchers.Main) {
                context.startActivity(Intent.createChooser(intent, "Поделиться цитатой").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            }
            true
        }.getOrDefault(false)
    }

    private fun loadArtworkBitmap(context: Context, artworkUri: String?): Bitmap? {
        if (artworkUri.isNullOrBlank()) return null
        return runCatching {
            val u = Uri.parse(artworkUri)
            when (u.scheme) {
                "file" -> u.path?.let { BitmapFactory.decodeFile(it) }
                "content" -> context.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it) }
                else -> if (artworkUri.startsWith("/")) BitmapFactory.decodeFile(artworkUri) else null
            }
        }.getOrNull()
    }
}
