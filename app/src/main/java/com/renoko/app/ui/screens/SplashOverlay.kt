package com.renoko.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.renoko.app.R
import com.renoko.app.ui.components.BrandHeart
import com.renoko.app.ui.components.RenokoIcons
import com.renoko.app.ui.theme.LocalRenokoColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class SplashTileSpec(
    val icon: ImageVector,
    val x: Float,
    val y: Float
)

private val SPLASH_TILES: List<SplashTileSpec> by lazy {
    listOf(
        SplashTileSpec(RenokoIcons.Pill, 14f, 220f),
        SplashTileSpec(RenokoIcons.Calendar, 6f, 316f),
        SplashTileSpec(RenokoIcons.FirstAid, 30f, 411f),
        SplashTileSpec(RenokoIcons.ClinicPlus, 324f, 220f),
        SplashTileSpec(RenokoIcons.Drop, 308f, 411f)
    )
}

/**
 * Exact Figma "splash / final" (64:2) matching src/features/splash/animated-splash.tsx:
 * vertical background -> primaryContainer gradient, beating BrandHeart, 40sp Renoko wordmark,
 * soft white GlowHeart, bobbing mascot, ground shadow, and 5 floating bordered feature tiles.
 * Reads animated values inside graphicsLayer / Canvas draw scopes so BoxWithConstraints does not
 * recompose every frame during window surface sync.
 */
@Composable
fun AnimatedSplashOverlay(
    visible: Boolean,
    onHidden: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val ext = LocalRenokoColors.current
    val density = LocalDensity.current

    val exitAlpha = remember { Animatable(1f) }
    val glowIn = remember { Animatable(0f) }
    val mascotIn = remember { Animatable(0f) }
    val brandIn = remember { Animatable(0f) }
    val taglineIn = remember { Animatable(0f) }
    val tileIns = remember { List(5) { Animatable(0f) } }
    val idleActive = remember { androidx.compose.runtime.mutableStateOf(false) }

    LaunchedEffect(Unit) {
        androidx.compose.runtime.withFrameNanos { }
        idleActive.value = true
        launch { glowIn.animateTo(1f, tween(600, easing = FastOutSlowInEasing)) }
        launch {
            delay(150)
            mascotIn.animateTo(1f, spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessLow))
        }
        launch {
            delay(250)
            brandIn.animateTo(1f, tween(500, easing = FastOutSlowInEasing))
        }
        launch {
            delay(450)
            taglineIn.animateTo(1f, tween(500, easing = FastOutSlowInEasing))
        }
        tileIns.forEachIndexed { i, anim ->
            launch {
                delay(550L + i * 90L)
                anim.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow))
            }
        }
    }

    LaunchedEffect(visible) {
        if (!visible) {
            idleActive.value = false
            exitAlpha.animateTo(0f, tween(450, easing = FastOutSlowInEasing))
            onHidden()
        }
    }

    val bob = if (idleActive.value) {
        val infinite = rememberInfiniteTransition(label = "splash_idle")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(1400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "mascot_bob"
        )
    } else {
        remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    }
    val drift = if (idleActive.value) {
        val infinite = rememberInfiniteTransition(label = "splash_drift")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(2200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "tile_drift"
        )
    } else {
        remember { androidx.compose.runtime.mutableFloatStateOf(0.5f) }
    }
    val heartPulse = if (idleActive.value) {
        val infinite = rememberInfiniteTransition(label = "splash_heart")
        infinite.animateFloat(
            initialValue = 1f,
            targetValue = 1.12f,
            animationSpec = infiniteRepeatable(
                animation = tween(700, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "heart_beat"
        )
    } else {
        remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
    }

    val bgBrush = remember(cs.background, cs.primaryContainer) {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to cs.background,
                0.28f to cs.background,
                1.0f to cs.primaryContainer
            )
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = exitAlpha.value }
            .background(bgBrush)
            .clickable(
                enabled = visible,
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = {}
            )
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center
    ) {
        val frameW = 390f
        val stageY = 200f
        val stageH = 348f
        val scale = (maxWidth.value / frameW).coerceAtMost(1f)
        val dpToPx = density.density

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(bottom = 24.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.graphicsLayer {
                    val v = brandIn.value
                    alpha = v
                    translationY = (1f - v) * -14f * dpToPx
                }
            ) {
                BrandHeart(
                    size = (44f * scale).dp,
                    modifier = Modifier.graphicsLayer {
                        val p = heartPulse.value
                        scaleX = p
                        scaleY = p
                    }
                )
                Text(
                    text = "Renoko",
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = (40f * scale).sp,
                        lineHeight = (48f * scale).sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = cs.onPrimaryContainer
                )
            }

            Spacer(Modifier.height(8.dp))

            Text(
                text = "Your daily partner for better health",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = cs.onPrimaryContainer,
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer {
                    val v = taglineIn.value
                    alpha = v
                    translationY = (1f - v) * 8f * dpToPx
                }
            )

            Spacer(Modifier.height((16f * scale).dp))

            // Hero stage (exact Figma coordinates x: 0..390, y: 200..548)
            Box(
                modifier = Modifier.size(
                    width = (frameW * scale).dp,
                    height = (stageH * scale).dp
                )
            ) {
                // Big soft white GlowHeart behind mascot (x=30, y=204, w=330, h=299)
                GlowHeart(
                    modifier = Modifier
                        .offset(x = (30f * scale).dp, y = ((204f - stageY) * scale).dp)
                        .size(width = (330f * scale).dp, height = (299.06f * scale).dp)
                        .graphicsLayer {
                            val v = glowIn.value
                            alpha = v
                            val s = 0.7f + 0.3f * v
                            scaleX = s
                            scaleY = s
                        }
                )

                // Soft ground shadow ellipse (x=90, y=518, w=210, h=30)
                val primaryColor = cs.primary
                Canvas(
                    modifier = Modifier
                        .offset(x = (90f * scale).dp, y = ((518f - stageY) * scale).dp)
                        .size(width = (210f * scale).dp, height = (30f * scale).dp)
                ) {
                    val b = bob.value
                    val shadowAlpha = (mascotIn.value * (1f - b * 0.25f)).coerceIn(0f, 1f)
                    val rx = size.width * (1f - b * 0.1f)
                    drawOval(
                        color = primaryColor.copy(alpha = 0.22f * shadowAlpha),
                        topLeft = androidx.compose.ui.geometry.Offset((size.width - rx) / 2f, 0f),
                        size = androidx.compose.ui.geometry.Size(rx, size.height)
                    )
                }

                // Bobbing mascot (x=61, y=200, w=268, h=314)
                Image(
                    painter = painterResource(R.drawable.mascot_ai),
                    contentDescription = "Renoko mascot",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .offset(
                            x = (61f * scale).dp,
                            y = ((200f - stageY) * scale).dp
                        )
                        .size(width = (268f * scale).dp, height = (314f * scale).dp)
                        .graphicsLayer {
                            val m = mascotIn.value
                            alpha = (m * 1.5f).coerceIn(0f, 1f)
                            translationY = ((1f - m) * 60f * scale - bob.value * 8f * scale) * dpToPx
                        }
                )

                // 5 floating bordered feature tiles
                SPLASH_TILES.forEachIndexed { idx, tile ->
                    val anim = tileIns[idx]
                    val dir = if (idx % 2 == 0) 1f else -1f
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cs.surface,
                        border = BorderStroke(1.dp, ext.divider),
                        modifier = Modifier
                            .offset(
                                x = (tile.x * scale).dp,
                                y = ((tile.y - stageY) * scale).dp
                            )
                            .size((52f * scale).dp)
                            .graphicsLayer {
                                val appear = anim.value
                                alpha = appear
                                val s = 0.5f + 0.5f * appear
                                scaleX = s
                                scaleY = s
                                translationY = ((drift.value - 0.5f) * 8f * dir) * dpToPx
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = tile.icon,
                                contentDescription = null,
                                tint = cs.primary,
                                modifier = Modifier.size((26f * scale).dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Exact Figma "glow" heart behind the splash mascot. */
@Composable
private fun GlowHeart(modifier: Modifier = Modifier) {
    val surfaceColor = MaterialTheme.colorScheme.surface
    val path = remember { Path() }
    Canvas(modifier = modifier) {
        val sx = size.width / 330f
        val sy = size.height / 299.062f
        path.reset()
        path.moveTo(165f * sx, 283.594f * sy)
        path.cubicTo(
            154.688f * sx, 275.859f * sy,
            30.9375f * sx, 195.938f * sy,
            30.9375f * sx, 105.703f * sy
        )
        path.cubicTo(
            30.9375f * sx, 59.8125f * sy,
            66f * sx, 25.7812f * sy,
            108.281f * sx, 25.7812f * sy
        )
        path.cubicTo(
            133.031f * sx, 25.7812f * sy,
            152.625f * sx, 37.6406f * sy,
            165f * sx, 56.7188f * sy
        )
        path.cubicTo(
            177.375f * sx, 37.6406f * sy,
            196.969f * sx, 25.7812f * sy,
            221.719f * sx, 25.7812f * sy
        )
        path.cubicTo(
            264f * sx, 25.7812f * sy,
            299.062f * sx, 59.8125f * sy,
            299.062f * sx, 105.703f * sy
        )
        path.cubicTo(
            299.062f * sx, 195.938f * sy,
            175.312f * sx, 275.859f * sy,
            165f * sx, 283.594f * sy
        )
        path.close()
        drawPath(path, color = surfaceColor)
    }
}
