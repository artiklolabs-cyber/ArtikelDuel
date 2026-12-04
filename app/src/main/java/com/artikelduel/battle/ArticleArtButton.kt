package com.artikelduel.battle

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.artikelduel.domain.Choice
import com.artikelduel.ui.DuelColors as C
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

private val DimFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.1f) })

/**
 * Animated der / die / das answer button (sprite sheet from tools/bake_article_buttons.py).
 * The art already carries the article, so there is no text layer: press = squash, true article = green glow + check,
 * wrong = red tint + shake + cross, the others dim and freeze. While the sheet decodes (off the main thread) the button
 * keeps its size and stays empty; if decoding fails [fallback] (the old pill button) is shown.
 */
@Composable
internal fun ArticleArtButton(
    choice: Choice, sheet: ArticleSheet, state: ArticleState, enabled: Boolean,
    onClick: () -> Unit, modifier: Modifier, fallback: @Composable () -> Unit,
) {
    val resources = LocalContext.current.resources
    val loaded by produceState<Result<ImageBitmap>?>(null, sheet.res) {
        value = withContext(Dispatchers.Default) { runCatching { ImageBitmap.imageResource(resources, sheet.res) } }
    }
    val result = loaded
    if (result != null && result.isFailure) { fallback(); return }
    val bitmap = result?.getOrNull()

    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val shake = remember { Animatable(0f) }
    val pulse by rememberInfiniteTransition(label = "artPulse").animateFloat(
        0.4f, 1f, infiniteRepeatable(tween(450), RepeatMode.Reverse), label = "artPulseA")
    LaunchedEffect(state) {
        if (state == ArticleState.Wrong) { shake.snapTo(18f); shake.animateTo(0f, spring(0.2f, Spring.StiffnessHigh)) }
    }
    val scale by animateFloatAsState(
        when { pressed -> 0.94f; state == ArticleState.Correct -> 1.05f; else -> 1f },
        spring(Spring.DampingRatioMediumBouncy), label = "artScale")

    // shimmer playhead: runs while the button is live, freezes when it is wrong / dimmed; each button starts at its own phase
    val clock = remember { mutableLongStateOf((abs(choice.id.hashCode()) % sheet.frames) * sheet.frameMs.toLong()) }
    val running = state == ArticleState.Idle || state == ArticleState.Correct
    LaunchedEffect(running) {
        if (running) {
            val t0 = withFrameMillis { it } - clock.longValue
            while (true) clock.longValue = withFrameMillis { it } - t0
        }
    }

    Box(
        modifier.aspectRatio(sheet.cellW.toFloat() / sheet.cellH)
            .offset { IntOffset(shake.value.roundToInt(), 0) }
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clickable(interactionSource = source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
    ) {
        if (bitmap != null) Canvas(Modifier.fillMaxSize()) {
            val frame = ((clock.longValue / sheet.frameMs) % sheet.frames).toInt()
            val filter = when (state) {
                ArticleState.Correct -> ColorFilter.tint(C.Heal.copy(alpha = 0.30f * pulse), BlendMode.SrcAtop)
                ArticleState.Wrong -> ColorFilter.tint(C.Danger.copy(alpha = 0.38f), BlendMode.SrcAtop)
                ArticleState.Dimmed -> DimFilter
                ArticleState.Idle -> null
            }
            drawImage(
                bitmap,
                srcOffset = IntOffset((frame % sheet.cols) * sheet.cellW, (frame / sheet.cols) * sheet.cellH),
                srcSize = IntSize(sheet.cellW, sheet.cellH),
                dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                alpha = if (state == ArticleState.Dimmed) 0.5f else 1f,
                colorFilter = filter,
                filterQuality = FilterQuality.Medium,
            )
        }
        if (state == ArticleState.Correct || state == ArticleState.Wrong) {
            val ok = state == ArticleState.Correct
            Box(Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 12.dp).size(24.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center) {
                Icon(if (ok) Icons.Filled.Check else Icons.Filled.Close, null, tint = if (ok) C.Heal else C.Danger, modifier = Modifier.size(18.dp))
            }
        }
    }
}
