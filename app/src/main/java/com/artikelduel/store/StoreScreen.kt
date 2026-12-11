package com.artikelduel.store

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.artikelduel.R
import com.artikelduel.domain.AbilityProgress
import com.artikelduel.domain.AbilityRules
import com.artikelduel.domain.AbilityType
import com.artikelduel.ui.DuelColors as C

private val Gold = Color(0xFFF2B35E)
private val Cream = Color(0xFFF3E4CC)
private val Ink = Color(0xFF2A1405)
private val Serif = FontFamily.Serif
private val EdgeGold = Color(0xFFD98A1E)
private val DiamondBlue = Color(0xFF5CC8FF)
private val GoldRim get() = Brush.verticalGradient(listOf(Color(0xFFFFD27A), Color(0xFFB8631A)))

private fun abilityArt(t: AbilityType): Int = when (t) {
    AbilityType.NO_DAMAGE -> R.drawable.ab_shield
    AbilityType.MEANING_REVEAL -> R.drawable.ab_translate
    AbilityType.DOUBLE_COMBO -> R.drawable.ab_bolt
}

/**
 * Shop (landscape): back, shop icon, "SHOP", the text-only Abilities / Coins / Diamonds switch, balances, an info line,
 * and a row of framed cards (art, name, subtitle, price button) for the selected section.
 */
@Composable
fun StoreScreen(ui: StoreUiState, vm: StoreViewModel, onBack: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Image(painterResource(R.drawable.lb_bg), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to Color.Black.copy(alpha = 0.22f), 0.3f to Color.Black.copy(alpha = 0.50f), 1f to Color(0xFF0B0807).copy(alpha = 0.78f))))

        Column(Modifier.fillMaxSize().displayCutoutPadding().padding(horizontal = 12.dp, vertical = 6.dp)) {
            // ── header ──
            Row(Modifier.fillMaxWidth().height(54.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)).border(1.6.dp, Gold, CircleShape)
                    .clickable(role = Role.Button, onClick = onBack), contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Cream, modifier = Modifier.size(24.dp))
                }
                Image(painterResource(R.drawable.ic_store), null, Modifier.size(46.dp), contentScale = ContentScale.Fit)
                Text("SHOP", fontSize = 28.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = Gold)
                Spacer(Modifier.weight(1f))
                // section switch: text only, no icons
                val shape = RoundedCornerShape(50)
                Row(Modifier.clip(shape).background(Color.Black.copy(alpha = 0.55f)).border(1.4.dp, EdgeGold.copy(alpha = 0.8f), shape).padding(3.dp)) {
                    StoreTab.entries.forEach { t -> SectionTab(t.title, ui.tab == t) { vm.selectTab(t) } }
                }
                Spacer(Modifier.weight(1f))
                BalancePill(R.drawable.jm_coin, "${ui.coins}", EdgeGold)
                BalancePill(R.drawable.ic_diamond, "${ui.diamonds}", Color(0xFF3E7FA0))
            }

            // ── info line ──
            val info = when (ui.tab) {
                StoreTab.ABILITIES -> "Each ability keeps up to ${AbilityRules.MAX_STOCK} extra uses. A premium hero adds free uses every match (its level)."
                StoreTab.COINS -> "Buy coins with diamonds; 1 diamond = ${StoreRules.COINS_PER_DIAMOND} coins."
                StoreTab.DIAMONDS -> "Real-money purchases will be added later (Play Store)."
            }
            Row(Modifier.align(Alignment.CenterHorizontally).padding(vertical = 4.dp).clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.45f))
                .padding(horizontal = 14.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Info, null, tint = Gold, modifier = Modifier.size(16.dp))
                Text(info, fontSize = 13.sp, fontFamily = Serif, color = Cream.copy(alpha = 0.9f), maxLines = 1)
            }

            // ── cards ──
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val gap = 14.dp
                when (ui.tab) {
                    StoreTab.ABILITIES -> {
                        val types = AbilityType.entries.toList()
                        val w = cardWidth(maxWidth, types.size, gap)
                        Row(horizontalArrangement = Arrangement.spacedBy(gap), modifier = Modifier.height(cardHeight(maxHeight, w))) {
                            types.forEach { t ->
                                val p = ui.abilities.firstOrNull { it.type == t } ?: AbilityProgress(t)
                                AbilityCard(p, ui.diamonds, Modifier.width(w).fillMaxHeight()) { vm.buyAbilityCharge(t) }
                            }
                        }
                    }
                    StoreTab.COINS -> {
                        val steps = StoreRules.DIAMOND_TO_COIN_STEPS
                        val w = cardWidth(maxWidth, steps.size + 1, gap)
                        Row(horizontalArrangement = Arrangement.spacedBy(gap), modifier = Modifier.height(cardHeight(maxHeight, w))) {
                            PackCard(R.drawable.jm_coin, 5, "%,d Coins".format(StoreRules.FREE_COIN_PACK), "Free for now", Modifier.width(w).fillMaxHeight()) {
                                PriceButton("Claim", null, gold = true, enabled = true, dim = false, onClick = vm::claimFreeCoins)
                            }
                            steps.forEachIndexed { i, d ->
                                PackCard(R.drawable.jm_coin, i + 1, "%,d Coins".format(d * StoreRules.COINS_PER_DIAMOND), packName(i, "Coin"), Modifier.width(w).fillMaxHeight()) {
                                    PriceButton("$d", R.drawable.ic_diamond, gold = false, enabled = true, dim = ui.diamonds < d) { vm.buyCoins(d) }
                                }
                            }
                        }
                    }
                    StoreTab.DIAMONDS -> {
                        val w = cardWidth(maxWidth, ui.packs.size, gap)
                        Row(horizontalArrangement = Arrangement.spacedBy(gap), modifier = Modifier.height(cardHeight(maxHeight, w))) {
                            ui.packs.forEachIndexed { i, pack ->
                                PackCard(R.drawable.ic_diamond, i + 1, "%,d Diamonds".format(pack.diamonds), packName(i, "Diamond"), Modifier.width(w).fillMaxHeight()) {
                                    PriceButton("Buy now", null, gold = false, enabled = true, dim = false) { vm.buyDiamondPack(pack) }
                                }
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(ui.message != null, Modifier.align(Alignment.BottomCenter).padding(16.dp),
            enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            val m = remember(ui.message?.id) { ui.message }
            Text(m?.text.orEmpty(), color = C.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(C.Surface)
                    .border(1.dp, if (m?.isError == true) C.Danger else C.Amber, RoundedCornerShape(14.dp))
                    .clickable { vm.dismissMessage() }.padding(horizontal = 16.dp, vertical = 12.dp))
        }
    }
}

private fun packName(i: Int, kind: String) = listOf("Starter", "Common", "Value", "Mega", "Grand", "Royal").getOrElse(i) { "Big" } + " $kind Pack"

/** Cards share the width, but never grow past 250dp (they would look stretched on a wide screen). */
private fun cardWidth(available: Dp, count: Int, gap: Dp): Dp {
    if (count <= 0) return 200.dp
    val fit = (available - 24.dp - gap * (count - 1)) / count
    return minOf(250.dp, maxOf(120.dp, fit))
}
private fun cardHeight(available: Dp, w: Dp): Dp = minOf(available - 8.dp, maxOf(260.dp, w * 1.55f))

@Composable
private fun SectionTab(text: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Text(text, fontSize = 15.sp, fontFamily = Serif, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        color = if (selected) Ink else Cream.copy(alpha = 0.85f), textAlign = TextAlign.Center,
        modifier = Modifier.clip(shape)
            .background(if (selected) Brush.verticalGradient(listOf(Color(0xFFFFC857), Color(0xFFF59E3D))) else Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent)))
            .clickable(role = Role.Tab, onClick = onClick).padding(horizontal = 22.dp, vertical = 7.dp))
}

@Composable
private fun BalancePill(icon: Int, text: String, edge: Color) {
    val shape = RoundedCornerShape(50)
    Row(Modifier.height(34.dp).clip(shape).background(Color.Black.copy(alpha = 0.6f)).border(1.2.dp, edge, shape).padding(start = 5.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Image(painterResource(icon), null, Modifier.size(26.dp), contentScale = ContentScale.Fit)
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = Cream)
    }
}

/** Gold-framed dark card with a small diamond ornament on the top edge. */
@Composable
private fun FramedCard(modifier: Modifier, tint: Color, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(modifier) {
        Column(
            Modifier.fillMaxSize().padding(top = 5.dp).clip(shape)
                .background(Brush.verticalGradient(listOf(tint.copy(alpha = 0.30f), Color(0xFF0B0807).copy(alpha = 0.92f), Color(0xFF0B0807).copy(alpha = 0.95f))))
                .border(2.dp, GoldRim, shape).padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally, content = content,
        )
        Box(Modifier.align(Alignment.TopCenter).size(11.dp).rotate(45f).background(Brush.verticalGradient(listOf(Color(0xFFFFE2A8), Color(0xFFD9741B)))))
    }
}

/** Soft glow + the art, sitting in the upper part of the card. */
@Composable
private fun CardArt(modifier: Modifier, tint: Color, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(tint.copy(alpha = 0.35f), Color.Transparent))))
        content()
    }
}

@Composable
private fun AbilityCard(p: AbilityProgress, diamonds: Int, modifier: Modifier, onBuy: () -> Unit) {
    val t = p.type
    val full = p.diamondCharges >= AbilityRules.MAX_STOCK
    FramedCard(modifier, tint = Color(0xFFE8892A)) {
        CardArt(Modifier.weight(1f), Color(0xFFFFB02E)) {
            Image(painterResource(abilityArt(t)), t.title, Modifier.fillMaxSize(0.62f), contentScale = ContentScale.Fit)
        }
        Text(t.title, fontSize = 21.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = Gold, textAlign = TextAlign.Center, maxLines = 1)
        Text(t.blurb, fontSize = 13.sp, fontFamily = Serif, color = Cream.copy(alpha = 0.85f), textAlign = TextAlign.Center, minLines = 2, maxLines = 2)
        Spacer(Modifier.height(4.dp))
        Divider()
        Text("${p.diamondCharges}/${AbilityRules.MAX_STOCK}", fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = Cream, modifier = Modifier.padding(top = 4.dp))
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(AbilityRules.MAX_STOCK) { i ->
                Box(Modifier.weight(1f).height(9.dp).clip(RoundedCornerShape(5.dp)).border(1.dp, Color(0xFF3E7FA0).copy(alpha = 0.7f), RoundedCornerShape(5.dp))
                    .background(if (i < p.diamondCharges) Brush.horizontalGradient(listOf(Color(0xFF2E8CD8), DiamondBlue)) else Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.08f)))))
            }
        }
        if (full) PriceButton("FULL", null, gold = false, enabled = false, dim = false) {}
        else PriceButton("+1", R.drawable.ic_diamond, gold = false, enabled = true, dim = diamonds < t.diamondCost, extra = "${t.diamondCost}", onClick = onBuy)
    }
}

/** Coin / diamond pack: a small pile of the currency icon (bigger pile = bigger pack), name, pack name, button. */
@Composable
private fun PackCard(icon: Int, pile: Int, title: String, subtitle: String, modifier: Modifier, button: @Composable () -> Unit) {
    val tint = if (icon == R.drawable.ic_diamond) Color(0xFF2E8CD8) else Color(0xFFE8892A)
    FramedCard(modifier, tint) {
        CardArt(Modifier.weight(1f), tint) { Pile(icon, pile) }
        Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = Cream, textAlign = TextAlign.Center, maxLines = 1)
        Spacer(Modifier.height(3.dp))
        Divider()
        Text(subtitle, fontSize = 14.sp, fontFamily = Serif, color = Cream.copy(alpha = 0.85f), textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.padding(vertical = 5.dp))
        Divider()
        Spacer(Modifier.height(8.dp))
        button()
    }
}

/** 1..5 icons arranged as a little heap. */
@Composable
private fun Pile(icon: Int, n: Int) {
    val count = n.coerceIn(1, 5)
    val offsets = listOf(0.0f to 0.0f, -0.55f to 0.25f, 0.55f to 0.25f, -0.28f to -0.38f, 0.28f to -0.38f)
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val base = minOf(maxWidth, maxHeight) * (if (count == 1) 0.62f else 0.46f)
        for (i in (count - 1) downTo 0) {
            val (dx, dy) = offsets[i]
            Image(painterResource(icon), null, Modifier.size(base).offset(x = base * dx * 0.9f, y = base * dy * 0.9f), contentScale = ContentScale.Fit)
        }
    }
}

@Composable
private fun Divider() {
    Box(Modifier.fillMaxWidth(0.8f).height(1.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, Gold.copy(alpha = 0.8f), Color.Transparent))))
}

/** Blue price plate (diamond price), gold for free claims, muted when it can't be afforded / is full. */
@Composable
private fun PriceButton(label: String, icon: Int?, gold: Boolean, enabled: Boolean, dim: Boolean, extra: String? = null, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    val bg = when {
        gold -> listOf(Color(0xFFFFC857), Color(0xFFD9741B))
        !enabled -> listOf(Color(0xFF1B5A8E), Color(0xFF0B3558))
        dim -> listOf(Color(0xFF1A3552), Color(0xFF0F2036))
        else -> listOf(Color(0xFF2E9BE0), Color(0xFF0B4A8A))
    }
    Row(
        Modifier.fillMaxWidth().height(40.dp).clip(shape).background(Brush.verticalGradient(bg))
            .border(1.8.dp, if (dim) EdgeGold.copy(alpha = 0.5f) else Color(0xFFFFD27A), shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        val ink = if (gold) Ink else Color.White.copy(alpha = if (dim) 0.7f else 1f)
        Text(label, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Serif, color = ink, maxLines = 1)
        if (icon != null) {
            Spacer(Modifier.width(6.dp))
            Image(painterResource(icon), null, Modifier.size(22.dp), contentScale = ContentScale.Fit, alpha = if (dim) 0.7f else 1f)
        }
        if (extra != null) { Spacer(Modifier.width(4.dp)); Text(extra, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Serif, color = ink) }
    }
}
