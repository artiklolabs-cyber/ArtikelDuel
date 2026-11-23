package com.artikelduel.missions

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.artikelduel.R
import com.artikelduel.ui.DuelColors as C

private val Gold = Color(0xFFF2B35E)
private val Cream = Color(0xFFF3E4CC)
private val Ink = Color(0xFF2A1405)
private val Serif = FontFamily.Serif
private val ClaimGreen = Color(0xFF6FCF7F)

/**
 * Missions & Tickets: Coins + Event Ticket balances in the header, the Weekend PvP card, Daily / Weekly tabs
 * with progress bars, reward badges, Claim buttons and the reset countdown.
 */
@Composable
fun MissionsScreen(ui: MissionsUiState, vm: MissionsViewModel, onBack: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Image(painterResource(R.drawable.lb_bg), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to Color.Black.copy(alpha = 0.20f), 0.22f to Color.Black.copy(alpha = 0.62f), 1f to Color(0xFF0B0807).copy(alpha = 0.88f))))

        Column(Modifier.fillMaxSize()) {
            // ── header: back, title, Coins + Event Ticket balances ──
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = C.Text) }
                Image(painterResource(R.drawable.ic_missions), null, Modifier.size(44.dp), contentScale = ContentScale.Fit)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text("Missions", fontSize = 28.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = Gold)
                    Text("Daily & Weekly rewards", fontSize = 13.sp, fontFamily = Serif, color = Gold.copy(alpha = 0.85f))
                }
                BalancePill(R.drawable.jm_coin, "${ui.wallet.coins}", 22)
                Spacer(Modifier.width(6.dp))
                BalancePill(R.drawable.ic_event_ticket, "${ui.wallet.eventTickets}", 30)
            }

            if (!ui.loaded) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = C.Amber) }
            } else {
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item("pvp") {
                        WeekendPvpCard(ui.wallet.eventTickets, ui.pvpEntryCost, ui.pvpSchedule, ui.pvpState, ui.now)
                    }
                    item("tabs") {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TabChip("Daily", ui.dailyClaimable, ui.tab == MissionType.DAILY, Modifier.weight(1f)) { vm.selectTab(MissionType.DAILY) }
                            TabChip("Weekly", ui.weeklyClaimable, ui.tab == MissionType.WEEKLY, Modifier.weight(1f)) { vm.selectTab(MissionType.WEEKLY) }
                        }
                    }
                    item("reset") {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.Schedule, null, tint = Cream.copy(alpha = 0.75f), modifier = Modifier.size(16.dp))
                            Text(
                                (if (ui.tab == MissionType.DAILY) "Daily missions reset in " else "Weekly missions reset in ") +
                                    MissionClock.countdown(ui.resetInMillis),
                                fontSize = 13.sp, fontFamily = Serif, color = Cream.copy(alpha = 0.85f),
                            )
                        }
                    }
                    items(ui.shown, key = { it.id }) { m -> MissionCard(m) { vm.claim(m.id) } }
                    item("end") { Spacer(Modifier.height(16.dp)) }
                }
            }
        }

        // claim feedback toast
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
    LaunchedEffect(ui.message) { if (ui.message != null) { kotlinx.coroutines.delay(2_400); vm.dismissMessage() } }
}

@Composable
private fun BalancePill(icon: Int, text: String, iconDp: Int) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.clip(shape).background(Color.Black.copy(alpha = 0.55f)).border(1.dp, Color(0xFF8A5A22), shape)
            .padding(start = 8.dp, end = 12.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Image(painterResource(icon), null, Modifier.size(iconDp.dp), contentScale = ContentScale.Fit)
        Text(text, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = Cream, maxLines = 1)
    }
}

@Composable
private fun TabChip(text: String, claimable: Int, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier.height(44.dp).clip(shape)
            .background(if (selected) Color(0xFF2B1A0A) else Color(0xFF211710).copy(alpha = 0.92f))
            .border(if (selected) 2.dp else 1.dp, if (selected) C.Amber else Color(0xFF5A4030), shape)
            .clickable(role = Role.Tab, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Text(text, fontSize = 17.sp, fontFamily = Serif, color = if (selected) Gold else Cream,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
        if (claimable > 0) {
            Spacer(Modifier.width(8.dp))
            Text("$claimable", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Ink,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(ClaimGreen).padding(horizontal = 7.dp, vertical = 1.dp))
        }
    }
}

@Composable
private fun MissionCard(m: MissionItem, onClaim: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    val borderColor = when { m.isClaimable -> Color(0xFFFFB02E); m.claimed -> Color(0xFF6B4A28); else -> Color(0xFFB8741F) }
    Row(
        Modifier.fillMaxWidth()
            .then(if (m.isClaimable) Modifier.drawBehind {                // ready to claim: glowing amber edge
                val r = androidx.compose.ui.geometry.CornerRadius(14.dp.toPx())
                drawRoundRect(Color(0xFFFFB02E).copy(alpha = 0.10f), cornerRadius = r, style = androidx.compose.ui.graphics.drawscope.Stroke(14.dp.toPx()))
                drawRoundRect(Color(0xFFFFB02E).copy(alpha = 0.20f), cornerRadius = r, style = androidx.compose.ui.graphics.drawscope.Stroke(6.dp.toPx()))
            } else Modifier)
            .clip(shape).background(Color.Black.copy(alpha = if (m.claimed) 0.45f else 0.62f))
            .border(if (m.isClaimable) 2.dp else 1.2.dp, borderColor, shape).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(m.title, fontSize = 17.sp, fontFamily = Serif, fontWeight = FontWeight.SemiBold, lineHeight = 21.sp,
                color = if (m.claimed) Cream.copy(alpha = 0.55f) else Cream, maxLines = 2, overflow = TextOverflow.Ellipsis)
            ProgressBar(m)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                RewardBadge(R.drawable.jm_coin, "+${m.rewardCoins}", 18, dim = m.claimed)
                if (m.rewardTickets > 0) RewardBadge(R.drawable.ic_event_ticket, "+${m.rewardTickets}", 24, dim = m.claimed)
            }
        }
        when {
            m.claimed -> Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(78.dp)) {
                Icon(Icons.Filled.CheckCircle, null, tint = ClaimGreen.copy(alpha = 0.7f), modifier = Modifier.size(26.dp))
                Text("Claimed", fontSize = 11.sp, fontFamily = Serif, color = Cream.copy(alpha = 0.6f))
            }
            m.isClaimable -> Text(
                "Claim", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Serif, color = Ink,
                modifier = Modifier.width(78.dp).clip(RoundedCornerShape(50))
                    .background(Brush.verticalGradient(listOf(Color(0xFFFFC857), Color(0xFFF59E3D), Color(0xFFD9741B))))
                    .border(1.5.dp, Color(0xFFFFE2A8), RoundedCornerShape(50))
                    .clickable(role = Role.Button, onClick = onClaim).padding(vertical = 10.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            else -> Text("${(m.fraction * 100).toInt()}%", fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = Serif,
                color = Gold.copy(alpha = 0.9f), modifier = Modifier.width(78.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

/** `current / target` bar. */
@Composable
private fun ProgressBar(m: MissionItem) {
    val frac by animateFloatAsState(m.fraction, tween(400), label = "missionBar")
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(Color.White.copy(alpha = 0.10f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(frac)
                .background(Brush.horizontalGradient(listOf(Color(0xFFD9741B), C.Amber, Color(0xFFFFC857))))
                )
        }
        Text("${"%,d".format(m.progress)} / ${"%,d".format(m.target)}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = C.Muted)
    }
}

@Composable
private fun RewardBadge(icon: Int, text: String, iconDp: Int, dim: Boolean) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.clip(shape).background(Color.White.copy(alpha = if (dim) 0.04f else 0.08f)).border(1.dp, Color(0xFF8A5A22).copy(alpha = if (dim) 0.4f else 1f), shape)
            .padding(start = 6.dp, end = 10.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Image(painterResource(icon), null, Modifier.size(iconDp.dp), contentScale = ContentScale.Fit, alpha = if (dim) 0.5f else 1f)
        Text(text, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = if (dim) Cream.copy(alpha = 0.55f) else Cream)
    }
}
