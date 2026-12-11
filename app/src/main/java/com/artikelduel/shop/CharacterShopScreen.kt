package com.artikelduel.shop

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.material.icons.filled.Lock
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.launch
import kotlin.math.ceil
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke
import com.artikelduel.R
import com.artikelduel.domain.AbilityRules
import androidx.compose.material.icons.filled.Diamond
import com.artikelduel.battle.HeroPackStore
import com.artikelduel.battle.SpriteMetrics
import com.artikelduel.domain.CharacterRules
import com.artikelduel.ui.DuelColors as C

private val DarkText = Color(0xFF1A0F00)          // text on amber / accent fills
private const val PORTRAIT_CENTER = 0.385f        // body centre as a fraction of the sprite canvas width
private val CARD_GAP = 10.dp
private const val CARDS_PER_PAGE = 6

private val Gold = Color(0xFFF2B35E)
private val Cream = Color(0xFFF3E4CC)
private val Serif = FontFamily.Serif
private val EdgeGold = Color(0xFFD98A1E)

/**
 * Heroes (landscape): header with the equipped hero's name + level, Coins / Diamonds, a horizontal row of tall hero cards
 * (art, name, level, Damage / Combo bars, Unlock / Level up / Equip), arrows on both sides and page dots.
 */
@Composable
fun CharacterShopScreen(ui: ShopUiState, vm: CharacterShopViewModel, onBack: () -> Unit) {
    // Keep the last banner while it animates out (ui.message turns null first).
    var lastMessage by remember { mutableStateOf<ShopMessage?>(null) }
    SideEffect { if (ui.message != null) lastMessage = ui.message }
    val equipped = ui.characters.firstOrNull { it.equipped }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    Box(Modifier.fillMaxSize()) {
        Image(painterResource(R.drawable.lb_bg), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to Color.Black.copy(alpha = 0.25f), 0.3f to Color.Black.copy(alpha = 0.55f), 1f to Color(0xFF0B0807).copy(alpha = 0.82f))))
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp)) {
            // ── header: back, icon, "Heroes" + equipped hero (name · level), balances ──
            Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)).border(1.6.dp, Gold, CircleShape)
                    .clickable(role = Role.Button, onClick = onBack), contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Cream, modifier = Modifier.size(24.dp))
                }
                Image(painterResource(R.drawable.lb_heroes), null, Modifier.size(46.dp), contentScale = ContentScale.Fit)
                Column(Modifier.weight(1f)) {
                    Text("Heroes", fontSize = 28.sp, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic, fontFamily = Serif, color = Gold, lineHeight = 30.sp)
                    Text(if (equipped != null) "${equipped.name} · Lv. ${equipped.level}" else "Choose your hero",
                        fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFamily = Serif, color = Gold.copy(alpha = 0.9f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                CoinChip(ui.coins)
                DiamondChip(ui.diamonds)
            }
            Spacer(Modifier.height(6.dp))

            // ── hero cards: exactly six at a time (clipped at the edges), chevrons outside, centred between header and dots ──
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val sidePad = 40.dp
                val cardW = (maxWidth - sidePad * 2 - CARD_GAP * (CARDS_PER_PAGE - 1)) / CARDS_PER_PAGE
                val cardH = minOf(maxHeight - 6.dp, cardW * 1.85f)
                val pageStep = with(density) { ((cardW + CARD_GAP) * CARDS_PER_PAGE).toPx() }
                LazyRow(
                    Modifier.padding(horizontal = sidePad).fillMaxWidth().height(cardH).align(Alignment.Center), state = listState,
                    horizontalArrangement = Arrangement.spacedBy(CARD_GAP),
                ) {
                    items(ui.characters, key = { it.id }) { c ->
                        HeroTile(c, ui.coins, ui.packs[c.id], Modifier.fillMaxHeight().width(cardW),
                            onUnlock = { vm.unlock(c.id) }, onLevelUp = { vm.levelUp(c.id) }, onEquip = { vm.equip(c.id) }, onDownload = { vm.downloadPack(c.id) })
                    }
                }
                if (listState.canScrollBackward) Chevron(false, Modifier.align(Alignment.CenterStart)) { scope.launch { listState.animateScrollBy(-pageStep) } }
                if (listState.canScrollForward) Chevron(true, Modifier.align(Alignment.CenterEnd)) { scope.launch { listState.animateScrollBy(pageStep) } }
            }

            // ── page dots ──
            val pages = ceil(ui.characters.size / CARDS_PER_PAGE.toFloat()).toInt().coerceAtLeast(1)
            val page = (listState.firstVisibleItemIndex / CARDS_PER_PAGE).coerceIn(0, pages - 1)
            Row(Modifier.fillMaxWidth().height(16.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                repeat(pages) { i ->
                    Box(Modifier.padding(horizontal = 3.dp).size(if (i == page) 8.dp else 6.dp).clip(CircleShape).background(if (i == page) Gold else Cream.copy(alpha = 0.3f)))
                }
            }
        }

        AnimatedVisibility(
            visible = ui.message != null,
            modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
            enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically(),
        ) {
            lastMessage?.let { Banner(it, vm::dismissMessage) }
        }
    }
}

@Composable
private fun Chevron(forward: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.width(40.dp).fillMaxHeight(0.5f).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(if (forward) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.AutoMirrored.Filled.KeyboardArrowLeft, null, tint = Gold, modifier = Modifier.size(38.dp))
    }
}

@Composable
private fun CoinChip(coins: Int) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.height(34.dp).clip(shape).background(Color.Black.copy(alpha = 0.6f)).border(1.2.dp, EdgeGold, shape).padding(start = 5.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Image(painterResource(R.drawable.jm_coin), "Coins", Modifier.size(26.dp), contentScale = ContentScale.Fit)
        Text("$coins", fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = Cream)
    }
}

@Composable
private fun DiamondChip(count: Int) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.height(34.dp).clip(shape).background(Color.Black.copy(alpha = 0.6f)).border(1.2.dp, Color(0xFF3E7FA0), shape).padding(start = 5.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Image(painterResource(R.drawable.ic_diamond), "Diamonds", Modifier.size(26.dp), contentScale = ContentScale.Fit)
        Text("$count", fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = Cream)
    }
}

@Composable
private fun Banner(m: ShopMessage, onClick: () -> Unit) {
    val tint = if (m.isError) C.Danger else C.Heal
    val shape = RoundedCornerShape(14.dp)
    Surface(onClick = onClick, shape = shape, color = C.Surface, border = BorderStroke(1.dp, tint)) {
        Text(m.text, Modifier.background(tint.copy(alpha = 0.14f)).padding(horizontal = 16.dp, vertical = 12.dp),
            color = C.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

private val Sans = FontFamily.SansSerif
private val Navy = Color(0xFF0A0C1C)
private val FrameGold get() = Brush.verticalGradient(listOf(Color(0xFFFFD27A), Color(0xFFB8631A)))

/** One hero card (like the mockup): framed navy card, accent-lit art, name, level pill, Damage / Combo bars, small actions. */
@Composable
private fun HeroTile(
    c: PlayerCharacter, coins: Int, pack: HeroPackUi?, modifier: Modifier,
    onUnlock: () -> Unit, onLevelUp: () -> Unit, onEquip: () -> Unit, onDownload: () -> Unit,
) {
    val accent = c.asset.accent
    val outer = RoundedCornerShape(10.dp)
    val inner = RoundedCornerShape(7.dp)
    val s = c.stats
    val max = CharacterRules.statsFor(c.id, CharacterRules.MAX_LEVEL)
    val ink = if (c.unlocked) Color.White else Color.White.copy(alpha = 0.55f)
    Column(
        modifier
            .then(if (c.equipped) Modifier.drawBehind {
                val r = CornerRadius(10.dp.toPx())
                drawRoundRect(Gold.copy(alpha = 0.16f), cornerRadius = r, style = Stroke(10.dp.toPx()))
                drawRoundRect(Gold.copy(alpha = 0.28f), cornerRadius = r, style = Stroke(5.dp.toPx()))
            } else Modifier)
            .clip(outer).background(Navy).border(if (c.equipped) 2.dp else 1.5.dp, FrameGold, outer)
            .padding(3.dp).clip(inner).border(0.8.dp, Gold.copy(alpha = 0.35f), inner),
    ) {
        // art: strong accent glow behind the hero, fading into the card
        Box(
            Modifier.weight(1f).fillMaxWidth()
                .background(Brush.radialGradient(listOf(accent.copy(alpha = 0.95f), accent.copy(alpha = 0.50f), Navy), radius = 360f))
                .clickable(enabled = c.unlocked && !c.equipped, role = Role.Button, onClick = onEquip),   // tap a hero = select it
        ) {
            HeroArt(c)
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(26.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Navy))))
            if (c.premium) Text("PREMIUM", fontSize = 8.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Sans, color = Color(0xFFFFD84D), letterSpacing = 0.4.sp,
                modifier = Modifier.align(Alignment.TopStart).padding(4.dp).clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 5.dp, vertical = 1.dp))
            if (c.equipped) Icon(Icons.Filled.Check, "In battle", tint = DarkText, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(18.dp).clip(CircleShape).background(Gold).padding(2.dp))
            if (!c.unlocked) Icon(Icons.Filled.Lock, "Locked", tint = Color.White, modifier = Modifier.align(Alignment.Center).size(26.dp))
            if (pack != null) PackBadge(pack, onDownload, Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp))
        }
        // info
        Column(Modifier.fillMaxWidth().padding(horizontal = 7.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(c.name, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, fontFamily = Sans, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center, lineHeight = 14.sp, modifier = Modifier.height(28.dp).wrapContentHeight(Alignment.CenterVertically))
            LevelPill(c)
            StatBar(R.drawable.nav_pvp, "Damage +${s.attackBonusPercent}%", s.attackBonusPercent, max.attackBonusPercent, ink)
            StatBar(R.drawable.ab_shield, "Combo +${s.comboBonusPercent}%", s.comboBonusPercent, max.comboBonusPercent, ink)
            AbilityRules.abilityOf(c.id)?.let {
                Text(it.title + if (c.unlocked) " · ${c.level}/match" else "", fontSize = 8.5.sp, fontFamily = Sans, color = Gold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Actions(c, coins, onUnlock, onLevelUp, onEquip)
        }
    }
}

/** Idle sprite cropped around the body (the baked canvas is wide; the hero sits left of centre). */
@Composable
private fun HeroArt(c: PlayerCharacter) {
    val gray = remember { ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) }
    val portraitFile = c.asset.sprites.portraitFile                       // downloaded pack: the new art
    val downloaded by produceState<ImageBitmap?>(null, portraitFile) {
        value = portraitFile?.let { f -> withContext(Dispatchers.IO) { runCatching { BitmapFactory.decodeFile(f.path)?.asImageBitmap() }.getOrNull() } }
    }
    val res = c.asset.sprites.idleRes
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val imgW = maxHeight.value * SpriteMetrics.ASPECT
        val frac = if (imgW <= maxWidth.value) 0.5f else ((imgW * PORTRAIT_CENTER - maxWidth.value / 2f) / (imgW - maxWidth.value)).coerceIn(0f, 1f)
        val align = BiasAlignment(frac * 2f - 1f, 0f)
        val alpha = if (c.unlocked) 1f else 0.5f
        val filter = if (c.unlocked) null else gray
        val fresh = downloaded
        if (fresh != null) Image(fresh, c.name, Modifier.fillMaxSize(), alignment = align, contentScale = ContentScale.Crop, alpha = alpha, colorFilter = filter)
        else if (res != 0) Image(painterResource(res), c.name, Modifier.fillMaxSize(), alignment = align, contentScale = ContentScale.Crop, alpha = alpha, colorFilter = filter)
    }
}

@Composable
private fun LevelPill(c: PlayerCharacter) {
    val (text, color) = when {
        !c.unlocked -> "LOCKED" to Color.White.copy(alpha = 0.7f)
        c.isMax -> "MAX. Lv. ${CharacterRules.MAX_LEVEL}" to Cream
        else -> "Lv. ${c.level}" to Cream
    }
    Text(text, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, fontFamily = Sans, color = color,
        modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, Gold.copy(alpha = 0.75f), RoundedCornerShape(50)).padding(horizontal = 9.dp, vertical = 1.dp))
}

/** icon + "Damage +32%" with a thin bar underneath (value relative to this hero's level 5). */
@Composable
private fun StatBar(icon: Int, text: String, value: Int, maxValue: Int, ink: Color) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Image(painterResource(icon), null, Modifier.size(13.dp), contentScale = ContentScale.Fit)
            Text(text, fontSize = 10.sp, fontFamily = Sans, fontWeight = FontWeight.Medium, color = ink, maxLines = 1)
        }
        val f = if (maxValue <= 0) 0f else (value.toFloat() / maxValue).coerceIn(0f, 1f)
        Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.16f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(f).background(Brush.horizontalGradient(listOf(Color(0xFFE88D2A), Color(0xFFFFC857)))))
        }
    }
}

@Composable
private fun Actions(c: PlayerCharacter, coins: Int, onUnlock: () -> Unit, onLevelUp: () -> Unit, onEquip: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(22.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        if (!c.unlocked) {
            PriceButton("Unlock", c.unlockPrice, coins, Modifier.weight(1f), onUnlock)
        } else {
            if (c.equipped) Text("✓ In battle", fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = Sans, color = Gold, maxLines = 1,
                textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            else Text("Equip", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, fontFamily = Sans, color = Color.White, textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(50)).border(1.2.dp, Gold, RoundedCornerShape(50))
                    .clickable(role = Role.Button, onClick = onEquip).wrapContentHeight(Alignment.CenterVertically))
            c.nextLevelCost?.let { PriceButton("↑", it, coins, Modifier.weight(1f), onLevelUp) }
        }
    }
}

/** Always tappable: when coins are short it looks muted, and the tap explains it. */
@Composable
private fun PriceButton(label: String, cost: Int, coins: Int, modifier: Modifier, onClick: () -> Unit) {
    val affordable = coins >= cost
    val shape = RoundedCornerShape(50)
    Row(
        modifier.fillMaxHeight().clip(shape).background(Color.Black.copy(alpha = 0.35f))
            .border(if (affordable) 1.4.dp else 1.dp, if (affordable) Gold else Gold.copy(alpha = 0.4f), shape).clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        val c = if (affordable) Color.White else Color.White.copy(alpha = 0.6f)
        Text(label, fontWeight = FontWeight.Bold, fontFamily = Sans, fontSize = 10.sp, color = c)
        Spacer(Modifier.width(3.dp))
        Image(painterResource(R.drawable.jm_coin), null, Modifier.size(13.dp), contentScale = ContentScale.Fit, alpha = if (affordable) 1f else 0.7f)
        Spacer(Modifier.width(2.dp))
        Text("$cost", fontWeight = FontWeight.Bold, fontFamily = Sans, fontSize = 10.sp, color = c, maxLines = 1)
    }
}

/** On the portrait: "Download animation (4.5 MB)" -> progress -> check mark. Without the download the hero keeps its old static sprites. */
@Composable
private fun PackBadge(pack: HeroPackUi, onDownload: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    val mb = "%.1f MB".format(pack.sizeBytes / 1_000_000f)
    when (val st = pack.state) {
        HeroPackStore.State.Installed ->
            Row(modifier.clip(shape).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Icon(Icons.Filled.Check, null, tint = Gold, modifier = Modifier.size(12.dp))
                Text("Animated", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Gold)
            }
        is HeroPackStore.State.Downloading ->
            Column(modifier.width(104.dp).clip(shape).background(Color.Black.copy(alpha = 0.7f)).padding(horizontal = 8.dp, vertical = 3.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${(st.fraction * 100).toInt()}%", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Cream)
                LinearProgressIndicator(progress = { st.fraction }, modifier = Modifier.fillMaxWidth().height(4.dp).clip(shape), color = Gold, trackColor = Color.White.copy(alpha = 0.18f))
            }
        else -> {
            val failed = st is HeroPackStore.State.Failed
            Row(modifier.clip(shape).background(Color.Black.copy(alpha = 0.72f)).border(1.2.dp, if (failed) C.Danger else Gold, shape)
                .clickable(role = Role.Button, onClick = onDownload).padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Filled.Download, null, tint = if (failed) C.Danger else Gold, modifier = Modifier.size(15.dp))
                Text(if (failed) "Retry · $mb" else "Animation · $mb", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Cream, maxLines = 1)
            }
        }
    }
}
