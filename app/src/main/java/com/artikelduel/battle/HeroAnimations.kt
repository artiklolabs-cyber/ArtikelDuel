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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Frame-by-frame hero animation from sprite sheets (tools/bake_solblade.py, tools/bake_hero_packs.py).
 * A hero with a [HeroAnimSet] is drawn from its sheets in the arena; every other fighter keeps the static poses.
 * Sheets come either from res/ (bundled, Sovereign Solblade) or from files the player downloaded ([HeroPackStore]).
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

/** The clips of a hero. AttackHold (optional) loops after Attack ends; AbilityIntro plays once, then AbilityHold loops while the ability is active. */
enum class HeroClip { Idle, Attack, AttackHold, Hit, AbilityIntro, AbilityHold }

/** A sheet on disk: [res] (bundled drawable) or [file] (downloaded). */
data class SheetRef(val spec: SheetSpec, @DrawableRes val res: Int = 0, val file: File? = null)

data class HeroAnimSet(val bodyPx: Float, val clips: Map<HeroClip, SheetRef>)

object HeroAnimCatalog {
    /** Animated heroes by id. Returns null (-> the static sprites) when the sheets are missing / not downloaded. */
    fun forHero(id: String, resolver: SpriteResolver, packs: HeroPackStore?): HeroAnimSet? = when (id) {
        "sovereign_solblade" -> solblade(resolver)
        else -> packs?.animFor(id)
    }

    /** Bundled in res/ (small enough for the APK). */
    private fun solblade(r: SpriteResolver): HeroAnimSet? {
        fun ref(s: SheetSpec): SheetRef? = r.id(s.resName).takeIf { it != 0 }?.let { SheetRef(s, res = it) }
        return HeroAnimSet(
            SolbladeAnimData.BODY_PX,
            mapOf(
                HeroClip.Idle to (ref(SolbladeAnimData.idle) ?: return null),
                HeroClip.Attack to (ref(SolbladeAnimData.slash) ?: return null),
                HeroClip.Hit to (ref(SolbladeAnimData.hit) ?: return null),
                HeroClip.AbilityIntro to (ref(SolbladeAnimData.shieldIntro) ?: return null),
                HeroClip.AbilityHold to (ref(SolbladeAnimData.shieldHold) ?: return null),
            ),
        )
    }
}

private suspend fun HeroAnimSet.loadBitmaps(resources: android.content.res.Resources): Map<HeroClip, ImageBitmap>? =
    withContext(Dispatchers.Default) {
        runCatching {
            clips.mapValues { (_, r) ->
                if (r.file != null) BitmapFactory.decodeFile(r.file.path)!!.asImageBitmap()
                else ImageBitmap.imageResource(resources, r.res)
            }
        }.getOrNull()
    }

/**
 * The animated player. Pose -> clip:
 *  Attack -> attack (then attackHold, if the hero has one), Hurt -> hit,
 *  otherwise the ability aura (intro once, then hold) while [abilityOn], otherwise idle.
 * Clip changes cross-fade for ~110 ms. The playhead is a state read only while drawing, so it never recomposes.
 * Until the sheets are decoded (off the main thread) the static pose is shown.
 */
@Composable
fun AnimatedHeroSprite(
    sprites: CharacterSpriteSet,
    pose: SpritePose,
    abilityOn: Boolean,
    footFrac: Float,
    flashAlpha: () -> Float,
    flashColor: Color,
    modifier: Modifier = Modifier,
) {
    val anim = sprites.anim ?: return
    val resources = LocalContext.current.resources
    val loaded by produceState<Map<HeroClip, ImageBitmap>?>(null, anim) { value = anim.loadBitmaps(resources) }
    val bitmaps = loaded
    if (bitmaps == null) {
        val res = sprites.resFor(pose)
        if (res != 0) Image(painterResource(res), null, modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        return
    }

    var introDone by remember { mutableStateOf(false) }
    var attackHeld by remember { mutableStateOf(false) }
    LaunchedEffect(abilityOn) { if (!abilityOn) introDone = false }
    LaunchedEffect(pose) { if (pose != SpritePose.Attack) attackHeld = false }

    val hasHold = anim.clips.containsKey(HeroClip.AttackHold)
    val mode = when {
        pose == SpritePose.Attack -> if (attackHeld && hasHold) HeroClip.AttackHold else HeroClip.Attack
        pose == SpritePose.Hurt -> HeroClip.Hit
        abilityOn -> if (introDone) HeroClip.AbilityHold else HeroClip.AbilityIntro
        else -> HeroClip.Idle
    }

    var current by remember { mutableStateOf(mode) }
    val clock = remember { mutableLongStateOf(0L) }                           // ms since the current clip started
    val outgoing = remember { mutableStateOf<Pair<HeroClip, Long>?>(null) }  // clip being faded out + its frozen playhead
    val fade = remember { Animatable(1f) }

    LaunchedEffect(mode) {
        if (mode != current) {
            outgoing.value = current to clock.longValue
            current = mode
            clock.longValue = 0L
            launch { fade.snapTo(0f); fade.animateTo(1f, tween(110)); outgoing.value = null }
        }
        // an attack / hit that interrupts the aura intro must not replay it afterwards
        if (abilityOn && (mode == HeroClip.Attack || mode == HeroClip.AttackHold || mode == HeroClip.Hit)) introDone = true
        val spec = anim.clips.getValue(mode).spec
        val t0 = withFrameMillis { it }
        while (true) {
            val el = withFrameMillis { it } - t0
            clock.longValue = el
            if (!spec.loop && el >= spec.durationMs) {
                if (mode == HeroClip.AbilityIntro) introDone = true
                if (mode == HeroClip.Attack && hasHold) attackHeld = true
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

        fun drawClip(m: HeroClip, elapsed: Long, alpha: Float) {
            val s = anim.clips.getValue(m).spec
            val sheet = bitmaps[m] ?: return
            drawSheetFrame(sheet, s, s.frameAt(elapsed), footX, groundY, scale, alpha, tint)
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
