package com.vibemusic.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import com.vibemusic.app.data.prefs.AppStylePreset

enum class SearchLibraryLayout {
    VIBEMUSIC,
    SPOTIFY_SQUARES,
    APPLE_EDITORIAL,
    SOUNDCLOUD_DENSE,
    YANDEX_BENTO,
    DEEZER_BENTO
}

data class SearchLibraryStyleSpec(
    val layout: SearchLibraryLayout,
    val accentHex: Long,
    val accentTextHex: Long,
    val backgroundHex: Long,
    val surfaceHex: Long,
    val elevatedHex: Long,
    val cardHex: Long,
    val textHex: Long,
    val secondaryTextHex: Long,
    val pagePaddingDp: Int,
    val cardCornerRadiusDp: Int,
    val rowCornerRadiusDp: Int,
    val categoryCornerRadiusDp: Int,
    val searchFieldCornerRadiusDp: Int,
    val rowVerticalPaddingDp: Int,
    val rowVerticalSpacingDp: Int,
    val rowHorizontalPaddingDp: Int,
    val categoryTileHeightDp: Int,
    val categoryGridGapDp: Int,
    val compact: Boolean,
    val squareCategoryTiles: Boolean,
    val editorialHeader: Boolean,
    val thinDividers: Boolean,
    val waveAccent: Boolean,
    val bentoCards: Boolean,
    val useAmbientBackdrop: Boolean,
    val keepCategoryPalette: Boolean,
    val borderAlpha: Float,
    val rowBackgroundAlpha: Float
)

object SearchLibraryStyleMapper {
    fun from(preset: AppStylePreset): SearchLibraryStyleSpec {
        val common = SearchLibraryStyleSpec(
            layout = SearchLibraryLayout.VIBEMUSIC,
            accentHex = preset.accentHex,
            accentTextHex = 0xFF000000,
            backgroundHex = preset.bgHex,
            surfaceHex = preset.surfaceHex,
            elevatedHex = preset.cardHex,
            cardHex = preset.cardHex,
            textHex = preset.textHex,
            secondaryTextHex = 0xFFB3B3B3,
            pagePaddingDp = 16,
            cardCornerRadiusDp = preset.cardCornerRadiusDp,
            rowCornerRadiusDp = 14,
            categoryCornerRadiusDp = 16,
            searchFieldCornerRadiusDp = 24,
            rowVerticalPaddingDp = 8,
            rowVerticalSpacingDp = 3,
            rowHorizontalPaddingDp = 10,
            categoryTileHeightDp = 82,
            categoryGridGapDp = 10,
            compact = false,
            squareCategoryTiles = false,
            editorialHeader = false,
            thinDividers = false,
            waveAccent = false,
            bentoCards = false,
            useAmbientBackdrop = true,
            keepCategoryPalette = true,
            borderAlpha = 0.14f,
            rowBackgroundAlpha = 0.035f
        )
        return when (preset) {
            AppStylePreset.VIBEMUSIC -> common
            AppStylePreset.SPOTIFY -> common.copy(
                layout = SearchLibraryLayout.SPOTIFY_SQUARES,
                accentTextHex = 0xFF000000,
                pagePaddingDp = 12,
                cardCornerRadiusDp = 10,
                rowCornerRadiusDp = 8,
                categoryCornerRadiusDp = 6,
                searchFieldCornerRadiusDp = 12,
                rowVerticalPaddingDp = 5,
                rowVerticalSpacingDp = 2,
                rowHorizontalPaddingDp = 8,
                categoryGridGapDp = 8,
                compact = true,
                squareCategoryTiles = true,
                useAmbientBackdrop = false,
                borderAlpha = 0f,
                rowBackgroundAlpha = 0.025f
            )
            AppStylePreset.APPLE -> common.copy(
                layout = SearchLibraryLayout.APPLE_EDITORIAL,
                accentTextHex = 0xFFFFFFFF,
                pagePaddingDp = 18,
                cardCornerRadiusDp = 22,
                rowCornerRadiusDp = 16,
                categoryCornerRadiusDp = 20,
                searchFieldCornerRadiusDp = 20,
                rowVerticalPaddingDp = 10,
                rowVerticalSpacingDp = 5,
                rowHorizontalPaddingDp = 12,
                categoryTileHeightDp = 92,
                categoryGridGapDp = 12,
                editorialHeader = true,
                thinDividers = true,
                useAmbientBackdrop = false,
                keepCategoryPalette = false,
                borderAlpha = 0.07f,
                rowBackgroundAlpha = 0.02f
            )
            AppStylePreset.SOUNDCLOUD -> common.copy(
                layout = SearchLibraryLayout.SOUNDCLOUD_DENSE,
                accentTextHex = 0xFF000000,
                pagePaddingDp = 12,
                cardCornerRadiusDp = 6,
                rowCornerRadiusDp = 6,
                categoryCornerRadiusDp = 6,
                searchFieldCornerRadiusDp = 8,
                rowVerticalPaddingDp = 5,
                rowVerticalSpacingDp = 2,
                rowHorizontalPaddingDp = 8,
                categoryTileHeightDp = 70,
                categoryGridGapDp = 6,
                compact = true,
                waveAccent = true,
                useAmbientBackdrop = false,
                keepCategoryPalette = false,
                borderAlpha = 0f,
                rowBackgroundAlpha = 0.04f
            )
            AppStylePreset.YANDEX -> common.copy(
                layout = SearchLibraryLayout.YANDEX_BENTO,
                accentTextHex = 0xFF000000,
                pagePaddingDp = 16,
                cardCornerRadiusDp = 20,
                rowCornerRadiusDp = 18,
                categoryCornerRadiusDp = 20,
                searchFieldCornerRadiusDp = 20,
                rowVerticalPaddingDp = 9,
                rowVerticalSpacingDp = 5,
                rowHorizontalPaddingDp = 12,
                categoryTileHeightDp = 92,
                categoryGridGapDp = 10,
                bentoCards = true,
                useAmbientBackdrop = false,
                keepCategoryPalette = false,
                borderAlpha = 0.05f,
                rowBackgroundAlpha = 0.05f
            )
            AppStylePreset.DEEZER -> common.copy(
                layout = SearchLibraryLayout.DEEZER_BENTO,
                accentTextHex = 0xFFFFFFFF,
                pagePaddingDp = 16,
                cardCornerRadiusDp = 20,
                rowCornerRadiusDp = 18,
                categoryCornerRadiusDp = 20,
                searchFieldCornerRadiusDp = 20,
                rowVerticalPaddingDp = 9,
                rowVerticalSpacingDp = 5,
                rowHorizontalPaddingDp = 12,
                categoryTileHeightDp = 92,
                categoryGridGapDp = 10,
                bentoCards = true,
                useAmbientBackdrop = false,
                keepCategoryPalette = false,
                borderAlpha = 0.05f,
                rowBackgroundAlpha = 0.05f
            )
        }
    }
}

@androidx.compose.runtime.Composable
fun PresetCircleButton(
    onClick: () -> Unit,
    accent: Color,
    size: Dp = 44.dp,
    tint: Color = accent.copy(alpha = 0.18f),
    content: @androidx.compose.runtime.Composable BoxScope.() -> Unit
) {
    Box(
        modifier = Modifier
            .width(size)
            .height(size)
            .clip(CircleShape)
            .background(tint)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
        content = content
    )
}

@androidx.compose.runtime.Composable
fun PresetWaveAccent(
    color: Color,
    modifier: Modifier = Modifier
) {
    val heights = listOf(5, 9, 14, 8, 17, 11, 6, 13, 8, 4)
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        heights.forEachIndexed { index, height ->
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .height(height.dp)
                    .clip(CircleShape)
                    .background(color.copy(alpha = if (index % 3 == 0) 0.55f else 0.9f))
            )
            if (index != heights.lastIndex) Spacer(Modifier.width(2.dp))
        }
    }
}


@androidx.compose.runtime.Composable
fun SearchModeSelector(
    selectedOnline: Boolean,
    localTrackCount: Int,
    style: SearchLibraryStyleSpec,
    onSelect: (Boolean) -> Unit
) {
    val accent = Color(style.accentHex)
    val selectedText = Color(style.accentTextHex)
    val textColor = Color(style.textHex)
    val surface = Color(style.surfaceHex)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = style.pagePaddingDp.dp),
        horizontalArrangement = Arrangement.spacedBy(if (style.compact) 6.dp else 8.dp)
    ) {
        listOf(
            true to "Онлайн (найти и скачать)",
            false to "В медиатеке ($localTrackCount)"
        ).forEach { (online, label) ->
            val selected = selectedOnline == online
            val shape = androidx.compose.foundation.shape.RoundedCornerShape(
                if (style.layout == SearchLibraryLayout.APPLE_EDITORIAL) 20.dp else style.rowCornerRadiusDp.dp
            )
            Box(
                modifier = Modifier
                    .clip(shape)
                    .background(if (selected) accent else surface)
                    .clickable { onSelect(online) }
                    .padding(horizontal = if (style.compact) 12.dp else 14.dp, vertical = 9.dp)
            ) {
                Text(
                    text = label,
                    color = if (selected) selectedText else textColor,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                )
            }
        }
    }
}
