package com.vibemusic.desktop.core

import java.awt.Color
import java.awt.Font
import java.awt.GradientPaint
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/**
 * Pure JVM helper rendering a clean 1080x1350 lyrics quote card PNG.
 * Works headlessly without JavaFX or GPU.
 */
object DesktopQuoteCardRenderer {
    const val CARD_WIDTH = 1080
    const val CARD_HEIGHT = 1350

    fun render(
        quote: String,
        trackTitle: String,
        artist: String,
        accentHex: Int = 0x1ED760,
        bgTopHex: Int = 0x0F172A,
        bgBottomHex: Int = 0x090D16
    ): BufferedImage {
        val img = BufferedImage(CARD_WIDTH, CARD_HEIGHT, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)

            val top = Color((bgTopHex shr 16) and 0xFF, (bgTopHex shr 8) and 0xFF, bgTopHex and 0xFF)
            val bot = Color((bgBottomHex shr 16) and 0xFF, (bgBottomHex shr 8) and 0xFF, bgBottomHex and 0xFF)
            val accent = Color((accentHex shr 16) and 0xFF, (accentHex shr 8) and 0xFF, accentHex and 0xFF)

            g.paint = GradientPaint(0f, 0f, top, CARD_WIDTH.toFloat(), CARD_HEIGHT.toFloat(), bot)
            g.fillRect(0, 0, CARD_WIDTH, CARD_HEIGHT)

            // Soft accent card frame
            g.color = Color(255, 255, 255, 18)
            g.fillRoundRect(72, 110, CARD_WIDTH - 144, CARD_HEIGHT - 220, 48, 48)
            g.color = Color(accent.red, accent.green, accent.blue, 140)
            g.fillRoundRect(112, 170, 12, 120, 12, 12)

            // Quote lines
            g.color = Color(248, 250, 252)
            g.font = Font(Font.SANS_SERIF, Font.BOLD, 54)
            val fm = g.fontMetrics
            val wrapped = wrapLines(quote.trim().ifBlank { "…" }, fm, CARD_WIDTH - 240, maxLines = 10)
            var y = 390
            for (line in wrapped) {
                g.drawString(line, 120, y)
                y += fm.height + 16
            }

            // Track footer
            g.color = accent
            g.font = Font(Font.SANS_SERIF, Font.BOLD, 34)
            g.drawString(trackTitle.trim().take(42).ifBlank { "VibeMusic" }, 120, CARD_HEIGHT - 260)

            g.color = Color(203, 213, 225)
            g.font = Font(Font.SANS_SERIF, Font.PLAIN, 28)
            g.drawString(artist.trim().take(52), 120, CARD_HEIGHT - 210)

            g.color = Color(148, 163, 184)
            g.font = Font(Font.SANS_SERIF, Font.BOLD, 24)
            g.drawString("VibeMusic", 120, CARD_HEIGHT - 148)
        } finally {
            g.dispose()
        }
        return img
    }

    fun exportPng(
        outputFile: File,
        quote: String,
        trackTitle: String,
        artist: String,
        accentHex: Int = 0x1ED760,
        bgTopHex: Int = 0x0F172A,
        bgBottomHex: Int = 0x090D16
    ): File {
        outputFile.parentFile?.mkdirs()
        val img = render(quote, trackTitle, artist, accentHex, bgTopHex, bgBottomHex)
        ImageIO.write(img, "png", outputFile)
        return outputFile
    }

    internal fun wrapLines(text: String, fm: java.awt.FontMetrics, maxWidth: Int, maxLines: Int): List<String> {
        val words = text.replace("\r", "").replace("\n", " \n ").split(Regex("\\s+")).filter { it.isNotEmpty() }
        val lines = mutableListOf<String>()
        var current = StringBuilder()
        for (word in words) {
            if (lines.size >= maxLines) break
            if (word == "\n") {
                if (current.isNotEmpty()) {
                    lines += current.toString()
                    current = StringBuilder()
                }
                continue
            }
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (fm.stringWidth(candidate) <= maxWidth || current.isEmpty()) {
                current = StringBuilder(candidate)
            } else {
                lines += current.toString()
                current = StringBuilder(word)
            }
        }
        if (current.isNotEmpty() && lines.size < maxLines) {
            lines += current.toString()
        }
        return lines
    }
}

/**
 * Pure JVM helper normalizing VLC audio output device lists (deduping, keeping safe default).
 */
data class DesktopAudioOutputOption(
    val id: String,
    val label: String,
    val isDefault: Boolean = false
)

object DesktopAudioOutputSelector {
    val DEFAULT_OPTION = DesktopAudioOutputOption(id = "", label = "Системное устройство по умолчанию", isDefault = true)

    fun normalize(rawDevices: List<Pair<String, String>>): List<DesktopAudioOutputOption> {
        val seen = linkedMapOf<String, DesktopAudioOutputOption>()
        seen[""] = DEFAULT_OPTION
        for ((rawId, rawLabel) in rawDevices) {
            val id = rawId.trim()
            if (id.isBlank()) continue
            val label = rawLabel.trim().ifBlank { id }.take(80)
            seen.putIfAbsent(id, DesktopAudioOutputOption(id = id, label = label, isDefault = false))
        }
        return seen.values.toList()
    }

    fun resolveSelectedId(savedId: String, available: List<DesktopAudioOutputOption>): String {
        val clean = savedId.trim()
        return if (available.any { it.id == clean }) clean else DEFAULT_OPTION.id
    }
}
