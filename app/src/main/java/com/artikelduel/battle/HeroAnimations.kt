package com.artikelduel.battle

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Frame-by-frame hero animation from sprite sheets (see tools/bake_solblade.py).
 * A hero with a [HeroAnimSet] is drawn from its sheets in the arena; every other fighter keeps the static poses.
 */

/** One baked sheet: [frames] cells of [cellW] x [cellH] in a [cols]-wide grid; the feet sit at ([anchorX], [anchorY]) inside a cell. */
data class SheetSpec(
    val resName: String, val cols: Int, val frames: Int, val cellW: Int, val cellH: Int,
    val anchorX: Float, val anchorY: Float, val frameMs: Int, val loop: Boolean,
) {
    val durationMs: Long get() = frames.toLong() * frameMs
    fun frameAt(elapsedMs: Long): Int {
        val i = (elapsedMs / frameMs).toInt()
        return if (loop) i % frames else i.coerceAtMost(frames - 1)
    }
}

data class SheetRef(val spec: SheetSpec, @DrawableRes val res: Int)

/** idle loop, slash (attack), hit (hurt), shield intro (plays once on "No Damage") and shield hold (loops until the hit is blocked). */
data class HeroAnimSet(
    val bodyPx: Float,
    val idle: SheetRef, val slash: SheetRef, val hit: SheetRef, val shieldIntro: SheetRef, val shieldHold: SheetRef,
) {
    val sheets: List<SheetRef> get() = listOf(idle, slash, hit, shieldIntro, shieldHold)
}

object HeroAnimCatalog {
    /** Animated heroes by id. Returns null (-> static sprites) when a sheet is missing from res/. */
    fun forHero(id: String, resolver: SpriteResolver): HeroAnimSet? = when (id) {
        "sovereign_solblade" -> solblade(resolver)
        else -> null
    }

    private fun solblade(r: SpriteResolver): HeroAnimSet? {
        fun ref(s: SheetSpec): SheetRef? = r.id(s.resName).takeIf { it != 0 }?.let { SheetRef(s, it) }
        return HeroAnimSet(
            SolbladeAnimData.BODY_PX,
            ref(SolbladeAnimData.idle) ?: return null,
            ref(SolbladeAnimData.slash) ?: return null,
            ref(SolbladeAnimData.hit) ?: return null,
            ref(SolbladeAnimData.shieldIntro) ?: return null,
            ref(SolbladeAnimData.shieldHold) ?: return null,
        )
    }
}

private enum class HeroMode { Idle, Slash, Hit, ShieldIntro, ShieldHold }

private fun HeroAnimSet.sheetOf(m: HeroMode): Int = when (m) {
    HeroMode.Idle -> 0; HeroMode.Slash -> 1; HeroMode.Hit -> 2; HeroMode.ShieldIntro -> 3; HeroMode.ShieldHold -> 4
}

/**
 * The animated player. Pose -> clip:
 *  Attack -> slash, Hurt -> hit, otherwise shield (intro once, then hold) while [shieldUp], otherwise idle.
 * Clip changes cross-fade for ~110 ms. The playhead is a state read only while drawing, so it never recomposes.
 * Until the sheets are decoded (off the main thread) the static pose is shown.
 */
@Composable
fun AnimatedHeroSprite(
    sprites: CharacterSpriteSet,
    pose: SpritePose,
    shieldUp: Boolean,
    footFrac: Float,
    flashAlpha: () -> Float,
    flashColor: Color,
    modifier: Modifier = Modifier,
) {
    val anim = sprites.anim ?: return
    val resources = LocalContext.current.resources
    val loaded by produceState<List<ImageBitmap>?>(null, anim) {
        value = withContext(Dispatchers.Default) {
            runCatching { anim.sheets.map { ImageBitmap.imageResource(resources, it.res) } }.getOrNull()
        }
    }
    val bitmaps = loaded
    if (bitmaps == null) {
        val res = sprites.resFor(pose)
        if (res != 0) Image(painterResource(res), null, modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        return
    }

    var introDone by remember { mutableStateOf(false) }
    LaunchedEffect(shieldUp) { if (!shieldUp) introDone = false }

    val mode = when {
        pose == SpritePose.Attack -> HeroMode.Slash
        pose == SpritePose.Hurt -> HeroMode.Hit
        shieldUp -> if (introDone) HeroMode.ShieldHold else HeroMode.ShieldIntro
        else -> HeroMode.Idle
    }

    var current by remember { mutableStateOf(mode) }
    val clock = remember { mutableLongStateOf(0L) }                       // ms since the current clip started
    val outgoing = remember { mutableStateOf<Pair<HeroMode, Long>?>(null) } // clip being faded out + its frozen playhead
    val fade = remember { Animatable(1f) }

    LaunchedEffect(mode) {
        if (mode != current) {
            outgoing.value = current to clock.longValue
            current = mode
            clock.longValue = 0L
            launch { fade.snapTo(0f); fade.animateTo(1f, tween(110)); outgoing.value = null }
        }
        // an attack / hit that interrupts the shield intro must not replay it afterwards
        if (shieldUp && (mode == HeroMode.Slash || mode == HeroMode.Hit)) introDone = true
        val spec = anim.sheets[anim.sheetOf(mode)].spec
        val t0 = withFrameMillis { it }
        while (true) {
            val el = withFrameMillis { it } - t0
            clock.longValue = el
            if (!spec.loop && el >= spec.durationMs) {
                if (mode == HeroMode.ShieldIntro) introDone = true
                break
            }
        }
    }

    Canvas(modifier.fillMaxSize()) {
        val scale = size.height * SpriteMetrics.CHAR_FRAC / anim.bodyPx
        val footX = size.width * footFrac
        val groundY = size.height * SpriteMetrics.GROUND_FRAC
        val f = flashAlpha()
        val tint = if (f > 0.01f) ColorFilter.tint(flashColor.copy(alpha = 0.75f * f), BlendMode.SrcAtop) else null

        fun drawClip(m: HeroMode, elapsed: Long, alpha: Float) {
            val i = anim.sheetOf(m)
            val s = anim.sheets[i].spec
            val frame = s.frameAt(elapsed)
            drawSheetFrame(bitmaps[i], s, frame, footX, groundY, scale, alpha, tint)
        }
        outgoing.value?.let { (m, el) -> drawClip(m, el, 1f - fade.value) }
        drawClip(current, clock.longValue, if (outgoing.value != null) fade.value else 1f)
    }
}

private fun DrawScope.drawSheetFrame(
    sheet: ImageBitmap, s: SheetSpec, frame: Int, footX: Float, groundY: Float, scale: Float, alpha: Float, tint: ColorFilter?,
) {
    drawImage(
        image = sheet,
        srcOffset = IntOffset((frame % s.cols) * s.cellW, (frame / s.cols) * s.cellH),
        srcSize = IntSize(s.cellW, s.cellH),
        dstOffset = IntOffset((footX - s.anchorX * scale).roundToInt(), (groundY - s.anchorY * scale).roundToInt()),
        dstSize = IntSize(ceil(s.cellW * scale).toInt(), ceil(s.cellH * scale).toInt()),
        alpha = alpha.coerceIn(0f, 1f),
        colorFilter = tint,
        filterQuality = FilterQuality.Medium,
    )
}
