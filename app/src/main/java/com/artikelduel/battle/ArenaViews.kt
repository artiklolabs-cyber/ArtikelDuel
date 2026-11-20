package com.artikelduel.battle

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.artikelduel.ui.DuelColors as C
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin

// ───────────────────────── Fighter sprite ─────────────────────────

/**
 * One fighter: pose sprite + ground shadow + idle breathing + lunge + recoil + hit flash.
 * The box is the shared sprite canvas ([SpriteMetrics]); the caller positions it so the feet land
 * on the arena's ground line. Lunge/recoil are pure Animatables, so any state sequence is safe.
 */
@Composable
fun FighterSprite(
    side: Side,
    sprites: CharacterSpriteSet,
    pose: SpritePose,
    lunging: Boolean,
    down: Boolean,
    hit: HitFx?,
    accent: Color,
    canvasWidth: Dp,
    canvasHeight: Dp,
    lungeDistance: Dp,
    modifier: Modifier = Modifier,
) {
    val dir = if (side == Side.Player) 1f else -1f                 // +x = toward the opponent for the player
    val density = LocalDensity.current
    val lungePx = with(density) { lungeDistance.toPx() }
    val recoilPx = with(density) { 16.dp.toPx() }

    // forward lunge (fast out, eased return)
    val lunge by animateFloatAsState(
        targetValue = if (lunging) 1f else 0f,
        animationSpec = if (lunging) tween(BattleTiming.LUNGE_MS.toInt(), easing = FastOutSlowInEasing)
        else tween(BattleTiming.RETURN_MS.toInt(), easing = LinearOutSlowInEasing),
        label = "lunge",
    )

    // hit reaction, keyed on the hit id so a repeat hit always replays it
    val myHitId = hit?.takeIf { it.target == side }?.id
    val recoil = remember { Animatable(0f) }
    val flash = remember { Animatable(0f) }
    LaunchedEffect(myHitId) {
        if (myHitId == null) return@LaunchedEffect
        launch { flash.snapTo(1f); flash.animateTo(0f, tween(280)) }
        recoil.snapTo(1f)
        recoil.animateTo(0f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium))
    }

    val fade by animateFloatAsState(if (down) 0.4f else 1f, tween(450), label = "down")
    val breathe by rememberInfiniteTransition(label = "breathe").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breatheT")

    val footFrac = if (side == Side.Player) SpriteMetrics.FOOT_FRAC else 1f - SpriteMetrics.FOOT_FRAC
    val flashColor = if (side == Side.Player) C.Danger else Color.White

    Box(
        modifier
            .size(canvasWidth, canvasHeight)
            .graphicsLayer {
                translationX = dir * lunge * lungePx - dir * recoil.value * recoilPx
                alpha = fade
            },
    ) {
        GroundShadow(footFrac, if (pose == SpritePose.Attack) 1.15f else 1f)

        Box(
            Modifier.fillMaxSize().graphicsLayer {
                // breathe from the feet, only while standing idle
                if (pose == SpritePose.Idle && !down) scaleY = 1f + 0.014f * breathe
                transformOrigin = TransformOrigin(footFrac, SpriteMetrics.GROUND_FRAC)
            },
        ) {
            Crossfade(targetState = pose, animationSpec = tween(70), label = "pose") { p ->
                val res = sprites.resFor(p)
                if (res != 0) {
                    Image(
                        painter = painterResource(res), contentDescription = null,
                        modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit,
                        colorFilter = if (flash.value > 0.01f)
                            ColorFilter.tint(flashColor.copy(alpha = 0.75f * flash.value), BlendMode.SrcAtop) else null,
                    )
                } else {
                    PlaceholderFighter(p, accent, footFrac)
                }
            }
        }
    }
}

/** Soft elliptical shadow under the feet. */
@Composable
private fun GroundShadow(footFrac: Float, scale: Float) {
    Canvas(Modifier.fillMaxSize()) {
        val cx = size.width * footFrac
        val cy = size.height * SpriteMetrics.GROUND_FRAC
        val w = size.height * 0.62f * scale
        val h = size.height * 0.075f
        drawOval(
            brush = Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent),
                center = Offset(cx, cy), radius = w / 2f),
            topLeft = Offset(cx - w / 2f, cy - h / 2f), size = Size(w, h),
        )
    }
}

/** Shown when a drawable isn't linked yet, so the arena still works end-to-end. */
@Composable
private fun PlaceholderFighter(pose: SpritePose, accent: Color, footFrac: Float) {
    Canvas(Modifier.fillMaxSize()) {
        val bodyH = size.height * SpriteMetrics.CHAR_FRAC
        val ground = size.height * SpriteMetrics.GROUND_FRAC
        val cx = size.width * footFrac
        val tint = when (pose) { SpritePose.Hurt -> C.Danger; SpritePose.Attack -> C.Das; else -> accent }
        val bodyW = bodyH * 0.34f
        drawRoundRect(tint.copy(alpha = 0.85f), Offset(cx - bodyW / 2, ground - bodyH * 0.72f),
            Size(bodyW, bodyH * 0.72f), androidx.compose.ui.geometry.CornerRadius(bodyW / 3))
        drawCircle(tint, bodyH * 0.12f, Offset(cx, ground - bodyH * 0.84f))
    }
}

// ───────────────────────── Effects ─────────────────────────

/** Energy slash/orb flying attacker -> defender. [from]/[to] are arena pixel positions. */
@Composable
fun ProjectileLayer(projectile: Projectile?, from: Offset, to: Offset, accent: Color, modifier: Modifier = Modifier) {
    val p = remember { Animatable(1f) }
    LaunchedEffect(projectile?.id) {
        if (projectile == null) return@LaunchedEffect
        p.snapTo(0f)
        p.animateTo(1f, tween(BattleTiming.LUNGE_MS.toInt(), easing = FastOutLinearInEasing))
    }
    Canvas(modifier.fillMaxSize()) {
        val pr = projectile ?: return@Canvas
        val t = p.value
        if (t >= 1f) return@Canvas
        val base = size.height * if (pr.crit) 0.075f else 0.052f
        val arc = size.height * 0.07f
        val core = if (pr.crit) Color.White else accent
        for (i in 0..9) {                                           // glowing trail
            val ti = t - i * 0.035f
            if (ti < 0f) break
            val pos = Offset(from.x + (to.x - from.x) * ti, from.y + (to.y - from.y) * ti - sin(PI.toFloat() * ti) * arc)
            val r = base * (1f - i * 0.07f)
            drawCircle(
                brush = Brush.radialGradient(listOf(core.copy(alpha = (1f - i / 10f) * 0.9f), accent.copy(alpha = 0.35f * (1f - i / 10f)), Color.Transparent),
                    center = pos, radius = r * 1.8f),
                radius = r * 1.8f, center = pos)
        }
    }
}

/** Ring + rays at the point of impact. */
@Composable
fun ImpactBurst(hit: HitFx?, at: Offset, tint: Color, modifier: Modifier = Modifier) {
    val p = remember { Animatable(1f) }
    LaunchedEffect(hit?.id) {
        if (hit == null) return@LaunchedEffect
        p.snapTo(0f); p.animateTo(1f, tween(380, easing = LinearOutSlowInEasing))
    }
    Canvas(modifier.fillMaxSize()) {
        val h = hit ?: return@Canvas
        val t = p.value
        if (t >= 1f) return@Canvas
        val maxR = size.height * if (h.crit) 0.20f else 0.13f
        val a = 1f - t
        drawCircle(tint.copy(alpha = 0.8f * a), radius = maxR * (0.25f + 0.75f * t), center = at,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = (7f * a + 1f)))
        for (i in 0 until 8) {
            val ang = (i / 8f) * 2f * PI.toFloat() + 0.3f
            val r0 = maxR * 0.35f * (0.5f + t); val r1 = maxR * (0.6f + 0.7f * t)
            drawLine(Color.White.copy(alpha = a), Offset(at.x + r0 * kotlin.math.cos(ang), at.y + r0 * sin(ang)),
                Offset(at.x + r1 * kotlin.math.cos(ang), at.y + r1 * sin(ang)), strokeWidth = 4f * a + 1f)
        }
    }
}

/** Red edge flash when the player is hit; brief white flash on a crit. */
@Composable
fun DamageVignette(hit: HitFx?, modifier: Modifier = Modifier) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(hit?.id) {
        if (hit == null) return@LaunchedEffect
        a.snapTo(if (hit.target == Side.Player) 0.65f else if (hit.crit) 0.18f else 0f)
        a.animateTo(0f, tween(520))
    }
    val playerHit = hit?.target == Side.Player
    Canvas(modifier.fillMaxSize()) {
        if (a.value <= 0.01f) return@Canvas
        if (playerHit) {
            drawRect(Brush.radialGradient(
                listOf(Color.Transparent, C.Danger.copy(alpha = a.value)),
                center = center, radius = max(size.width, size.height) * 0.75f))
        } else {
            drawRect(Color.White.copy(alpha = a.value))
        }
    }
}

/** Decaying arena shake offset (px). Read inside graphicsLayer so it never recomposes. */
class ArenaShake internal constructor(private val t: Animatable<Float, AnimationVector1D>, private val ampPx: Float) {
    val x: Float get() = sin(t.value * 38f) * ampPx * (1f - t.value)
    val y: Float get() = sin(t.value * 31f + 1.3f) * ampPx * 0.6f * (1f - t.value)
}

@Composable
fun rememberArenaShake(hit: HitFx?): ArenaShake {
    val t = remember { Animatable(1f) }
    val density = LocalDensity.current
    LaunchedEffect(hit?.id) {
        if (hit == null) return@LaunchedEffect
        t.snapTo(0f); t.animateTo(1f, tween(340, easing = LinearEasing))
    }
    val amp = with(density) { (if (hit?.crit == true) 9.dp else 5.dp).toPx() }
    return remember(t, amp) { ArenaShake(t, amp) }
}

// ───────────────────────── Floating numbers ─────────────────────────

/** Rises and fades, then reports back so the ViewModel drops it. [center] is the spawn point. */
@Composable
fun FloatingNumber(f: FloatingText, center: Offset, onExpired: (Long) -> Unit) {
    val p = remember { Animatable(0f) }
    val density = LocalDensity.current
    LaunchedEffect(f.id) {
        p.animateTo(1f, tween(BattleTiming.FLOAT_MS.toInt(), easing = FastOutSlowInEasing))
        onExpired(f.id)
    }
    val (color, size) = when (f.kind) {
        FloatKind.Crit -> C.Das to 30.sp
        FloatKind.Damage -> C.Amber to 24.sp
        FloatKind.Shield -> C.Der to 20.sp
        FloatKind.Heal -> C.Heal to 22.sp
        FloatKind.Hurt -> C.Danger to 28.sp
        FloatKind.Info -> C.Text to 18.sp
    }
    val w = 170.dp
    val rise = with(density) { 72.dp.toPx() }
    val slotPx = with(density) { 24.dp.toPx() }
    Box(
        Modifier
            .size(w, 40.dp)
            .graphicsLayer {
                translationX = center.x - w.toPx() / 2f
                translationY = center.y - 20.dp.toPx() - f.slot * slotPx - rise * p.value
                alpha = (1f - p.value * p.value).coerceIn(0f, 1f)
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(f.text, color = color, fontSize = size, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
            style = androidx.compose.ui.text.TextStyle(shadow = Shadow(Color.Black, Offset(0f, 2f), 6f)))
    }
}

// ───────────────────────── Background ─────────────────────────

/** Warm-obsidian arena: dusk gradient, amber glow behind the card, glowing floor line. */
@Composable
fun ArenaBackground(groundFrac: Float, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        val gy = size.height * groundFrac
        drawRect(Brush.verticalGradient(listOf(Color(0xFF120E0C), Color(0xFF211712), Color(0xFF2A1B12)), 0f, gy))
        drawRect(
            Brush.radialGradient(listOf(C.Amber.copy(alpha = 0.16f), Color.Transparent),
                center = Offset(size.width / 2f, gy * 0.55f), radius = size.width * 0.38f))
        // floor
        drawRect(Brush.verticalGradient(listOf(Color(0xFF1B130F), Color(0xFF0E0A08)), gy, size.height),
            topLeft = Offset(0f, gy), size = Size(size.width, size.height - gy))
        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, C.Amber.copy(alpha = 0.55f), Color.Transparent)),
            topLeft = Offset(0f, gy - 1.5f), size = Size(size.width, 3f))
        drawRect(Brush.verticalGradient(listOf(C.Amber.copy(alpha = 0.10f), Color.Transparent), gy, gy + size.height * 0.08f),
            topLeft = Offset(0f, gy), size = Size(size.width, size.height * 0.08f))
    }
}
