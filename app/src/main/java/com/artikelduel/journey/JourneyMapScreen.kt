package com.artikelduel.journey

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.animation.core.LinearEasing
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.artikelduel.R
import com.artikelduel.data.JourneyNodeState
import com.artikelduel.data.SyncState
import com.artikelduel.data.SyncStatus
import com.artikelduel.domain.DuelConfig
import com.artikelduel.domain.JourneyRewards
import com.artikelduel.ui.CategoryBadge
import com.artikelduel.ui.CategoryStyle
import com.artikelduel.ui.DuelColors as C
import kotlin.math.sin

// compact rows so ~6 stages fit on a landscape screen (was 100dp rows -> only 3)
private val ITEM_H = 60.dp
private val BOSS_H = 84.dp
private val ZONE_H = 92.dp
private val NODE = 42.dp
private val NODE_CURRENT = 50.dp
private val NODE_BOSS = 58.dp
private val HEADER_PAD = 58.dp
private val Cream = Color(0xFFF3E4CC)
private val Gold = Color(0xFFF2B35E)
private val NodeInk = Color(0xFF2A1405)
private val BossRed = Color(0xFFD64550)
private val DarkText = Color(0xFF1A0F00)
private val TrackColor = Color(0xFF2B221C)
private val ZoneColors = listOf(Color(0xFF5BD6A0), Color(0xFF6EA8FE), Color(0xFFC792EA), Color(0xFFFF7A8A))

/** Horizontal position (0..1 of the width) of the path point at list index [k]: a gentle S-curve; banners sit centred. */
private fun pathX(items: List<MapItem>, k: Int): Float =
    if (items[k] is MapItem.ZoneHeader) 0.5f else 0.5f + 0.25f * sin(k * 0.95f)

private fun cleared(items: List<MapItem>, k: Int): Boolean = when (val entry = items[k]) {
    is MapItem.Stage -> entry.state.stars >= 1
    is MapItem.ZoneHeader -> k == 0 || cleared(items, k - 1)       // a zone banner opens once the previous boss fell
}

/**
 * Candy-Crush style vertical journey: A1 at the bottom, B2 at the top, winding path, 0-3 star nodes,
 * auto-scrolls to the active node, preview sheet on tap, sync pill + refresh / import in the header.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JourneyMapScreen(ui: JourneyUiState, vm: JourneyMapViewModel, onStart: (DuelConfig) -> Unit, onBack: () -> Unit) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) vm.import(uri) }

    Box(Modifier.fillMaxSize()) {
        JourneyBackground()
        Box(Modifier.fillMaxSize()) {
            // ── header (drawn over the top of the map) ──
            Row(Modifier.fillMaxWidth().zIndex(1f).displayCutoutPadding().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent)))
                .padding(start = 4.dp, end = 8.dp, top = 2.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = C.Text) }
                Column(Modifier.weight(1f)) {
                    Text("Journey", fontSize = 26.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, color = Gold, lineHeight = 28.sp)
                    Text("A1 · A2 · B1 · B2", fontSize = 12.sp, fontFamily = FontFamily.Serif, color = Gold.copy(alpha = 0.85f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    ImagePill(R.drawable.jm_star_on, "${ui.totalStars}/${ui.maxStars}")
                    ImagePill(R.drawable.jm_coin, "${ui.coins}")
                    DiamondPill(ui.diamonds)
                }
                Spacer(Modifier.width(12.dp))
            }

            // ── map ──
            if (!ui.loaded) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(color = C.Amber)
                        Text("Preparing your words…", color = C.Muted)
                    }
                }
            } else {
                JourneyList(ui, vm, Modifier.fillMaxSize().displayCutoutPadding())
            }
        }

        AnimatedVisibility(
            visible = ui.message != null,
            modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
            enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically(),
        ) {
            Text(ui.message.orEmpty(), color = C.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(C.Surface)
                    .border(1.dp, C.Amber, RoundedCornerShape(14.dp)).clickable { vm.dismissMessage() }
                    .padding(horizontal = 16.dp, vertical = 12.dp))
        }
    }

    // auto-dismiss the banner
    LaunchedEffect(ui.message) { if (ui.message != null) { kotlinx.coroutines.delay(2_800); vm.dismissMessage() } }

    ui.selected?.let { st ->
        ModalBottomSheet(
            onDismissRequest = vm::dismissSheet, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = C.Card, contentColor = C.Text,
        ) {
            LevelPreview(st) { vm.dismissSheet(); onStart(vm.configFor(st)) }
        }
    }
}

// ───────────────────────────── map list ─────────────────────────────

@Composable
private fun JourneyList(ui: JourneyUiState, vm: JourneyMapViewModel, modifier: Modifier) {
    val items = ui.items
    val shown = remember(items) { items.asReversed() }                  // top of the screen = last stage
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    var firstScroll by remember { mutableStateOf(true) }

    BoxWithConstraints(modifier) {
        val viewportPx = with(density) { maxHeight.toPx() }
        val itemPx = with(density) { ITEM_H.toPx() }
        val topPadPx = with(density) { HEADER_PAD.toPx() }

        // Centre the active node: instantly the first time, animated when a new node opens.
        LaunchedEffect(ui.currentItemIndex, items.size) {
            val target = (items.lastIndex - ui.currentItemIndex).coerceAtLeast(0)
            val offset = -(((viewportPx - itemPx) / 2f) - topPadPx).toInt()
            if (firstScroll) { listState.scrollToItem(target, offset); firstScroll = false }
            else listState.animateScrollToItem(target, offset)
        }

        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(top = HEADER_PAD, bottom = 24.dp)) {
            itemsIndexed(shown, key = { _, entry -> entry.key }) { d, _ ->
                MapRow(items, items.lastIndex - d, vm)
            }
        }
    }
}

@Composable
private fun MapRow(items: List<MapItem>, k: Int, vm: JourneyMapViewModel) {
    val item = items[k]
    val x = pathX(items, k)
    val belowMid = if (k > 0) (pathX(items, k - 1) + x) / 2f else null
    val aboveMid = if (k < items.lastIndex) (x + pathX(items, k + 1)) / 2f else null
    val litBelow = k > 0 && cleared(items, k - 1)
    val litAbove = cleared(items, k)

    val rowH = when {
        item is MapItem.ZoneHeader -> ZONE_H
        item is MapItem.Stage && item.state.node.isBoss -> BOSS_H
        else -> ITEM_H
    }
    BoxWithConstraints(Modifier.fillMaxWidth().height(rowH)) {
        val w = maxWidth
        PathSegments(x, belowMid, aboveMid, litBelow, litAbove)

        when (item) {
            is MapItem.ZoneHeader -> ZoneBanner(item, Modifier.align(Alignment.Center))
            is MapItem.Stage -> {
                val st = item.state
                val size = when { st.node.isBoss -> NODE_BOSS; st.isCurrent && st.unlocked -> NODE_CURRENT; else -> NODE }
                val onRight = x >= 0.5f                              // node right of centre => name on the left (and vice versa)
                val free = (if (onRight) w * x else w * (1f - x)) - size / 2 - 32.dp
                StageLabel(st, Modifier.align(if (onRight) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(horizontal = 12.dp).width(free.coerceIn(64.dp, w * 0.42f)))
                Column(
                    Modifier.width(size + 24.dp).offset(x = w * x - (size + 24.dp) / 2, y = rowH / 2 - size / 2),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    StageNode(st, size) { vm.select(st) }
                    StarRow(st.stars, 13.dp)
                }
            }
        }
    }
}

/** The two half-segments of the winding path that belong to this row; neighbours meet at the shared midpoint. */
@Composable
private fun PathSegments(x: Float, belowMid: Float?, aboveMid: Float?, litBelow: Boolean, litAbove: Boolean) {
    Canvas(Modifier.fillMaxSize().clipToBounds()) {       // clipped to the row: the wide glow never tints neighbouring nodes
        val w = size.width
        val h = size.height
        val cy = h / 2f
        // Glowing amber road, built from stacked strokes (wide + faint -> thin + hot). Every road glows;
        // a CLEARED road ([lit]) is wider and hotter than one still ahead of the player.
        fun seg(path: Path, lit: Boolean) {
            fun layer(color: Color, widthDp: Float) =
                drawPath(path, color, style = Stroke(width = widthDp.dp.toPx(), cap = StrokeCap.Round))
            // Soft halo: many thin, faint strokes of shrinking width pile up into a smooth round falloff
            // (few wide strokes looked like flat bands). A cleared road is hotter and a little wider.
            val steps = 9
            val outer = if (lit) 30f else 23f
            val inner = if (lit) 12f else 8f
            val haloAlpha = if (lit) 0.10f else 0.075f
            for (k in 0 until steps) {
                val t = k / (steps - 1f)
                layer(Color(0xFFFF9A2E).copy(alpha = haloAlpha), outer + (inner - outer) * t)
            }
            if (lit) {
                layer(Color(0xFFFFB84A), 8f)
                layer(Color(0xFFFFE2A8), 4.5f)
                layer(Color.White.copy(alpha = 0.95f), 2f)
            } else {
                layer(Color(0xFFF59E3D), 6f)
                layer(Color(0xFFFFCB78), 2.5f)
            }
        }
        if (belowMid != null) {
            val p = Path().apply {
                moveTo(belowMid * w, h)
                cubicTo(belowMid * w, h * 0.78f, x * w, h * 0.72f, x * w, cy)
            }
            seg(p, litBelow)
        }
        if (aboveMid != null) {
            val p = Path().apply {
                moveTo(x * w, cy)
                cubicTo(x * w, h * 0.28f, aboveMid * w, h * 0.22f, aboveMid * w, 0f)
            }
            seg(p, litAbove)
        }
    }
}

@Composable
private fun ZoneBanner(h: MapItem.ZoneHeader, modifier: Modifier) {
    val tint = ZoneColors[(listOf("A1", "A2", "B1", "B2").indexOf(h.level)).coerceAtLeast(0)]
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier.clip(shape).background(Color.Black.copy(alpha = 0.62f)).border(1.5.dp, tint.copy(alpha = 0.9f), shape)
            .padding(horizontal = 20.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("ZONE ${zoneNumber(h.level)} · ${h.level}", color = tint, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold,
            fontFamily = FontFamily.Serif, letterSpacing = 1.sp)
        Image(painterResource(R.drawable.jm_divider), null, Modifier.width(120.dp), contentScale = ContentScale.FillWidth)
        Text("${h.stages} stages + boss · ★ ${h.stars}/${h.maxStars}" + if (h.multiplier > 1) " · ${h.multiplier}x rewards" else "",
            color = Cream.copy(alpha = 0.8f), fontSize = 11.sp)
        h.gate?.takeIf { it.totalFreeMaxStars > 0 }?.let { g ->
            // 80% free-category star gate: progress toward the requirement that opens the boss gate / next level
            Text(if (g.isNextLevelUnlocked) "Free ★ ${g.earnedFreeStars}/${g.required80PercentStars} (80%) · gate open"
                 else "Free ★ ${g.earnedFreeStars}/${g.required80PercentStars} (80%) · need ${g.starsRemaining} more",
                color = if (g.isNextLevelUnlocked) Color(0xFF6BE36F) else Color(0xFFF59E3D), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

private fun zoneNumber(level: String) = listOf("A1", "A2", "B1", "B2").indexOf(level) + 1

// ───────────────────────────── node ─────────────────────────────

@Composable
private fun StageNode(st: JourneyNodeState, size: Dp, onClick: () -> Unit) {
    val n = st.node
    val done = st.stars > 0
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 1f, targetValue = 1.16f,
        animationSpec = infiniteRepeatable(tween(1000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulseScale",
    )
    val frame = when {
        n.isBoss -> R.drawable.jm_boss_frame
        !st.unlocked -> R.drawable.jm_node_bronze
        else -> R.drawable.jm_node_gold
    }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        val current = st.isCurrent && st.unlocked && !done
        NodeShadow(size, if (st.isCurrent && st.unlocked) ShadowKind.Current else if (done) ShadowKind.Done else ShadowKind.Locked)
        if (current) {
            // active stage: empty glowing frame (no number / icon), pulsing, with a slowly rotating ring around it
            CurrentNodeFx(size)
            Box(Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick))
        } else {
        if (st.isCurrent && st.unlocked) {                              // pulsing halo on the active node
            Image(painterResource(R.drawable.jm_ring_glow), null,
                Modifier.requiredSize(size * 2.0f).graphicsLayer { scaleX = pulse; scaleY = pulse; alpha = 1.4f - pulse },
                contentScale = ContentScale.Fit)
        }
        Image(painterResource(frame), n.title,
            Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
            contentScale = ContentScale.Fit)
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            when {
                !st.unlocked -> {
                    Image(painterResource(R.drawable.jm_lock), "Locked", Modifier.size(size * 0.36f), contentScale = ContentScale.Fit)
                    if (!n.isBoss) Text("${n.stageNumber}", color = Cream.copy(alpha = 0.85f), fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Serif)
                }
                n.isBoss && done -> {                                   // cleared boss: just a bigger crown
                    Image(painterResource(R.drawable.jm_crown), "Boss", Modifier.size(size * 0.54f), contentScale = ContentScale.Fit)
                }
                n.isBoss -> {
                    Image(painterResource(R.drawable.jm_crown), "Boss", Modifier.size(size * 0.42f), contentScale = ContentScale.Fit)
                    Text("BOSS", color = Gold, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                }
                done -> {                                               // cleared stage: only the icon, bigger and white (no number)
                    Icon(CategoryStyle.icon(n.category.orEmpty(), n.iconKey), n.category, tint = Color.White, modifier = Modifier.size(size * 0.48f))
                }
                else -> {
                    Icon(CategoryStyle.icon(n.category.orEmpty(), n.iconKey), n.category, tint = NodeInk, modifier = Modifier.size(size * 0.30f))
                    Text("${n.stageNumber}", color = NodeInk, fontSize = (size.value * 0.27f).sp, fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Serif)
                }
            }
        }
        }
    }
}

/**
 * The frame of the current stage: Current_Node_Frame (black background turned transparent) drawn with BlendMode.Screen,
 * so it brightens whatever is behind it, plus the glow ring rotating around it. Alpha + scale pulse breathe the glow.
 * Everything is animated inside the draw scope (no graphicsLayer alpha) so the blend keeps seeing the map behind it.
 */
@Composable
private fun CurrentNodeFx(size: Dp) {
    val frame = ImageBitmap.imageResource(R.drawable.jm_current_frame)
    val ring = ImageBitmap.imageResource(R.drawable.jm_current_ring)
    val t = rememberInfiniteTransition(label = "currentFx")
    val spin by t.animateFloat(0f, 360f, infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "spin")
    val breathe by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1300, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breathe")
    Canvas(Modifier.requiredSize(size * 2.2f)) {
        val c = center
        val s = size.toPx()                                        // node size in px (param), not the canvas size
        fun dst(d: Float) = IntSize(d.toInt(), d.toInt())
        fun off(d: Float) = IntOffset((c.x - d / 2f).toInt(), (c.y - d / 2f).toInt())
        // ONE shared scale for both layers: when the frame swells by x%, the ring swells by x% at the same moment.
        val k = 1f + 0.06f * breathe
        // smaller than before: frame ring ~70% of its artwork -> ~1.22x the node size; ring a touch larger
        val fd = s * 1.22f * k
        val rd = s * 1.28f * k
        // frame and ring rotate together (same angle), pivoting on the shared centre
        rotate(spin, pivot = c) {
            drawImage(frame, dstOffset = off(fd), dstSize = dst(fd), alpha = 0.80f + 0.20f * breathe,
                blendMode = BlendMode.Screen, filterQuality = FilterQuality.Medium)
            drawImage(ring, dstOffset = off(rd), dstSize = dst(rd), alpha = 0.80f + 0.20f * breathe,
                blendMode = BlendMode.Screen, filterQuality = FilterQuality.Medium)
        }
    }
}

private enum class ShadowKind { Locked, Current, Done }

/**
 * Ground shadow under a node frame: black for a locked / not-yet-cleared stage, a strong amber glow for the
 * current stage, a softer amber glow for a cleared one. Drawn behind the frame, so only the lower rim shows.
 */
@Composable
private fun NodeShadow(nodeSize: Dp, kind: ShadowKind) {
    Canvas(Modifier.requiredSize(nodeSize * 2.4f)) {
        val s = nodeSize.toPx()
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f + s * 0.46f
        val (color, radius, squash) = when (kind) {
            ShadowKind.Locked -> Triple(Color.Black.copy(alpha = 0.85f), s * 0.66f, 0.34f)
            ShadowKind.Current -> Triple(Color(0xFFFFA630).copy(alpha = 0.95f), s * 1.05f, 0.40f)
            ShadowKind.Done -> Triple(Color(0xFFFF9A2E).copy(alpha = 0.40f), s * 0.74f, 0.34f)
        }
        scale(scaleX = 1f, scaleY = squash, pivot = Offset(cx, cy)) {
            drawCircle(Brush.radialGradient(listOf(color, color.copy(alpha = color.alpha * 0.35f), Color.Transparent),
                center = Offset(cx, cy), radius = radius), radius = radius, center = Offset(cx, cy))
        }
    }
}

/** Stage name (serif, centred) with the glowing divider underneath; PREMIUM marker when the category is premium. */
@Composable
private fun StageLabel(st: JourneyNodeState, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(st.node.title, color = if (st.unlocked) Cream else Cream.copy(alpha = 0.62f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Serif, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, lineHeight = 15.sp)
        Image(painterResource(R.drawable.jm_divider), null, Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth,
            alpha = if (st.unlocked) 1f else 0.55f)
        if (st.node.premium) PremiumTag()
    }
}

/** 0-3 stars (lit gold / dark metal), the middle one sits slightly higher like the reference. */
@Composable
private fun StarRow(stars: Int, starSize: Dp = 16.dp) {
    Row(horizontalArrangement = Arrangement.spacedBy(1.dp), verticalAlignment = Alignment.Top) {
        repeat(3) { i ->
            Image(painterResource(if (i < stars) R.drawable.jm_star_on else R.drawable.jm_star_off), null,
                Modifier.size(starSize).offset(y = if (i == 1) (-2).dp else 0.dp), contentScale = ContentScale.Fit)
        }
    }
}

/** Full-screen castle backdrop (fixed behind the scrolling map) with a soft dark wash for readability. */
@Composable
private fun JourneyBackground() {
    Box(Modifier.fillMaxSize()) {
        Image(painterResource(R.drawable.jm_bg), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
            Color.Black.copy(alpha = 0.35f), Color.Black.copy(alpha = 0.05f), Color.Black.copy(alpha = 0.40f)))))
    }
}

/** Header counter: artwork icon + value (stars collected, coins). */
@Composable
private fun DiamondPill(count: Int) {
    val shape = RoundedCornerShape(50)
    Row(Modifier.clip(shape).background(Color.Black.copy(alpha = 0.55f)).border(1.dp, Color(0xFF3E7FA0), shape)
        .padding(start = 6.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Image(painterResource(R.drawable.ic_diamond), null, Modifier.size(22.dp), contentScale = ContentScale.Fit)
        Text("$count", fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, color = Cream, maxLines = 1)
    }
}

@Composable
private fun ImagePill(res: Int, text: String) {
    val shape = RoundedCornerShape(50)
    Row(Modifier.clip(shape).background(Color.Black.copy(alpha = 0.55f)).border(1.dp, Color(0xFF8A5A22), shape)
        .padding(start = 6.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Image(painterResource(res), null, Modifier.size(22.dp), contentScale = ContentScale.Fit)
        Text(text, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, color = Cream, maxLines = 1)
    }
}

// ───────────────────────────── preview sheet ─────────────────────────────

@Composable
private fun LevelPreview(st: JourneyNodeState, onStart: () -> Unit) {
    val n = st.node
    val e = n.enemy
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (n.isBoss) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(BossRed.copy(alpha = 0.18f)).border(1.5.dp, BossRed, CircleShape),
                    contentAlignment = Alignment.Center) { Icon(Icons.Filled.EmojiEvents, null, tint = BossRed) }
            } else CategoryBadge(n.category.orEmpty(), n.iconKey, 44.dp, iconUrl = n.iconUrl, ring = 2.dp)
            Column(Modifier.weight(1f)) {
                Text(n.title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = C.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        when {
                            n.isBoss -> "Zone Boss Gate"
                            n.parts > 1 -> "Stage ${n.stageNumber} · Part ${n.part}/${n.parts}"
                            else -> "Stage ${n.stageNumber}"
                        },
                        fontSize = 12.sp, color = C.Muted,
                    )
                    if (n.premium) PremiumTag()
                }
            }
            Text("CEFR ${n.level}", color = C.Amber, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, C.Amber, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp))
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InfoTile("Words", "${n.wordCount}", Modifier.weight(1f))
            Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(C.CardDeep)
                .border(1.dp, C.Border, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 8.dp)) {
                Text("BEST", fontSize = 10.sp, color = C.Muted, letterSpacing = 1.sp, fontWeight = FontWeight.SemiBold)
                StarRow(st.stars)
            }
            InfoTile("Coins", "+${e.reward * JourneyRewards.multiplier(n.level)}", Modifier.weight(1f))
        }

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.CardDeep)
            .border(1.dp, if (n.isBoss) BossRed.copy(alpha = 0.7f) else C.Border, RoundedCornerShape(12.dp)).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(if (n.isBoss) "BOSS" else "OPPONENT", fontSize = 10.sp, color = C.Muted, letterSpacing = 1.sp, fontWeight = FontWeight.SemiBold)
            Text(e.name, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = if (n.isBoss) BossRed else C.Text)
            Text("HP ${e.maxHp}  ·  Shield ${e.maxShield}  ·  Attack ${e.attack}", fontSize = 12.sp, color = C.Muted)
        }

        Text(
            "Win: +${e.reward} coins (+2 per correct answer). First clear +${if (n.isBoss) JourneyRewards.FIRST_CLEAR_BOSS else JourneyRewards.FIRST_CLEAR}, " +
                "+${JourneyRewards.PER_NEW_STAR} per new star, +${JourneyRewards.FIRST_THREE_STAR} for your first 3★.",
            fontSize = 12.sp, color = C.Muted,
        )
        JourneyRewards.multiplier(n.level).let { m ->
            if (m > 1) Text("CEFR ${n.level}: ${m}x coins and diamonds on this stage.", fontSize = 12.sp, color = C.Amber, fontWeight = FontWeight.SemiBold)
        }
        Text("1 star = 1 diamond (x${JourneyRewards.multiplier(n.level)}), only for NEW stars.", fontSize = 11.sp, color = C.Muted)
        Text("★ win   ★★ 75%+ accuracy or half HP left   ★★★ 90%+ accuracy, fast or clean", fontSize = 11.sp, color = C.Muted)

        Button(onStart, Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = if (n.isBoss) BossRed else C.Amber, contentColor = if (n.isBoss) Color.White else DarkText)) {
            Icon(Icons.Filled.PlayArrow, null)
            Spacer(Modifier.width(6.dp))
            Text(if (st.stars > 0) "Replay Stage" else "Start Stage", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
    }
}

/** Small gold MEMBER marker (cosmetic for now: Member categories stay playable). */
@Composable
private fun PremiumTag() {
    Text("MEMBER", color = Color(0xFFFFD84D), fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp,
        modifier = Modifier.padding(top = 2.dp).clip(RoundedCornerShape(50)).border(1.dp, Color(0xFFFFD84D).copy(alpha = 0.7f), RoundedCornerShape(50))
            .padding(horizontal = 6.dp, vertical = 1.dp))
}

@Composable
private fun InfoTile(label: String, value: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(C.CardDeep).border(1.dp, C.Border, RoundedCornerShape(12.dp))
        .padding(horizontal = 10.dp, vertical = 8.dp)) {
        Text(label.uppercase(), fontSize = 10.sp, color = C.Muted, letterSpacing = 1.sp, fontWeight = FontWeight.SemiBold)
        Text(value, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = C.Text)
    }
}

// ───────────────────────────── header bits ─────────────────────────────

@Composable
private fun Pill(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, tint: Color) {
    val shape = RoundedCornerShape(50)
    Row(Modifier.clip(shape).background(C.Card).border(1.dp, C.Border, shape).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(16.dp))
        Text(text, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = C.Text, maxLines = 1)
    }
}

/** "Synced · 6,767 words · 2 h ago" / "Offline · using cache" / "Syncing…" */
@Composable
private fun SyncPill(s: SyncStatus, modifier: Modifier = Modifier) {
    val (icon, tint, text) = when (s.state) {
        SyncState.Syncing -> Triple(Icons.Filled.Sync, C.Amber, "Syncing words…")
        SyncState.Synced -> Triple(Icons.Filled.CloudDone, C.Heal, "${"%,d".format(s.wordCount)} words · ${sourceLabel(s)}")
        SyncState.Offline -> Triple(Icons.Filled.CloudOff, C.Amber, "Offline · using ${"%,d".format(s.wordCount)} cached words")
        SyncState.Error -> Triple(Icons.Filled.Error, C.Danger, s.message ?: "Sync problem")
        SyncState.Idle -> Triple(Icons.Filled.Sync, C.Muted, "Preparing words…")
    }
    val shape = RoundedCornerShape(50)
    Row(modifier.clip(shape).background(tint.copy(alpha = 0.12f)).border(1.dp, tint.copy(alpha = 0.5f), shape)
        .padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (s.state == SyncState.Syncing) CircularProgressIndicator(Modifier.size(14.dp), color = tint, strokeWidth = 2.dp)
        else Icon(icon, null, tint = tint, modifier = Modifier.size(15.dp))
        Text(text, fontSize = 11.sp, color = C.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun sourceLabel(s: SyncStatus): String = when {
    s.source == "bundled" -> "built-in list"
    s.source == "file" -> "from file · ${ago(s.lastSyncAt)}"
    else -> "synced ${ago(s.lastSyncAt)}"
}

private fun ago(at: Long?): String {
    if (at == null) return "just now"
    val min = (System.currentTimeMillis() - at) / 60_000
    return when {
        min < 1 -> "just now"
        min < 60 -> "$min min ago"
        min < 60 * 24 -> "${min / 60} h ago"
        else -> "${min / (60 * 24)} d ago"
    }
}
