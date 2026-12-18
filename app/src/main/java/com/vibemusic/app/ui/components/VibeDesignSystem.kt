package com.vibemusic.app.ui.components

import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.palette.graphics.Palette
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.vibemusic.app.ui.theme.LocalCardCornerRadius
import com.vibemusic.app.ui.theme.SpotifyBlack
import com.vibemusic.app.ui.theme.SpotifyCard
import com.vibemusic.app.ui.theme.SpotifyElevated
import com.vibemusic.app.ui.theme.SpotifyGreen
import com.vibemusic.app.ui.theme.SpotifyTextPrimary
import com.vibemusic.app.ui.theme.SpotifyTextSecondary

@Composable
fun rememberArtworkDominantColor(
    artworkUri: String?,
    fallback: Color = SpotifyGreen
): Color {
    val context = LocalContext.current
    var extracted by remember(artworkUri, fallback) { mutableStateOf(fallback) }

    LaunchedEffect(artworkUri) {
        if (artworkUri.isNullOrBlank()) {
            extracted = fallback
            return@LaunchedEffect
        }
        runCatching {
            val loader = ImageLoader(context)
            val req = ImageRequest.Builder(context)
                .data(artworkUri)
                .allowHardware(false)
                .size(96)
                .build()
            val result = loader.execute(req)
            if (result is SuccessResult) {
                val bmp = (result.drawable as? BitmapDrawable)?.bitmap
                if (bmp != null) {
                    val palette = Palette.from(bmp).generate()
                    val colorInt = palette.getVibrantColor(
                        palette.getDarkVibrantColor(
                            palette.getMutedColor(fallback.hashCode())
                        )
                    )
                    if (colorInt != fallback.hashCode()) {
                        extracted = Color(colorInt)
                    }
                }
            }
        }
    }

    val animated by animateColorAsState(
        targetValue = extracted,
        animationSpec = tween(550),
        label = "dominantColor"
    )
    return animated
}

fun Modifier.vibePressScale(pressedScale: Float = 0.96f): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "pressScale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun VibeGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = LocalCardCornerRadius.current,
    tint: Color = SpotifyCard,
    borderAlpha: Float = 0.09f,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && onClick != null) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 360f),
        label = "glassScale"
    )
    val bgBrush = Brush.verticalGradient(
        colors = listOf(
            tint.copy(alpha = 0.92f),
            tint.copy(alpha = 0.68f)
        )
    )

    val baseMod = modifier
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clip(shape)
        .background(bgBrush)
        .border(1.dp, Color.White.copy(alpha = borderAlpha), shape)
        .let {
            if (onClick != null) {
                it.clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            } else it
        }

    Box(modifier = baseMod, content = content)
}

@Composable
fun VibeAmbientBackdrop(
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val animatedAccent by animateColorAsState(
        targetValue = accentColor,
        animationSpec = tween(700),
        label = "ambientBackdrop"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(260.dp)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        animatedAccent.copy(alpha = 0.24f),
                        animatedAccent.copy(alpha = 0.07f),
                        SpotifyBlack.copy(alpha = 0f)
                    )
                )
            )
    )
}

@Composable
fun PlayingEqualizerIndicator(
    isPlaying: Boolean,
    color: Color = SpotifyGreen,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "eqBars")
    val b1 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse),
        label = "b1"
    )
    val b2 by transition.animateFloat(
        initialValue = 0.85f,
        targetValue = 0.20f,
        animationSpec = infiniteRepeatable(tween(340, easing = LinearEasing), RepeatMode.Reverse),
        label = "b2"
    )
    val b3 by transition.animateFloat(
        initialValue = 0.40f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(510, easing = LinearEasing), RepeatMode.Reverse),
        label = "b3"
    )

    Canvas(modifier = modifier.size(18.dp)) {
        val bars = if (isPlaying) listOf(b1, b2, b3) else listOf(0.45f, 0.7f, 0.35f)
        val barW = size.width / 4.4f
        val gap = (size.width - barW * 3f) / 2f
        bars.forEachIndexed { i, amp ->
            val h = (size.height * amp).coerceAtLeast(3.dp.toPx())
            val x = i * (barW + gap)
            drawRoundRect(
                color = color,
                topLeft = Offset(x, size.height - h),
                size = Size(barW, h),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f)
            )
        }
    }
}

@Composable
fun VibeShimmerBox(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 10.dp
) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val shift by transition.animateFloat(
        initialValue = -300f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(tween(1150, easing = LinearEasing), RepeatMode.Restart),
        label = "shimmerShift"
    )
    val brush = Brush.linearGradient(
        colors = listOf(
            SpotifyElevated.copy(alpha = 0.45f),
            Color.White.copy(alpha = 0.14f),
            SpotifyElevated.copy(alpha = 0.45f)
        ),
        start = Offset(shift, 0f),
        end = Offset(shift + 260f, 180f)
    )
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(brush)
    )
}

@Composable
fun TrackListSkeleton(
    count: Int = 6,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        repeat(count) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                VibeShimmerBox(modifier = Modifier.size(52.dp), cornerRadius = 10.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    VibeShimmerBox(modifier = Modifier.fillMaxWidth(0.68f).height(14.dp), cornerRadius = 6.dp)
                    VibeShimmerBox(modifier = Modifier.fillMaxWidth(0.42f).height(11.dp), cornerRadius = 6.dp)
                }
                Spacer(Modifier.width(10.dp))
                VibeShimmerBox(modifier = Modifier.size(28.dp), cornerRadius = 14.dp)
            }
        }
    }
}

@Composable
fun VibeSectionHeader(
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = SpotifyTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = SpotifyTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(16.dp))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = SpotifyGreen
                )
            }
        }
    }
}

@Composable
fun <T> VibePillSelector(
    items: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 16.dp
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items.forEach { item ->
            val isSelected = item == selected
            val bgColor by animateColorAsState(
                targetValue = if (isSelected) SpotifyGreen else Color.White.copy(alpha = 0.07f),
                animationSpec = tween(200),
                label = "pillBg"
            )
            val txtColor = if (isSelected) Color.Black else SpotifyTextPrimary
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(bgColor)
                    .border(
                        width = 1.dp,
                        color = if (isSelected) SpotifyGreen else Color.White.copy(alpha = 0.09f),
                        shape = RoundedCornerShape(20.dp)
                    )
                    .clickable { onSelect(item) }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(
                    text = label(item),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = txtColor
                )
            }
        }
    }
}

@Composable
fun PlaylistCoverCollage(
    artworkUris: List<String?>,
    size: Dp,
    cornerRadius: Dp = 12.dp,
    modifier: Modifier = Modifier
) {
    val cleanUris = remember(artworkUris) {
        artworkUris.filterNotNull().filter { it.isNotBlank() }.distinct().take(4)
    }
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(SpotifyElevated, SpotifyCard)
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        when {
            cleanUris.size >= 4 -> {
                val half = size / 2
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        AsyncImage(
                            model = cleanUris[0],
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(half)
                        )
                        AsyncImage(
                            model = cleanUris[1],
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(half)
                        )
                    }
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        AsyncImage(
                            model = cleanUris[2],
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(half)
                        )
                        AsyncImage(
                            model = cleanUris[3],
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(half)
                        )
                    }
                }
            }
            cleanUris.isNotEmpty() -> {
                AsyncImage(
                    model = cleanUris.first(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(SpotifyGreen.copy(alpha = 0.35f), SpotifyElevated)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = null,
                        tint = SpotifyGreen,
                        modifier = Modifier.size(size * 0.42f)
                    )
                }
            }
        }
    }
}

@Composable
fun VibeCircleGlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    tint: Color = Color.White.copy(alpha = 0.09f),
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(tint)
            .border(1.dp, Color.White.copy(alpha = 0.11f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
        content = content
    )
}

@Composable
fun AiTrackBadge(
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val accent = Color(0xFFFF9F0A)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(accent.copy(alpha = 0.22f))
            .border(1.dp, accent.copy(alpha = 0.72f), RoundedCornerShape(6.dp))
            .padding(horizontal = if (compact) 5.dp else 7.dp, vertical = if (compact) 1.dp else 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = Icons.Default.SmartToy,
            contentDescription = "ИИ-трек",
            tint = accent,
            modifier = Modifier.size(if (compact) 10.dp else 12.dp)
        )
        Text(
            text = "ИИ-ТРЕК",
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = if (compact) 9.sp else 10.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.4.sp
            ),
            color = accent
        )
    }
}
