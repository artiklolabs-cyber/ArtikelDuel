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
import com.artikelduel.battle.SpriteMetrics
import com.artikelduel.domain.CharacterRules
import com.artikelduel.ui.DuelColors as C

private val DarkText = Color(0xFF1A0F00)          // text on amber / accent fills
private const val PORTRAIT_W = 128f
private const val PORTRAIT_H = 118f
private const val PORTRAIT_CENTER = 0.385f        // body centre as a fraction of the sprite canvas width

/** Character Shop & Upgrade: coin balance, 5 heroes, unlock / level up (Lv 1..5) / equip. */
@Composable
fun CharacterShopScreen(ui: ShopUiState, vm: CharacterShopViewModel, onBack: () -> Unit) {
    // Keep the last banner while it animates out (ui.message turns null first).
    var lastMessage by remember { mutableStateOf<ShopMessage?>(null) }
    SideEffect { if (ui.message != null) lastMessage = ui.message }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = C.Text) }
                Column(Modifier.weight(1f)) {
                    Text("Heroes", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = C.Amber)
                    Text("Shop & Upgrade · max Lv. ${CharacterRules.MAX_LEVEL}", fontSize = 12.sp, color = C.Muted)
                }
                CoinChip(ui.coins)
            }
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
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
        Modifier.clip(shape).background(C.Card).border(1.dp, C.Border, shape).padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Filled.MonetizationOn, "Coins", tint = C.Das, modifier = Modifier.size(20.dp))
        Text("$coins", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = C.Text)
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
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(C.Card)
            .border(if (c.equipped) 2.dp else 1.dp, if (c.equipped) C.Amber else C.Border, shape).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Portrait(c)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(c.name, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = C.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (c.premium) Pill("PREMIUM", Color(0xFFFFD84D))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LevelBadge(c)
                if (c.equipped) Pill("EQUIPPED", C.Amber)
            }
            if (c.unlocked) LevelPips(c.level, accent)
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
    Box(
        Modifier.size(PORTRAIT_W.dp, PORTRAIT_H.dp).clip(RoundedCornerShape(14.dp))
            .background(Brush.verticalGradient(listOf(c.asset.accent.copy(alpha = 0.22f), C.CardDeep))),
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
        if (!c.unlocked) Icon(Icons.Filled.Lock, "Locked", tint = C.Text, modifier = Modifier.size(30.dp))
    }
}

@Composable
private fun LevelBadge(c: PlayerCharacter) {
    when {
        !c.unlocked -> Pill("LOCKED", C.Muted)
        c.isMax -> Text("MAX (Lv. ${CharacterRules.MAX_LEVEL})", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = DarkText,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(C.Amber).padding(horizontal = 8.dp, vertical = 2.dp))
        else -> Pill("Lv. ${c.level}", c.asset.accent)
    }
}

@Composable
private fun Pill(text: String, color: Color) {
    Text(text, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = color,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.6f), RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp))
}

/** 5 segments, one per level. */
@Composable
private fun LevelPips(level: Int, accent: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(CharacterRules.MAX_LEVEL) { i ->
            Box(Modifier.width(20.dp).height(5.dp).clip(RoundedCornerShape(3.dp))
                .background(if (i < level) accent else Color.White.copy(alpha = 0.12f)))
        }
    }
}

@Composable
private fun StatLines(c: PlayerCharacter) {
    val s = c.stats
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("Damage +${s.attackBonusPercent}%  ·  HP ${s.maxHp}", fontSize = 12.sp, color = if (c.unlocked) C.Text else C.Muted)
        Text("Combo +${s.comboBonusPercent}%  ·  Tier ${c.tier}", fontSize = 11.sp, color = C.Muted)
        c.nextStats?.let { n ->
            Text("Next: +${n.attackBonusPercent}%  ·  HP ${n.maxHp}", fontSize = 11.sp, color = C.Heal)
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
        if (c.unlocked) {
            if (c.equipped) {
                Row(Modifier.height(36.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Filled.Check, null, tint = C.Amber, modifier = Modifier.size(18.dp))
                    Text("In battle", color = C.Amber, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            } else {
                OutlinedButton(onEquip, Modifier.fillMaxWidth().height(38.dp), shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, C.Amber), contentPadding = PaddingValues(horizontal = 10.dp)) {
                    Text("Equip", color = C.Amber, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/** Always tappable: when coins are short it looks muted, shows how many are missing and the tap explains it. */
@Composable
private fun PriceButton(label: String, cost: Int, coins: Int, onClick: () -> Unit) {
    val affordable = coins >= cost
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Button(
            onClick, Modifier.fillMaxWidth().height(40.dp), shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (affordable) C.Amber else C.Surface,
                contentColor = if (affordable) DarkText else C.Muted,
            ),
            border = if (affordable) null else BorderStroke(1.dp, C.Border),
            contentPadding = PaddingValues(horizontal = 10.dp),
        ) {
            Text(label, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Spacer(Modifier.width(8.dp))
            Icon(Icons.Filled.MonetizationOn, null, tint = if (affordable) DarkText else C.Das, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(3.dp))
            Text("$cost", fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        if (!affordable) Text("Need ${cost - coins} more coins", fontSize = 11.sp, color = C.Danger)
    }
}
