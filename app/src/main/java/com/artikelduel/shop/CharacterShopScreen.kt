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
import androidx.compose.material.icons.filled.Lock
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
import com.artikelduel.battle.abilityIcon
import com.artikelduel.domain.AbilityProgress
import com.artikelduel.domain.AbilityType
import androidx.compose.material.icons.filled.Diamond
import com.artikelduel.battle.SpriteMetrics
import com.artikelduel.domain.CharacterRules
import com.artikelduel.ui.DuelColors as C

private val DarkText = Color(0xFF1A0F00)          // text on amber / accent fills
private const val PORTRAIT_W = 128f
private const val PORTRAIT_H = 118f
private const val PORTRAIT_CENTER = 0.385f        // body centre as a fraction of the sprite canvas width

private val Gold = Color(0xFFF2B35E)
private val Cream = Color(0xFFF3E4CC)
private val Serif = FontFamily.Serif
private val EdgeGold = Color(0xFFD98A1E)

/** Heroes: castle / moon backdrop, framed portraits, serif stats, outlined Level up / Unlock buttons (Lv 1..5). */
@Composable
fun CharacterShopScreen(ui: ShopUiState, vm: CharacterShopViewModel, onBack: () -> Unit) {
    // Keep the last banner while it animates out (ui.message turns null first).
    var lastMessage by remember { mutableStateOf<ShopMessage?>(null) }
    SideEffect { if (ui.message != null) lastMessage = ui.message }

    Box(Modifier.fillMaxSize()) {
        Image(painterResource(R.drawable.lb_bg), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to Color.Black.copy(alpha = 0.20f), 0.22f to Color.Black.copy(alpha = 0.72f), 1f to Color(0xFF0B0807).copy(alpha = 0.90f))))
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 14.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = C.Text) }
                Image(painterResource(R.drawable.lb_heroes), null, Modifier.size(52.dp), contentScale = ContentScale.Fit)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text("Heroes", fontSize = 30.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = Gold)
                    Text("Shop & Upgrade · max Lv. ${CharacterRules.MAX_LEVEL}", fontSize = 14.sp, fontFamily = Serif, color = Gold.copy(alpha = 0.85f))
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    CoinChip(ui.coins)
                    DiamondChip(ui.diamonds)
                }
            }
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item("abilities") {
                    AbilitiesCard(ui, onUpgrade = vm::upgradeAbility, onBuyCharge = vm::buyAbilityCharge)
                }
                items(ui.characters, key = { it.id }) { c ->
                    HeroCard(c, ui.coins, onUnlock = { vm.unlock(c.id) }, onLevelUp = { vm.levelUp(c.id) }, onEquip = { vm.equip(c.id) })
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
private fun CoinChip(coins: Int) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.clip(shape).background(Color.Black.copy(alpha = 0.55f)).border(1.2.dp, EdgeGold, shape).padding(start = 8.dp, end = 16.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Image(painterResource(R.drawable.jm_coin), "Coins", Modifier.size(28.dp), contentScale = ContentScale.Fit)
        Text("$coins", fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = Cream)
    }
}

@Composable
private fun Banner(m: ShopMessage, onClick: () -> Unit) {
    val tint = if (m.isError) C.Danger else C.Heal
    val shape = RoundedCornerShape(14.dp)
    Surface(onClick = onClick, shape = shape, color = C.Surface, border = BorderStroke(1.dp, tint)) {
        Text(m.text, Modifier.background(tint.copy(alpha = 0.14f)).padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth(),
            color = C.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun HeroCard(c: PlayerCharacter, coins: Int, onUnlock: () -> Unit, onLevelUp: () -> Unit, onEquip: () -> Unit) {
    val accent = c.asset.accent
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier.fillMaxWidth()
            .then(if (c.equipped) Modifier.drawBehind {                       // glowing edge on the hero that is in battle
                val r = CornerRadius(20.dp.toPx())
                drawRoundRect(Gold.copy(alpha = 0.10f), cornerRadius = r, style = Stroke(16.dp.toPx()))
                drawRoundRect(Gold.copy(alpha = 0.20f), cornerRadius = r, style = Stroke(8.dp.toPx()))
            } else Modifier)
            .clip(shape).background(Color.Black.copy(alpha = 0.58f))
            .border(if (c.equipped) 2.dp else 1.2.dp, if (c.equipped) Gold else EdgeGold.copy(alpha = 0.75f), shape)
            .clickable(enabled = c.unlocked && !c.equipped, role = Role.Button, onClick = onEquip)       // tap a hero = select it
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Portrait(c)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(c.name, fontSize = 24.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = Cream, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 27.sp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LevelBadge(c)
                if (c.premium) Pill("PREMIUM", Color(0xFFFFD84D))
            }
            if (c.unlocked) LevelPips(c.level, Gold)
            StatLines(c)
            Actions(c, coins, onUnlock, onLevelUp, onEquip)
        }
    }
}

/** Idle sprite cropped around the body (the baked canvas is wide; the hero sits left of centre). */
@Composable
private fun Portrait(c: PlayerCharacter) {
    val imgW = PORTRAIT_H * SpriteMetrics.ASPECT
    val frac = ((imgW * PORTRAIT_CENTER - PORTRAIT_W / 2f) / (imgW - PORTRAIT_W)).coerceIn(0f, 1f)
    val gray = remember { ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) }
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier.size(PORTRAIT_W.dp, PORTRAIT_H.dp + 22.dp).clip(shape)
            .background(Brush.verticalGradient(listOf(c.asset.accent.copy(alpha = 0.26f), Color(0xFF120C08))))
            .border(1.5.dp, EdgeGold.copy(alpha = 0.8f), shape),
        contentAlignment = Alignment.Center,
    ) {
        val res = c.asset.sprites.idleRes
        if (res != 0) {
            Image(
                painterResource(res), c.name, Modifier.fillMaxSize(),
                alignment = BiasAlignment(frac * 2f - 1f, 0f), contentScale = ContentScale.Crop,
                alpha = if (c.unlocked) 1f else 0.5f, colorFilter = if (c.unlocked) null else gray,
            )
        } else {
            Text(c.name.take(1), fontSize = 40.sp, fontWeight = FontWeight.Bold, color = c.asset.accent)
        }
        if (!c.unlocked) Icon(Icons.Filled.Lock, "Locked", tint = Color.White, modifier = Modifier.size(34.dp))
    }
}

@Composable
private fun LevelBadge(c: PlayerCharacter) {
    when {
        !c.unlocked -> Pill("LOCKED", Cream.copy(alpha = 0.75f))
        c.isMax -> Pill("MAX · Lv. ${CharacterRules.MAX_LEVEL}", Gold)
        else -> Pill("Lv. ${c.level}", Gold)
    }
}

@Composable
private fun Pill(text: String, color: Color) {
    Text(text, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = color,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.35f))
            .border(1.4.dp, color.copy(alpha = 0.85f), RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 3.dp))
}

/** 5 segments, one per level. */
@Composable
private fun LevelPips(level: Int, accent: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(CharacterRules.MAX_LEVEL) { i ->
            Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp))
                .background(if (i < level) Brush.horizontalGradient(listOf(Color(0xFFE88D2A), Color(0xFFFFC857))) else Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.14f)))))
        }
    }
}

@Composable
private fun StatLines(c: PlayerCharacter) {
    val s = c.stats
    val ink = if (c.unlocked) Cream else Cream.copy(alpha = 0.55f)
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text("Damage +${s.attackBonusPercent}%  ·  HP ${s.maxHp}", fontSize = 17.sp, fontFamily = Serif, color = ink)
        Text("Combo +${s.comboBonusPercent}%  ·  Tier ${c.tier}", fontSize = 17.sp, fontFamily = Serif, color = ink)
        c.nextStats?.let { n ->
            Text("Next: +${n.attackBonusPercent}%  ·  HP ${n.maxHp}", fontSize = 13.sp, fontFamily = Serif, color = C.Heal)
        }
    }
}

@Composable
private fun Actions(c: PlayerCharacter, coins: Int, onUnlock: () -> Unit, onLevelUp: () -> Unit, onEquip: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when {
            !c.unlocked -> PriceButton("Unlock", c.unlockPrice, coins, onUnlock)
            c.nextLevelCost != null -> PriceButton("Level up", c.nextLevelCost!!, coins, onLevelUp)
        }
        if (c.unlocked && c.equipped) {
            Row(Modifier.height(30.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.Check, null, tint = Gold, modifier = Modifier.size(20.dp))
                Text("In battle", color = Gold, fontSize = 17.sp, fontFamily = Serif, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** Always tappable: when coins are short it looks muted, shows how many are missing and the tap explains it. */
@Composable
private fun PriceButton(label: String, cost: Int, coins: Int, onClick: () -> Unit) {
    val affordable = coins >= cost
    val shape = RoundedCornerShape(50)
    val edge = if (affordable) Gold else EdgeGold.copy(alpha = 0.6f)
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            Modifier.fillMaxWidth().height(48.dp).clip(shape)
                .background(if (affordable) Brush.verticalGradient(listOf(Color(0xFF2E1B08), Color(0xFF1B1006))) else Brush.verticalGradient(listOf(Color(0xFF14100D), Color(0xFF14100D))))
                .border(if (affordable) 2.dp else 1.5.dp, edge, shape).clickable(role = Role.Button, onClick = onClick),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
        ) {
            Text(label, fontWeight = FontWeight.Bold, fontFamily = Serif, fontSize = 20.sp, color = if (affordable) Cream else Cream.copy(alpha = 0.7f))
            Spacer(Modifier.width(16.dp))
            Image(painterResource(R.drawable.jm_coin), null, Modifier.size(26.dp), contentScale = ContentScale.Fit, alpha = if (affordable) 1f else 0.75f)
            Spacer(Modifier.width(6.dp))
            Text("$cost", fontWeight = FontWeight.Bold, fontFamily = Serif, fontSize = 20.sp, color = if (affordable) Cream else Cream.copy(alpha = 0.7f))
        }
    }
}

@Composable
private fun DiamondChip(count: Int) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.clip(shape).background(Color.Black.copy(alpha = 0.55f)).border(1.2.dp, Color(0xFF3E7FA0), shape).padding(start = 8.dp, end = 14.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Filled.Diamond, "Diamonds", tint = Color(0xFF6FD3FF), modifier = Modifier.size(22.dp))
        Text("$count", fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = Cream)
    }
}

/** The three premium abilities: level pips (free charges per battle), coin upgrade, and a diamond top-up for one extra charge. */
@Composable
private fun AbilitiesCard(ui: ShopUiState, onUpgrade: (AbilityType) -> Unit, onBuyCharge: (AbilityType) -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Color.Black.copy(alpha = 0.58f)).border(1.2.dp, EdgeGold.copy(alpha = 0.75f), shape).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Premium Abilities", fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = Gold)
        Text("For the 3 premium heroes. Level = free uses per battle; diamonds add extra uses.", fontSize = 13.sp, fontFamily = Serif, color = Cream.copy(alpha = 0.75f))
        AbilityType.entries.forEach { type ->
            val p = ui.abilities.firstOrNull { it.type == type } ?: AbilityProgress(type)
            AbilityRow(p, ui.coins, ui.diamonds, onUpgrade = { onUpgrade(type) }, onBuyCharge = { onBuyCharge(type) })
        }
    }
}

@Composable
private fun AbilityRow(p: AbilityProgress, coins: Int, diamonds: Int, onUpgrade: () -> Unit, onBuyCharge: () -> Unit) {
    val type = p.type
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(abilityIcon(type), null, tint = Gold, modifier = Modifier.size(28.dp))
            Column(Modifier.weight(1f)) {
                Text(type.title, fontSize = 19.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = Cream)
                Text(type.blurb, fontSize = 12.sp, fontFamily = Serif, color = Cream.copy(alpha = 0.7f))
            }
            Text(if (p.level == 0) "Not owned" else "Lv. ${p.level} · ${p.level}/battle", fontSize = 13.sp, fontFamily = Serif, color = if (p.level == 0) Cream.copy(alpha = 0.6f) else Gold)
        }
        LevelPips(p.level, Gold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val cost = p.nextCoinCost
            AbilityButton(
                if (cost == null) "MAX" else (if (p.level == 0) "Buy " else "Lv. ${p.level + 1} ") + "%,d".format(cost),
                R.drawable.jm_coin, null, enabled = cost != null, affordable = cost == null || coins >= cost,
                modifier = Modifier.weight(1.4f), onClick = onUpgrade)
            AbilityButton("+1 · ${type.diamondCost}", null, Icons.Filled.Diamond, enabled = true, affordable = diamonds >= type.diamondCost,
                modifier = Modifier.weight(1f), onClick = onBuyCharge)
        }
        if (p.diamondCharges > 0) Text("Extra charges stored: ${p.diamondCharges}", fontSize = 12.sp, fontFamily = Serif, color = Color(0xFF6FD3FF))
    }
}

@Composable
private fun AbilityButton(text: String, coinRes: Int?, icon: androidx.compose.ui.graphics.vector.ImageVector?, enabled: Boolean, affordable: Boolean,
                          modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    val edge = if (affordable && enabled) Gold else EdgeGold.copy(alpha = 0.5f)
    Row(
        modifier.height(40.dp).clip(shape).background(Color(0xFF1B1006)).border(1.5.dp, edge, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (coinRes != null) { Image(painterResource(coinRes), null, Modifier.size(20.dp)); Spacer(Modifier.width(6.dp)) }
        if (icon != null) { Icon(icon, null, tint = Color(0xFF6FD3FF), modifier = Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)) }
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = if (affordable) Cream else Cream.copy(alpha = 0.55f))
    }
}
