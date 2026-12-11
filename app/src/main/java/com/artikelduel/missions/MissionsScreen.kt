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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.ui.text.font.FontStyle
import com.artikelduel.pvp.PvpArenaState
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
private val PvpBlue = Color(0xFF6AA8FF)
private val Panel = Color(0xFF0B0807).copy(alpha = 0.78f)
private val GoldRim get() = Brush.verticalGradient(listOf(Color(0xFFFFC857), Color(0xFFB8631A)))

/**
 * Missions (landscape): header with Coins / Diamonds / Event Tickets, Daily + Weekly tabs on the left,
 * the Weekend PvP Arena banner, the reset countdown and compact mission rows (progress, rewards, Go / Claim).
 */
@Composable
fun MissionsScreen(ui: MissionsUiState, vm: MissionsViewModel, onBack: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Image(painterResource(R.drawable.lb_bg), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to Color.Black.copy(alpha = 0.25f), 0.3f to Color.Black.copy(alpha = 0.55f), 1f to Color(0xFF0B0807).copy(alpha = 0.80f))))

        Column(Modifier.fillMaxSize().displayCutoutPadding().padding(horizontal = 12.dp, vertical = 6.dp)) {
            // ── header ──
            Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)).border(1.6.dp, Gold, CircleShape)
                    .clickable(role = Role.Button, onClick = onBack), contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Cream, modifier = Modifier.size(24.dp))
                }
                Image(painterResource(R.drawable.ic_missions), null, Modifier.size(46.dp), contentScale = ContentScale.Fit)
                Column(Modifier.weight(1f)) {
                    Text("Missions", fontSize = 28.sp, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic, fontFamily = Serif, color = Gold, lineHeight = 30.sp)
                    Text("Daily & Weekly Rewards", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFamily = Serif, color = Gold.copy(alpha = 0.9f))
                }
                BalancePill(R.drawable.jm_coin, "${ui.wallet.coins}")
                BalancePill(R.drawable.ic_diamond, "${ui.wallet.diamonds}")
                BalancePill(R.drawable.ic_event_ticket, "${ui.wallet.eventTickets}")
            }
            Spacer(Modifier.height(6.dp))

            if (!ui.loaded) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = C.Amber) }
            } else {
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    // ── left tabs ──
                    Column(Modifier.width(96.dp).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TabButton(R.drawable.tab_daily, "Daily", ui.dailyClaimable, ui.tab == MissionType.DAILY) { vm.selectTab(MissionType.DAILY) }
                        TabButton(R.drawable.tab_weekly, "Weekly", ui.weeklyClaimable, ui.tab == MissionType.WEEKLY) { vm.selectTab(MissionType.WEEKLY) }
                    }
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PvpBanner(ui)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.Schedule, null, tint = Gold, modifier = Modifier.size(16.dp))
                            Text(
                                (if (ui.tab == MissionType.DAILY) "Daily missions reset in: " else "Weekly missions reset in: ") + MissionClock.countdown(ui.resetInMillis),
                                fontSize = 13.sp, fontFamily = Serif, fontWeight = FontWeight.SemiBold, color = Gold,
                            )
                        }
                        LazyColumn(
                            Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Panel).border(1.4.dp, GoldRim, RoundedCornerShape(14.dp)),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            items(ui.shown, key = { it.id }) { m -> MissionRow(m, onGo = onBack) { vm.claim(m.id) } }
                        }
                    }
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
private fun BalancePill(icon: Int, text: String) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.height(34.dp).clip(shape).background(Color.Black.copy(alpha = 0.6f)).border(1.2.dp, Color(0xFF8A5A22), shape).padding(start = 5.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Image(painterResource(icon), null, Modifier.size(26.dp), contentScale = ContentScale.Fit)
        Text(text, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = Cream, maxLines = 1)
    }
}

/** Vertical tab: calendar (Daily) / star (Weekly) icon, label, red dot when something can be claimed. */
@Composable
private fun TabButton(icon: Int, label: String, claimable: Int, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier.fillMaxWidth().height(54.dp).clip(shape)
            .background(if (selected) Brush.horizontalGradient(listOf(Color(0xFF3A2208), Color(0xFF1F1307))) else Brush.horizontalGradient(listOf(Color(0xFF17110C).copy(alpha = 0.92f), Color(0xFF17110C).copy(alpha = 0.92f))))
            .border(if (selected) 2.dp else 1.dp, if (selected) Color(0xFFFFC857) else Color(0xFF5A4030), shape)
            .clickable(role = Role.Tab, onClick = onClick),
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Image(painterResource(icon), null, Modifier.size(28.dp), contentScale = ContentScale.Fit)
            Text(label, fontSize = 15.sp, fontFamily = Serif, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, color = if (selected) Gold else Cream, maxLines = 1)
        }
        if (claimable > 0) Text("$claimable", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = Color.White,
            modifier = Modifier.align(Alignment.TopEnd).padding(3.dp).clip(CircleShape).background(Color(0xFFE5302B)).padding(horizontal = 5.dp, vertical = 1.dp))
    }
}

/** Weekend PvP Arena strip: ticket art, title + schedule, state tag and the (for now disabled) arena button. */
@Composable
private fun PvpBanner(ui: MissionsUiState) {
    val shape = RoundedCornerShape(14.dp)
    val tickets = ui.wallet.eventTickets
    val state = ui.pvpState
    val (tag, tint) = when (state) {
        PvpArenaState.ComingSoon -> "SOON" to PvpBlue
        is PvpArenaState.Closed -> "CLOSED" to Cream.copy(alpha = 0.75f)
        PvpArenaState.Open -> "LIVE" to ClaimGreen
    }
    val canJoin = state is PvpArenaState.Open && tickets >= ui.pvpEntryCost
    val label = when (state) {
        PvpArenaState.ComingSoon -> "Coming Soon"
        is PvpArenaState.Closed -> "Opens ${ui.pvpSchedule.describeOpening(ui.now)}"
        PvpArenaState.Open -> if (canJoin) "Open Arena" else "Need ${ui.pvpEntryCost} ticket"
    }
    Row(
        Modifier.fillMaxWidth().height(62.dp).clip(shape)
            .background(Brush.horizontalGradient(listOf(Color(0xFF241638), Color(0xFF3A1F4C), Color(0xFF1A1230))))
            .border(1.6.dp, Brush.verticalGradient(listOf(PvpBlue.copy(alpha = 0.9f), Color(0xFF4B3A8F))), shape).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Image(painterResource(R.drawable.ic_event_ticket), null, Modifier.width(60.dp), contentScale = ContentScale.Fit)
        Column(Modifier.weight(1f)) {
            Text("Weekend PvP Arena", fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = Gold, maxLines = 1)
            Text(ui.pvpSchedule.label, fontSize = 10.5.sp, fontFamily = Serif, color = Cream.copy(alpha = 0.9f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(tag, color = tint, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp,
                modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, tint, RoundedCornerShape(50)).padding(horizontal = 9.dp, vertical = 1.dp))
            Row(
                Modifier.clip(RoundedCornerShape(50))
                    .background(Brush.verticalGradient(if (canJoin) listOf(Color(0xFFFFC857), Color(0xFFD9741B)) else listOf(Color(0xFF2A2236), Color(0xFF2A2236))))
                    .border(1.2.dp, if (canJoin) Color(0xFFFFE2A8) else Color(0xFF4B3A8F), RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Image(painterResource(R.drawable.nav_pvp), null, Modifier.size(16.dp), contentScale = ContentScale.Fit, alpha = if (canJoin) 1f else 0.6f)
                Text(label, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Serif, color = if (canJoin) Ink else Cream.copy(alpha = 0.65f), maxLines = 1)
            }
        }
    }
}

private fun iconOf(kind: MissionKind): Int = when (kind) {
    MissionKind.CORRECT_ANSWERS -> R.drawable.nav_pvp
    MissionKind.COMBO -> R.drawable.lb_trophy
    MissionKind.WINS -> R.drawable.nav_map
    MissionKind.SCORE -> R.drawable.lb_combo
    MissionKind.STARS -> R.drawable.jm_star_on
    MissionKind.BATTLES -> R.drawable.nav_heroes
}

/** icon | title + progress bar + "n / target" | reward badges | Go / Claim / Claimed */
@Composable
private fun MissionRow(m: MissionItem, onGo: () -> Unit, onClaim: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    val frac by animateFloatAsState(m.fraction, tween(400), label = "missionBar")
    Row(
        Modifier.fillMaxWidth().height(52.dp)
            .then(if (m.isClaimable) Modifier.clip(shape).background(Color(0xFFFFB02E).copy(alpha = 0.10f)).border(1.4.dp, Color(0xFFFFB02E).copy(alpha = 0.8f), shape) else Modifier)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Image(painterResource(iconOf(m.kind)), null, Modifier.size(34.dp), contentScale = ContentScale.Fit, alpha = if (m.claimed) 0.5f else 1f)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(m.title, fontSize = 13.sp, fontFamily = Serif, fontWeight = FontWeight.SemiBold, color = if (m.claimed) Cream.copy(alpha = 0.55f) else Cream, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.12f))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(frac).background(Brush.horizontalGradient(listOf(Color(0xFFD9741B), C.Amber, Color(0xFFFFC857)))))
                }
                Text("${"%,d".format(m.progress.coerceAtMost(m.target))} / ${"%,d".format(m.target)}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = C.Muted, maxLines = 1)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            RewardBadge(R.drawable.jm_coin, "+${m.rewardCoins}", 20, dim = m.claimed)
            if (m.rewardTickets > 0) RewardBadge(R.drawable.ic_event_ticket, "+${m.rewardTickets}", 26, dim = m.claimed)
        }
        val btn = Modifier.width(78.dp).height(32.dp)
        when {
            m.claimed -> Row(btn, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Icon(Icons.Filled.Check, null, tint = ClaimGreen.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
                Text("Claimed", fontSize = 11.sp, fontFamily = Serif, color = Cream.copy(alpha = 0.6f))
            }
            else -> Box(
                btn.clip(RoundedCornerShape(50))
                    .background(Brush.verticalGradient(listOf(Color(0xFFFFC857), Color(0xFFF59E3D), Color(0xFFD9741B))))
                    .border(1.4.dp, Color(0xFFFFE2A8), RoundedCornerShape(50))
                    .clickable(role = Role.Button, onClick = if (m.isClaimable) onClaim else onGo),
                contentAlignment = Alignment.Center,
            ) { Text(if (m.isClaimable) "Claim" else "Go →", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Serif, color = Ink) }
        }
    }
}

@Composable
private fun RewardBadge(icon: Int, text: String, iconDp: Int, dim: Boolean) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.clip(shape).background(Color.White.copy(alpha = if (dim) 0.04f else 0.08f)).border(1.dp, Color(0xFF8A5A22).copy(alpha = if (dim) 0.4f else 1f), shape)
            .padding(start = 4.dp, end = 9.dp, top = 1.dp, bottom = 1.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Image(painterResource(icon), null, Modifier.size(iconDp.dp), contentScale = ContentScale.Fit, alpha = if (dim) 0.5f else 1f)
        Text(text, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = if (dim) Cream.copy(alpha = 0.55f) else Cream)
    }
}
