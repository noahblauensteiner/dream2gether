package app.dream2gether.android

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dream2gether.core.space.LastNight

private val Card = Color(0xFF1D2140)
private val Gold = Color(0xFFE9C46A)
private val Soft = Color(0xFFD9D6E8)

/** The morning card at the top of the home screen: last night's moments at a glance. */
@Composable
fun LastNightCard(card: LastNight, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().background(Card, RoundedCornerShape(16.dp)).padding(16.dp),
    ) {
        Text(card.title, color = Gold, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        card.moments.forEach { Text(it, color = Soft, fontSize = 17.sp, modifier = Modifier.padding(vertical = 2.dp)) }
        card.note?.let {
            if (card.moments.isNotEmpty()) Spacer(Modifier.height(6.dp))
            Text(it, color = Soft.copy(alpha = 0.7f), fontSize = 13.sp)
        }
    }
}
