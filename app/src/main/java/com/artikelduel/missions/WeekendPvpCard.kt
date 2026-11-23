package com.artikelduel.missions

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.artikelduel.R
import com.artikelduel.pvp.PvpArenaState
import com.artikelduel.pvp.PvpSchedule

private val Gold = Color(0xFFF2B35E)
private val Cream = Color(0xFFF3E4CC)
private val PvpBlue = Color(0xFF6AA8FF)

/**
 * Weekend PvP entry (placeholder UI): Event Ticket balance, schedule note and a "Coming Soon" arena button.
 * Driven only by [PvpArenaState] / [PvpSchedule], so a real backend changes the state, not this card.
 * [onJoin] stays null until the PvP step wires matchmaking.
 */
@Composable
fun WeekendPvpCard(
    tickets: Int,
    entryCost: Int,
    schedule: PvpSchedule,
    state: PvpArenaState,
    now: Long,
    modifier: Modifier = Modifier,
    onJoin: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(16.dp)
    val canJoin = state is PvpArenaState.Open && tickets >= entryCost && onJoin != null
    Column(
        modifier.clip(shape).background(Brush.horizontalGradient(listOf(Color(0xFF1E1530).copy(alpha = 0.92f), Color(0xFF14101C).copy(alpha = 0.92f))))
            .border(1.5.dp, Brush.verticalGradient(listOf(PvpBlue.copy(alpha = 0.9f), Color(0xFF4B3A8F))), shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Image(painterResource(R.drawable.ic_event_ticket), null, Modifier.width(74.dp), contentScale = ContentScale.Fit)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Weekend PvP Arena", fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, color = Gold, maxLines = 1)
                Text(schedule.label, fontSize = 12.sp, fontFamily = FontFamily.Serif, color = Cream.copy(alpha = 0.9f), lineHeight = 15.sp)
            }
            StateTag(state)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Text("EVENT TICKETS", fontSize = 10.sp, letterSpacing = 1.sp, fontWeight = FontWeight.SemiBold, color = Cream.copy(alpha = 0.7f))
                Text("$tickets  ·  entry costs $entryCost", fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, color = Cream)
            }
            val label = when (state) {
                PvpArenaState.ComingSoon -> "Coming Soon"
                is PvpArenaState.Closed -> "Opens ${schedule.describeOpening(now)}"
                PvpArenaState.Open -> if (tickets >= entryCost) "Join Arena" else "Need $entryCost ticket"
            }
            Text(
                label, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Serif,
                color = if (canJoin) Color(0xFF1A0F00) else Cream.copy(alpha = 0.6f),
                modifier = Modifier.clip(RoundedCornerShape(50))
                    .background(if (canJoin) Brush.verticalGradient(listOf(Color(0xFFFFC857), Color(0xFFD9741B))) else Brush.verticalGradient(listOf(Color(0xFF2A2236), Color(0xFF2A2236))))
                    .border(1.dp, if (canJoin) Color(0xFFFFE2A8) else Color(0xFF4B3A8F), RoundedCornerShape(50))
                    .then(if (canJoin) Modifier.clickable { onJoin?.invoke() } else Modifier)
                    .padding(horizontal = 16.dp, vertical = 9.dp),
            )
        }
    }
}

@Composable
private fun StateTag(state: PvpArenaState) {
    val (text, tint) = when (state) {
        PvpArenaState.ComingSoon -> "SOON" to PvpBlue
        is PvpArenaState.Closed -> "CLOSED" to Cream.copy(alpha = 0.7f)
        PvpArenaState.Open -> "LIVE" to Color(0xFF6FCF7F)
    }
    Text(text, color = tint, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp,
        modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, tint.copy(alpha = 0.8f), RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 3.dp))
}
