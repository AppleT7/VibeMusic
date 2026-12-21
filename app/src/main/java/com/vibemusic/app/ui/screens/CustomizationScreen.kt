package com.vibemusic.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.FontDownload
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.vibemusic.app.data.prefs.AppBgPreset
import com.vibemusic.app.data.prefs.AppFontStyle
import com.vibemusic.app.data.prefs.AppStylePreset
import com.vibemusic.app.data.prefs.HomeCardsStyle
import com.vibemusic.app.data.prefs.HomeHeaderStyle
import com.vibemusic.app.data.prefs.HomeLayoutConfig
import com.vibemusic.app.data.prefs.HomeLayoutPresets
import com.vibemusic.app.data.prefs.HomeShortcutsStyle
import com.vibemusic.app.data.prefs.HomeWaveStyle
import com.vibemusic.app.data.prefs.HudElementLayout
import com.vibemusic.app.data.prefs.LauncherIconStyle
import com.vibemusic.app.data.prefs.LogoShape
import com.vibemusic.app.data.prefs.MiniPlayerStyle
import com.vibemusic.app.data.prefs.NavBarStyle
import com.vibemusic.app.data.prefs.PlayButtonStyle
import com.vibemusic.app.data.prefs.PlayerDockAction
import com.vibemusic.app.data.prefs.PlayerLayoutStyle
import com.vibemusic.app.data.prefs.SavedUserThemePreset
import com.vibemusic.app.data.prefs.SeekbarStyle
import com.vibemusic.app.data.prefs.UserPreferencesState
import com.vibemusic.app.data.prefs.VisualizerStyle
import com.vibemusic.app.player.AudioVisualizerEngine
import com.vibemusic.app.ui.components.HudEditorOverlay
import com.vibemusic.app.ui.components.VisualizerStudioCard
import com.vibemusic.app.ui.components.VisualizerStudioStore
import com.vibemusic.app.ui.theme.SpotifyCard
import com.vibemusic.app.ui.theme.SpotifyGreen
import com.vibemusic.app.ui.theme.SpotifyTextPrimary
import com.vibemusic.app.ui.theme.SpotifyTextSecondary
import kotlin.math.roundToInt

private enum class ColorTarget(val label: String) {
    ACCENT("Акцент"),
    BG("Фон"),
    CARD("Карточки"),
    TEXT("Текст")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomizationScreen(
    prefs: UserPreferencesState,
    onBack: () -> Unit,
    onResetTheme: () -> Unit,
    onAccentColorChange: (Long) -> Unit,
    onCustomBgColorChange: (Long) -> Unit,
    onCustomCardColorChange: (Long) -> Unit,
    onCustomTextColorChange: (Long) -> Unit,
    onBgPresetChange: (AppBgPreset) -> Unit,
    onFontStyleChange: (AppFontStyle) -> Unit,
    onPickCustomFont: () -> Unit,
    onFontScaleChange: (Float) -> Unit,
    onCornerRadiusChange: (Int) -> Unit,
    onCardCornerRadiusChange: (Int) -> Unit,
    onCompactModeChange: (Boolean) -> Unit,
    onPickWallpaper: () -> Unit,
    onClearWallpaper: () -> Unit,
    onWallpaperAlphaChange: (Float) -> Unit,
    onLauncherIconChange: (LauncherIconStyle) -> Unit,
    onPickCustomLogo: () -> Unit,
    onClearCustomLogo: () -> Unit,
    onLogoShapeChange: (LogoShape) -> Unit,
    onLogoBorderWidthChange: (Int) -> Unit,
    onPlayerLayoutChange: (PlayerLayoutStyle) -> Unit = {},
    onApplyHudLayouts: (Map<String, HudElementLayout>) -> Unit = {},
    onOpenHudEditor: (() -> Unit)? = null,
    onVisualizerStyleChange: (VisualizerStyle) -> Unit = {},
    onSeekbarStyleChange: (SeekbarStyle) -> Unit = {},
    onShowPlayerLyricsPillChange: (Boolean) -> Unit = {},
    onKeepScreenOnChange: (Boolean) -> Unit = {},
    onHomeSectionVisibleChange: (String, Boolean) -> Unit = { _, _ -> },
    homeLayout: HomeLayoutConfig = HomeLayoutPresets.forStylePreset(prefs.stylePreset),
    onHomeLayoutChange: (HomeLayoutConfig) -> Unit = {},
    onResetHomeLayout: () -> Unit = {},
    onMeshGradientChange: (Boolean) -> Unit = {},
    onMaterialYouChange: (Boolean) -> Unit = {},
    onHapticsChange: (Boolean) -> Unit = {},
    onExportThemeCode: () -> String = { "" },
    onExportNamedThemeCode: (String) -> String = { "" },
    onImportThemeCode: (String) -> Unit = {},
    onExportThemeFile: (String) -> Unit = {},
    onImportThemeFile: () -> Unit = {},
    onApplyStylePreset: (AppStylePreset) -> Unit = {},
    onNavBarStyleChange: (NavBarStyle) -> Unit = {},
    onMiniPlayerStyleChange: (MiniPlayerStyle) -> Unit = {},
    onPlayButtonStyleChange: (PlayButtonStyle) -> Unit = {},
    onPlayerButtonScaleChange: (Float) -> Unit = {},
    onPlayerSwipeRightNextChange: (Boolean) -> Unit = {},
    onPlayerDockActionsChange: (List<PlayerDockAction>) -> Unit = {},
    savedUserPresets: List<SavedUserThemePreset> = emptyList(),
    onSaveUserPreset: (String) -> Unit = {},
    onApplyUserPreset: (SavedUserThemePreset) -> Unit = {},
    onRenameUserPreset: (String, String) -> Unit = { _, _ -> },
    onDuplicateUserPreset: (String) -> Unit = {},
    onDeleteUserPreset: (String) -> Unit = {},
    onExportUserPresetCode: (String) -> String = { "" },
    onNotify: (String) -> Unit = {}
) {
    var colorTarget by remember { mutableStateOf(ColorTarget.ACCENT) }
    var showImportCodeDialog by remember { mutableStateOf(false) }
    var showHudEditor by remember { mutableStateOf(false) }
    var showSaveUserPresetDialog by remember { mutableStateOf(false) }
    var renameUserPresetTarget by remember { mutableStateOf<SavedUserThemePreset?>(null) }
    var themeProfileName by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        VisualizerStudioStore.ensureLoaded(context, prefs.visualizerStyle)
    }
    val studioVisConfig by VisualizerStudioStore.config.collectAsState()
    val studioVisPresets by VisualizerStudioStore.userPresets.collectAsState()
    val studioVisBars = AudioVisualizerEngine.bars.collectAsState()

    val accentPresets = listOf(
        0xFF1ED760L, 0xFFA855F7L, 0xFF3B82F6L, 0xFFEF4444L,
        0xFFF97316L, 0xFFEC4899L, 0xFFFACC15L, 0xFF06B6D4L, 0xFFFFFFFFL
    )

    Box(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 140.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад", tint = SpotifyTextPrimary)
                }
                Text("Кастомизация", style = MaterialTheme.typography.titleLarge)
            }
            OutlinedButton(onClick = onResetTheme) {
                Icon(Icons.Default.Restore, contentDescription = null, tint = SpotifyTextPrimary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("По умолчанию", color = SpotifyTextPrimary)
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 0. 5 Authentic App Style Presets
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(prefs.cardCornerRadiusDp.dp))
                    .background(SpotifyCard)
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = SpotifyGreen, modifier = Modifier.size(20.dp))
                    Text("Стилистика приложения", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AppStylePreset.entries.forEach { preset ->
                        val active = prefs.stylePreset == preset && prefs.accentColorHex == preset.accentHex && prefs.bgColorHex == preset.bgHex
                        val cardShape = RoundedCornerShape(16.dp)
                        Column(
                            modifier = Modifier
                                .width(148.dp)
                                .clip(cardShape)
                                .background(Color(preset.bgHex))
                                .border(
                                    width = if (active) 2.dp else 1.dp,
                                    color = if (active) Color(preset.accentHex) else Color.White.copy(alpha = 0.14f),
                                    shape = cardShape
                                )
                                .clickable { onApplyStylePreset(preset) }
                                .padding(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Box(modifier = Modifier.size(14.dp).clip(CircleShape).background(Color(preset.accentHex)))
                                    Box(modifier = Modifier.size(14.dp).clip(CircleShape).background(Color(preset.cardHex)).border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape))
                                }
                                if (active) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = Color(preset.accentHex), modifier = Modifier.size(16.dp))
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                                color = Color(preset.textHex),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = preset.subtitle,
                                style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
                                color = Color.White.copy(alpha = 0.68f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // 0b. Saved User Theme Presets
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(prefs.cardCornerRadiusDp.dp))
                    .background(SpotifyCard)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Мои пресеты", style = MaterialTheme.typography.titleMedium)
                    Button(
                        onClick = { showSaveUserPresetDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Сохранить", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (savedUserPresets.isEmpty()) {
                    Text(
                        "Сохраните текущее оформление, чтобы переключаться в один тап.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SpotifyTextSecondary
                    )
                } else {
                    savedUserPresets.forEach { preset ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White.copy(alpha = 0.05f))
                                .clickable { onApplyUserPreset(preset) }
                                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                Box(Modifier.size(12.dp).clip(CircleShape).background(Color(preset.snapshot.accentColorHex)))
                                Box(Modifier.size(12.dp).clip(CircleShape).background(Color(preset.snapshot.bgColorHex)).border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape))
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = preset.name,
                                color = SpotifyTextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    val code = onExportUserPresetCode(preset.id)
                                    if (code.isNotBlank()) {
                                        clipboard.setText(AnnotatedString(code))
                                        onNotify("Код пресета скопирован")
                                    }
                                },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = "Поделиться", tint = SpotifyGreen, modifier = Modifier.size(16.dp))
                            }
                            IconButton(onClick = { renameUserPresetTarget = preset }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Default.Edit, contentDescription = "Переименовать", tint = SpotifyTextSecondary, modifier = Modifier.size(16.dp))
                            }
                            IconButton(onClick = { onDuplicateUserPreset(preset.id) }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Дублировать", tint = SpotifyTextSecondary, modifier = Modifier.size(16.dp))
                            }
                            IconButton(onClick = { onDeleteUserPreset(preset.id) }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Удалить", tint = Color(0xFFFF7070), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            // 1. Themes & Custom Colors
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(prefs.cardCornerRadiusDp.dp))
                    .background(SpotifyCard)
                    .padding(16.dp)
            ) {
                Text("Темы и цвета", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))

                Text("Готовые темы фона", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppBgPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = prefs.bgPreset == preset && prefs.bgColorHex == preset.bgHex,
                            onClick = { onBgPresetChange(preset) },
                            label = { Text(preset.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SpotifyGreen,
                                selectedLabelColor = Color.Black
                            )
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text("Настроить любой цвет вручную", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ColorTarget.entries.forEach { t ->
                        FilterChip(
                            selected = colorTarget == t,
                            onClick = { colorTarget = t },
                            label = { Text(t.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SpotifyGreen,
                                selectedLabelColor = Color.Black
                            )
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                val activeHex = when (colorTarget) {
                    ColorTarget.ACCENT -> prefs.accentColorHex
                    ColorTarget.BG -> prefs.bgColorHex
                    ColorTarget.CARD -> prefs.cardColorHex
                    ColorTarget.TEXT -> prefs.textColorHex
                }
                val applyHex: (Long) -> Unit = { hex ->
                    when (colorTarget) {
                        ColorTarget.ACCENT -> onAccentColorChange(hex)
                        ColorTarget.BG -> onCustomBgColorChange(hex)
                        ColorTarget.CARD -> onCustomCardColorChange(hex)
                        ColorTarget.TEXT -> onCustomTextColorChange(hex)
                    }
                }

                if (colorTarget == ColorTarget.ACCENT) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        accentPresets.forEach { hex ->
                            val selected = activeHex == hex
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(hex))
                                    .border(
                                        width = if (selected) 2.dp else 0.dp,
                                        color = if (selected) Color.White else Color.Transparent,
                                        shape = CircleShape
                                    )
                                    .clickable { applyHex(hex) },
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }

                val curColor = Color(activeHex)
                val r = (curColor.red * 255).toInt()
                val g = (curColor.green * 255).toInt()
                val b = (curColor.blue * 255).toInt()

                CustomRgbRow("R", r, Color(0xFFFF5252)) { nr ->
                    applyHex((0xFFL shl 24) or (nr.toLong() shl 16) or (g.toLong() shl 8) or b.toLong())
                }
                CustomRgbRow("G", g, Color(0xFF1ED760)) { ng ->
                    applyHex((0xFFL shl 24) or (r.toLong() shl 16) or (ng.toLong() shl 8) or b.toLong())
                }
                CustomRgbRow("B", b, Color(0xFF3B82F6)) { nb ->
                    applyHex((0xFFL shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or nb.toLong())
                }
            }

            // 2. Fonts & Typography
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(prefs.cardCornerRadiusDp.dp))
                    .background(SpotifyCard)
                    .padding(16.dp)
            ) {
                Text("Шрифты и размер текста", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppFontStyle.entries.filter { it != AppFontStyle.CUSTOM || prefs.customFontPath != null }.forEach { style ->
                        FilterChip(
                            selected = prefs.fontStyle == style,
                            onClick = { onFontStyleChange(style) },
                            label = { Text(style.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SpotifyGreen,
                                selectedLabelColor = Color.Black
                            )
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onPickCustomFont,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.FontDownload, contentDescription = null, tint = SpotifyGreen, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Загрузить свой шрифт (.ttf / .otf)", color = SpotifyTextPrimary)
                }
                Spacer(Modifier.height(10.dp))
                Text("Масштаб шрифта: ${String.format("%.2fx", prefs.fontScale)}", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = prefs.fontScale,
                    onValueChange = onFontScaleChange,
                    valueRange = 0.80f..1.35f,
                    colors = SliderDefaults.colors(thumbColor = SpotifyGreen, activeTrackColor = SpotifyGreen)
                )
            }

            // 3. Geometry & Layout
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(prefs.cardCornerRadiusDp.dp))
                    .background(SpotifyCard)
                    .padding(16.dp)
            ) {
                Text("Геометрия и интерфейс", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Text("Скругление обложек: ${prefs.cornerRadiusDp} dp", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = prefs.cornerRadiusDp.toFloat(),
                    onValueChange = { onCornerRadiusChange(it.toInt()) },
                    valueRange = 0f..28f,
                    colors = SliderDefaults.colors(thumbColor = SpotifyGreen, activeTrackColor = SpotifyGreen)
                )
                Text("Скругление карточек: ${prefs.cardCornerRadiusDp} dp", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = prefs.cardCornerRadiusDp.toFloat(),
                    onValueChange = { onCardCornerRadiusChange(it.toInt()) },
                    valueRange = 0f..24f,
                    colors = SliderDefaults.colors(thumbColor = SpotifyGreen, activeTrackColor = SpotifyGreen)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Компактный режим", color = SpotifyTextPrimary)
                        Text("Уменьшенные обложки и отступы в списках", style = MaterialTheme.typography.labelMedium)
                    }
                    Switch(
                        checked = prefs.compactMode,
                        onCheckedChange = onCompactModeChange,
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = SpotifyGreen)
                    )
                }
            }

            // 4. Launcher Icon & In-App Logo Editor
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(prefs.cardCornerRadiusDp.dp))
                    .background(SpotifyCard)
                    .padding(16.dp)
            ) {
                Text("Иконка приложения и логотип", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Иконка на рабочем столе (Android позволяет переключать между встроенными стилями):",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LauncherIconStyle.entries.forEach { iconStyle ->
                        val selected = prefs.launcherIcon == iconStyle
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onLauncherIconChange(iconStyle) }
                                .padding(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF121212))
                                    .border(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) SpotifyGreen else Color.White.copy(alpha = 0.2f),
                                        shape = RoundedCornerShape(12.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                val previewVec = when (iconStyle) {
                                    LauncherIconStyle.GREEN -> Icons.Default.GraphicEq
                                    LauncherIconStyle.AMOLED -> Icons.Default.MusicNote
                                    LauncherIconStyle.PURPLE -> Icons.Default.Album
                                    LauncherIconStyle.BLUE -> Icons.Default.PlayCircle
                                    LauncherIconStyle.RED -> Icons.Default.Headphones
                                    LauncherIconStyle.GOLD -> Icons.Default.Star
                                }
                                Icon(
                                    imageVector = previewVec,
                                    contentDescription = iconStyle.label,
                                    tint = Color(iconStyle.previewColorHex),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = iconStyle.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) SpotifyGreen else SpotifyTextSecondary
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text("Свой логотип в шапке приложения (любая картинка + редактор):", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(10.dp))

                // Live logo preview
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    val shape = when (prefs.customLogoShape) {
                        LogoShape.CIRCLE -> CircleShape
                        LogoShape.ROUNDED -> RoundedCornerShape(12.dp)
                        LogoShape.SQUARE -> RoundedCornerShape(0.dp)
                    }
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(shape)
                            .background(Color(0xFF121212))
                            .border(prefs.customLogoBorderWidthDp.dp, SpotifyGreen, shape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!prefs.customLogoUri.isNullOrBlank()) {
                            AsyncImage(
                                model = prefs.customLogoUri,
                                contentDescription = "Логотип",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(Icons.Default.MusicNote, contentDescription = null, tint = SpotifyGreen, modifier = Modifier.size(28.dp))
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Button(
                            onClick = onPickCustomLogo,
                            colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Выбрать картинку", fontWeight = FontWeight.Bold)
                        }
                        if (!prefs.customLogoUri.isNullOrBlank()) {
                            OutlinedButton(onClick = onClearCustomLogo, modifier = Modifier.fillMaxWidth()) {
                                Text("Убрать логотип", color = SpotifyTextPrimary)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LogoShape.entries.forEach { sh ->
                        FilterChip(
                            selected = prefs.customLogoShape == sh,
                            onClick = { onLogoShapeChange(sh) },
                            label = { Text(sh.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SpotifyGreen,
                                selectedLabelColor = Color.Black
                            )
                        )
                    }
                }
                Text("Толщина рамки логотипа: ${prefs.customLogoBorderWidthDp} dp", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = prefs.customLogoBorderWidthDp.toFloat(),
                    onValueChange = { onLogoBorderWidthChange(it.toInt()) },
                    valueRange = 0f..6f,
                    colors = SliderDefaults.colors(thumbColor = SpotifyGreen, activeTrackColor = SpotifyGreen)
                )
            }

            // 5. Wallpaper
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(prefs.cardCornerRadiusDp.dp))
                    .background(SpotifyCard)
                    .padding(16.dp)
            ) {
                Text("Обои на фон", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onPickWallpaper,
                        colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Выбрать", fontWeight = FontWeight.Bold)
                    }
                    if (!prefs.wallpaperUri.isNullOrBlank()) {
                        OutlinedButton(onClick = onClearWallpaper, modifier = Modifier.weight(1f)) {
                            Text("Сбросить", color = SpotifyTextPrimary)
                        }
                    }
                }
                if (!prefs.wallpaperUri.isNullOrBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text("Яркость обоев: ${(prefs.wallpaperAlpha * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = prefs.wallpaperAlpha,
                        onValueChange = onWallpaperAlphaChange,
                        valueRange = 0.05f..0.75f,
                        colors = SliderDefaults.colors(thumbColor = SpotifyGreen, activeTrackColor = SpotifyGreen)
                    )
                }
            }

            // 6. Player Look, Visualizer, Material You & Haptics
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(prefs.cardCornerRadiusDp.dp))
                    .background(SpotifyCard)
                    .padding(16.dp)
            ) {
                Text("Плеер 2.0 и эффекты", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Text("Стиль экрана плеера", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PlayerLayoutStyle.entries.forEach { layout ->
                        FilterChip(
                            selected = prefs.playerLayout == layout,
                            onClick = { onPlayerLayoutChange(layout) },
                            label = { Text(layout.label) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = SpotifyGreen, selectedLabelColor = Color.Black)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = {
                        if (onOpenHudEditor != null) onOpenHudEditor() else showHudEditor = true
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, tint = SpotifyGreen, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Редактор экрана плеера", color = SpotifyTextPrimary, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(8.dp))
                Text("Стиль ползунка перемотки", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SeekbarStyle.entries.forEach { sb ->
                        FilterChip(
                            selected = prefs.seekbarStyle == sb,
                            onClick = { onSeekbarStyleChange(sb) },
                            label = { Text(sb.label) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = SpotifyGreen, selectedLabelColor = Color.Black)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Строчка текста песни в плеере", color = SpotifyTextPrimary, modifier = Modifier.weight(1f))
                    Switch(checked = prefs.showPlayerLyricsPill, onCheckedChange = onShowPlayerLyricsPillChange, colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = SpotifyGreen))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Не гасить экран на тексте и клипе", color = SpotifyTextPrimary, modifier = Modifier.weight(1f))
                    Switch(checked = prefs.keepScreenOnLyricsVideo, onCheckedChange = onKeepScreenOnChange, colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = SpotifyGreen))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Живой Mesh-градиент в плеере", color = SpotifyTextPrimary, modifier = Modifier.weight(1f))
                    Switch(checked = prefs.meshGradientBg, onCheckedChange = onMeshGradientChange, colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = SpotifyGreen))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Material You (цвета системы)", color = SpotifyTextPrimary, modifier = Modifier.weight(1f))
                    Switch(checked = prefs.materialYouDynamic, onCheckedChange = onMaterialYouChange, colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = SpotifyGreen))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Тактильный отклик (вибрация)", color = SpotifyTextPrimary, modifier = Modifier.weight(1f))
                    Switch(checked = prefs.hapticsEnabled, onCheckedChange = onHapticsChange, colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = SpotifyGreen))
                }
            }

            // 6a. Shell & Player Buttons Constructor
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(prefs.cardCornerRadiusDp.dp))
                    .background(SpotifyCard)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Конструктор оболочки и плеера", style = MaterialTheme.typography.titleMedium)

                Text("Нижняя панель вкладок", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NavBarStyle.entries.forEach { st ->
                        FilterChip(
                            selected = prefs.navBarStyle == st,
                            onClick = { onNavBarStyleChange(st) },
                            label = { Text(st.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SpotifyGreen,
                                selectedLabelColor = Color.Black
                            )
                        )
                    }
                }

                Text("Стиль мини-плеера", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MiniPlayerStyle.entries.forEach { st ->
                        FilterChip(
                            selected = prefs.miniPlayerStyle == st,
                            onClick = { onMiniPlayerStyleChange(st) },
                            label = { Text(st.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SpotifyGreen,
                                selectedLabelColor = Color.Black
                            )
                        )
                    }
                }

                Text("Форма кнопки Play", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PlayButtonStyle.entries.forEach { st ->
                        FilterChip(
                            selected = prefs.playButtonStyle == st,
                            onClick = { onPlayButtonStyleChange(st) },
                            label = { Text(st.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SpotifyGreen,
                                selectedLabelColor = Color.Black
                            )
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Размер кнопок плеера", color = SpotifyTextPrimary)
                    Text("${(prefs.playerButtonScale * 100).roundToInt()}%", color = SpotifyGreen, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = prefs.playerButtonScale,
                    onValueChange = { onPlayerButtonScaleChange(it) },
                    valueRange = 0.75f..1.35f,
                    colors = SliderDefaults.colors(thumbColor = SpotifyGreen, activeTrackColor = SpotifyGreen)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Свайп вправо = следующий трек", color = SpotifyTextPrimary, modifier = Modifier.weight(1f))
                    Switch(
                        checked = prefs.playerSwipeRightNext,
                        onCheckedChange = onPlayerSwipeRightNextChange,
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = SpotifyGreen)
                    )
                }
            }

            // 6b-custom. Player Bottom Dock Buttons Constructor
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(prefs.cardCornerRadiusDp.dp))
                    .background(SpotifyCard)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val activeActions = prefs.playerDockActions.ifEmpty { PlayerDockAction.defaultDock }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Конструктор кнопок плеера", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { onPlayerDockActionsChange(PlayerDockAction.defaultDock) }) {
                        Text("Сбросить", color = SpotifyGreen)
                    }
                }
                Text(
                    "Меняйте порядок кнопок стрелками, удаляйте ненужные или добавляйте свои:",
                    style = MaterialTheme.typography.bodyMedium
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    activeActions.forEachIndexed { idx, action ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White.copy(alpha = 0.05f))
                                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${idx + 1}. ${action.label}",
                                color = SpotifyTextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                enabled = idx > 0,
                                onClick = {
                                    val mutable = activeActions.toMutableList()
                                    val tmp = mutable[idx - 1]
                                    mutable[idx - 1] = mutable[idx]
                                    mutable[idx] = tmp
                                    onPlayerDockActionsChange(mutable)
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = "Выше",
                                    tint = if (idx > 0) SpotifyGreen else SpotifyTextSecondary.copy(alpha = 0.3f)
                                )
                            }
                            IconButton(
                                enabled = idx < activeActions.lastIndex,
                                onClick = {
                                    val mutable = activeActions.toMutableList()
                                    val tmp = mutable[idx + 1]
                                    mutable[idx + 1] = mutable[idx]
                                    mutable[idx] = tmp
                                    onPlayerDockActionsChange(mutable)
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Ниже",
                                    tint = if (idx < activeActions.lastIndex) SpotifyGreen else SpotifyTextSecondary.copy(alpha = 0.3f)
                                )
                            }
                            IconButton(
                                enabled = activeActions.size > 1,
                                onClick = {
                                    onPlayerDockActionsChange(activeActions.filterNot { it == action })
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Убрать",
                                    tint = if (activeActions.size > 1) Color(0xFFFF7070) else SpotifyTextSecondary.copy(alpha = 0.3f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                val availableToAdd = PlayerDockAction.entries.filterNot { activeActions.contains(it) }
                if (availableToAdd.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text("Добавить кнопку в плеер:", style = MaterialTheme.typography.labelMedium, color = SpotifyGreen)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        availableToAdd.forEach { action ->
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(SpotifyGreen.copy(alpha = 0.14f))
                                    .border(1.dp, SpotifyGreen.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                                    .clickable { onPlayerDockActionsChange(activeActions + action) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, tint = SpotifyGreen, modifier = Modifier.size(14.dp))
                                Text(action.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = SpotifyTextPrimary)
                            }
                        }
                    }
                }
            }

            // 6b. Home Screen Section Builder (1-to-1 per platform + fully customizable)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(prefs.cardCornerRadiusDp.dp))
                    .background(SpotifyCard)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val activeHomeLayout = remember(homeLayout) { homeLayout.normalized() }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Конструктор Главного экрана", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    TextButton(onClick = onResetHomeLayout) {
                        Text("Сбросить", color = SpotifyGreen)
                    }
                }
                Text(
                    "Настройте каждый блок или соберите свой главный экран. Выбор стиля выше автоматически ставит готовую раскладку.",
                    style = MaterialTheme.typography.bodyMedium
                )

                Text("Шапка", style = MaterialTheme.typography.labelMedium, color = SpotifyGreen, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HomeHeaderStyle.entries.forEach { style ->
                        FilterChip(
                            selected = activeHomeLayout.headerStyle == style,
                            onClick = { onHomeLayoutChange(activeHomeLayout.copy(headerStyle = style)) },
                            label = { Text(style.label, fontSize = 12.sp, maxLines = 1, softWrap = false) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SpotifyGreen,
                                selectedLabelColor = Color.Black
                            )
                        )
                    }
                }

                Text("Блок «Моя волна»", style = MaterialTheme.typography.labelMedium, color = SpotifyGreen, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HomeWaveStyle.entries.forEach { style ->
                        FilterChip(
                            selected = activeHomeLayout.waveStyle == style,
                            onClick = { onHomeLayoutChange(activeHomeLayout.copy(waveStyle = style)) },
                            label = { Text(style.label, fontSize = 12.sp, maxLines = 1, softWrap = false) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SpotifyGreen,
                                selectedLabelColor = Color.Black
                            )
                        )
                    }
                }

                Text("Быстрый доступ", style = MaterialTheme.typography.labelMedium, color = SpotifyGreen, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HomeShortcutsStyle.entries.forEach { style ->
                        FilterChip(
                            selected = activeHomeLayout.shortcutsStyle == style,
                            onClick = { onHomeLayoutChange(activeHomeLayout.copy(shortcutsStyle = style)) },
                            label = { Text(style.label, fontSize = 12.sp, maxLines = 1, softWrap = false) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SpotifyGreen,
                                selectedLabelColor = Color.Black
                            )
                        )
                    }
                }

                Text("Карточки подборок", style = MaterialTheme.typography.labelMedium, color = SpotifyGreen, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HomeCardsStyle.entries.forEach { style ->
                        FilterChip(
                            selected = activeHomeLayout.cardsStyle == style,
                            onClick = { onHomeLayoutChange(activeHomeLayout.copy(cardsStyle = style)) },
                            label = { Text(style.label, fontSize = 12.sp, maxLines = 1, softWrap = false) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SpotifyGreen,
                                selectedLabelColor = Color.Black
                            )
                        )
                    }
                }

                Spacer(Modifier.height(2.dp))
                Text("Разделы и порядок", style = MaterialTheme.typography.labelMedium, color = SpotifyGreen, fontWeight = FontWeight.Bold)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val ordered = activeHomeLayout.sectionOrder
                    ordered.forEachIndexed { idx, section ->
                        val enabled = activeHomeLayout.isVisible(section)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White.copy(alpha = 0.05f))
                                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${idx + 1}. ${section.label}",
                                color = if (enabled) SpotifyTextPrimary else SpotifyTextSecondary,
                                fontWeight = if (enabled) FontWeight.SemiBold else FontWeight.Normal,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                enabled = idx > 0,
                                onClick = { onHomeLayoutChange(activeHomeLayout.moveSectionUp(section)) },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    Icons.Default.KeyboardArrowUp,
                                    contentDescription = "Выше",
                                    tint = if (idx > 0) SpotifyGreen else SpotifyTextSecondary.copy(alpha = 0.3f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                enabled = idx < ordered.lastIndex,
                                onClick = { onHomeLayoutChange(activeHomeLayout.moveSectionDown(section)) },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Ниже",
                                    tint = if (idx < ordered.lastIndex) SpotifyGreen else SpotifyTextSecondary.copy(alpha = 0.3f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                            Switch(
                                checked = enabled,
                                onCheckedChange = { checked ->
                                    onHomeLayoutChange(activeHomeLayout.withSectionVisible(section, checked))
                                    section.legacyKey?.let { key ->
                                        onHomeSectionVisibleChange(key, checked)
                                    }
                                },
                                colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = SpotifyGreen)
                            )
                        }
                    }
                }
            }

            // 6c. Custom Audio Visualizer Studio
            VisualizerStudioCard(
                config = studioVisConfig,
                userPresets = studioVisPresets,
                barsState = studioVisBars,
                accentColor = SpotifyGreen,
                cardCornerDp = prefs.cardCornerRadiusDp,
                onConfigChange = { cfg ->
                    VisualizerStudioStore.updateConfig(context, cfg)
                    onVisualizerStyleChange(cfg.toLegacyStyle())
                },
                onSavePreset = { name ->
                    VisualizerStudioStore.savePreset(context, name)
                    onNotify("Пресет визуализатора «$name» сохранён")
                },
                onRenamePreset = { id, name ->
                    VisualizerStudioStore.renamePreset(context, id, name)
                },
                onDuplicatePreset = { id ->
                    VisualizerStudioStore.duplicatePreset(context, id)
                },
                onDeletePreset = { id ->
                    VisualizerStudioStore.deletePreset(context, id)
                }
            )

            // 7. Theme Export / Import (Share Code + .json)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(prefs.cardCornerRadiusDp.dp))
                    .background(SpotifyCard)
                    .padding(16.dp)
            ) {
                Text("Экспорт и импорт оформления", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = themeProfileName,
                    onValueChange = { themeProfileName = it },
                    label = { Text("Название вашей темы (необязательно)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val code = onExportNamedThemeCode(themeProfileName).ifBlank { onExportThemeCode() }
                            clipboard.setText(AnnotatedString(code))
                            onNotify("Конфиг VM2 скопирован в буфер!")
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.ContentCopy, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Скопировать", fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        onClick = {
                            val code = onExportNamedThemeCode(themeProfileName).ifBlank { onExportThemeCode() }
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                val label = themeProfileName.trim().ifBlank { "Мой стиль VibeMusic" }
                                putExtra(Intent.EXTRA_TEXT, "$label — вставьте в VibeMusic (Кастомизация -> Вставить):\n$code")
                            }
                            context.startActivity(Intent.createChooser(send, "Поделиться стилем"))
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Share, null, tint = SpotifyGreen, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Поделиться", fontSize = 13.sp, color = SpotifyTextPrimary, maxLines = 1, softWrap = false)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { showImportCodeDialog = true },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.ContentPaste, null, tint = SpotifyGreen, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Вставить код", fontSize = 13.sp, color = SpotifyTextPrimary, maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        onClick = { onExportThemeFile(themeProfileName) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.FileUpload, null, tint = SpotifyGreen, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("В .json", fontSize = 13.sp, color = SpotifyTextPrimary, maxLines = 1, softWrap = false)
                    }
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onImportThemeFile,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.FileDownload, null, tint = SpotifyGreen, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Загрузить конфиг из файла (.json)", color = SpotifyTextPrimary)
                }
            }
        }
    }

        if (showHudEditor) {
            HudEditorOverlay(
                prefs = prefs,
                initialLayouts = prefs.hudLayouts,
                onSave = { layouts ->
                    onApplyHudLayouts(layouts)
                    showHudEditor = false
                    onNotify("Раскладка сохранена")
                },
                onDismiss = { showHudEditor = false },
                onNotify = onNotify
            )
        }
    }

    if (showSaveUserPresetDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSaveUserPresetDialog = false },
            containerColor = Color(0xFF1E1F26),
            title = { Text("Сохранить пресет темы", color = SpotifyTextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Название") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveUserPreset(name.trim().ifBlank { "Мой стиль" })
                        showSaveUserPresetDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black)
                ) { Text("Сохранить", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showSaveUserPresetDialog = false }) { Text("Отмена", color = SpotifyTextSecondary) }
            }
        )
    }

    renameUserPresetTarget?.let { target ->
        var name by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameUserPresetTarget = null },
            containerColor = Color(0xFF1E1F26),
            title = { Text("Переименовать", color = SpotifyTextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameUserPreset(target.id, name)
                        renameUserPresetTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black)
                ) { Text("Готово", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { renameUserPresetTarget = null }) { Text("Отмена", color = SpotifyTextSecondary) }
            }
        )
    }

    if (showImportCodeDialog) {
        var codeInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportCodeDialog = false },
            containerColor = Color(0xFF282828),
            title = { Text("Импорт конфига стиля", color = SpotifyTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = { codeInput = it },
                        label = { Text("Код VM2:... / VM1:... или JSON") },
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = {
                            val clip = clipboard.getText()?.text.orEmpty()
                            if (clip.isNotBlank()) codeInput = clip
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.ContentPaste, null, tint = SpotifyGreen, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Вставить из буфера обмена", color = SpotifyTextPrimary)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onImportThemeCode(codeInput)
                    showImportCodeDialog = false
                }) { Text("Применить", color = SpotifyGreen) }
            },
            dismissButton = {
                TextButton(onClick = { showImportCodeDialog = false }) { Text("Отмена", color = SpotifyTextSecondary) }
            }
        )
    }
}

@Composable
private fun CustomRgbRow(
    label: String,
    value: Int,
    color: Color,
    onValueChange: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = color, fontWeight = FontWeight.Bold, modifier = Modifier.width(22.dp))
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(it.toInt().coerceIn(0, 255)) },
            valueRange = 0f..255f,
            colors = SliderDefaults.colors(thumbColor = color, activeTrackColor = color),
            modifier = Modifier.weight(1f)
        )
        Text("$value", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(34.dp))
    }
}
