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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.artikelduel.R
import com.artikelduel.battle.abilityIcon
import com.artikelduel.domain.AbilityProgress
import com.artikelduel.domain.AbilityRules
import com.artikelduel.domain.AbilityType
import com.artikelduel.ui.DuelColors as C

private val Gold = Color(0xFFF2B35E)
private val Cream = Color(0xFFF3E4CC)
private val Serif = FontFamily.Serif
private val EdgeGold = Color(0xFFD98A1E)
private val DiamondBlue = Color(0xFF6FD3FF)

/** Shop hub with three sections: Abilities, Coins, Diamonds. */
@Composable
fun StoreScreen(ui: StoreUiState, vm: StoreViewModel, onBack: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Image(painterResource(R.drawable.lb_bg), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to Color.Black.copy(alpha = 0.20f), 0.22f to Color.Black.copy(alpha = 0.72f), 1f to Color(0xFF0B0807).copy(alpha = 0.90f))))
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 14.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = C.Text) }
                Image(painterResource(R.drawable.ic_store), null, Modifier.size(50.dp), contentScale = ContentScale.Fit)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text("Shop", fontSize = 30.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = Gold)
                    Text("Abilities · Coins · Diamonds", fontSize = 14.sp, fontFamily = Serif, color = Gold.copy(alpha = 0.85f))
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Pill("${ui.coins}", EdgeGold, coin = true)
                    Pill("${ui.diamonds}", Color(0xFF3E7FA0), diamond = true)
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StoreTab.entries.forEach { t -> Tab(t.title, ui.tab == t, Modifier.weight(1f)) { vm.selectTab(t) } }
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (ui.tab) {
                    StoreTab.ABILITIES -> {
                        item("ab_note") { Note("Each ability keeps up to ${AbilityRules.MAX_STOCK} extra uses. A premium hero adds free uses every match (its level).") }
                        items(AbilityType.entries.toList(), key = { it.id }) { t ->
                            val p = ui.abilities.firstOrNull { it.type == t } ?: AbilityProgress(t)
                            AbilityCard(p, ui.diamonds) { vm.buyAbilityCharge(t) }
                        }
                    }
                    StoreTab.COINS -> {
                        item("coin_free") {
                            ShopCard {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Image(painterResource(R.drawable.jm_coin), null, Modifier.size(46.dp), contentScale = ContentScale.Fit)
                                    Column(Modifier.weight(1f)) {
                                        Text("%,d coins".format(StoreRules.FREE_COIN_PACK), fontSize = 21.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = Cream)
                                        Text("Free for now", fontSize = 13.sp, fontFamily = Serif, color = Color(0xFF6BE36F))
                                    }
                                    Action("Claim", enabled = true, onClick = vm::claimFreeCoins)
                                }
                            }
                        }
                        item("coin_note") { Note("Buy coins with diamonds: 1 diamond = ${StoreRules.COINS_PER_DIAMOND} coins.") }
                        items(StoreRules.DIAMOND_TO_COIN_STEPS, key = { "dc_$it" }) { d ->
                            ShopCard {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Image(painterResource(R.drawable.jm_coin), null, Modifier.size(36.dp), contentScale = ContentScale.Fit)
                                    Text("%,d coins".format(d * StoreRules.COINS_PER_DIAMOND), Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = Cream)
                                    Action("$d", diamond = true, enabled = true, dim = ui.diamonds < d) { vm.buyCoins(d) }
                                }
                            }
                        }
                    }
                    StoreTab.DIAMONDS -> {
                        item("dia_note") { Note("Real-money purchases will be added later (Play Store).") }
                        items(ui.packs, key = { it.id }) { pack ->
                            ShopCard {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Image(painterResource(R.drawable.ic_diamond), null, Modifier.size(42.dp), contentScale = ContentScale.Fit)
                                    Text("%,d diamonds".format(pack.diamonds), Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = Cream)
                                    Action("Buy now", enabled = true) { vm.buyDiamondPack(pack) }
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

@Composable
private fun Pill(text: String, edge: Color, coin: Boolean = false, diamond: Boolean = false) {
    val shape = RoundedCornerShape(50)
    Row(Modifier.clip(shape).background(Color.Black.copy(alpha = 0.55f)).border(1.2.dp, edge, shape).padding(start = 8.dp, end = 14.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (coin) Image(painterResource(R.drawable.jm_coin), null, Modifier.size(24.dp), contentScale = ContentScale.Fit)
        if (diamond) Image(painterResource(R.drawable.ic_diamond), null, Modifier.size(24.dp), contentScale = ContentScale.Fit)
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = Cream)
    }
}

@Composable
private fun Tab(text: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(modifier.height(42.dp).clip(shape).background(if (selected) Color(0xFF2B1A0A) else Color(0xFF211710).copy(alpha = 0.92f))
        .border(if (selected) 2.dp else 1.dp, if (selected) C.Amber else Color(0xFF5A4030), shape).clickable(role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center) {
        Text(text, fontSize = 16.sp, fontFamily = Serif, color = if (selected) Gold else Cream, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@Composable
private fun Note(text: String) = Text(text, fontSize = 13.sp, fontFamily = Serif, color = Cream.copy(alpha = 0.8f))

@Composable
private fun ShopCard(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(Color.Black.copy(alpha = 0.58f)).border(1.2.dp, EdgeGold.copy(alpha = 0.75f), shape).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable
private fun Action(text: String, diamond: Boolean = false, enabled: Boolean, dim: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(Modifier.heightIn(min = 42.dp).clip(shape).background(Color(0xFF1B1006)).border(1.5.dp, if (dim) EdgeGold.copy(alpha = 0.5f) else Gold, shape)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (diamond) Image(painterResource(R.drawable.ic_diamond), null, Modifier.size(20.dp), contentScale = ContentScale.Fit)
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = if (dim) Cream.copy(alpha = 0.6f) else Cream)
    }
}

@Composable
private fun AbilityCard(p: AbilityProgress, diamonds: Int, onBuy: () -> Unit) {
    val t = p.type
    val full = p.diamondCharges >= AbilityRules.MAX_STOCK
    ShopCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(abilityIcon(t), null, tint = Gold, modifier = Modifier.size(34.dp))
            Column(Modifier.weight(1f)) {
                Text(t.title, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = Cream)
                Text(t.blurb, fontSize = 13.sp, fontFamily = Serif, color = Cream.copy(alpha = 0.75f))
            }
            Text("${p.diamondCharges}/${AbilityRules.MAX_STOCK}", fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = Gold)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(AbilityRules.MAX_STOCK) { i ->
                Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp))
                    .background(if (i < p.diamondCharges) Brush.horizontalGradient(listOf(Color(0xFF3E9BC8), DiamondBlue)) else Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.14f)))))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            if (full) Text("Full", fontSize = 16.sp, fontFamily = Serif, color = Cream.copy(alpha = 0.7f), modifier = Modifier.padding(vertical = 10.dp))
            else Action("+1  ·  ${t.diamondCost}", diamond = true, enabled = true, dim = diamonds < t.diamondCost, onClick = onBuy)
        }
    }
}
