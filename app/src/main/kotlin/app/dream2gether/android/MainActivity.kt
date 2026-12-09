package app.dream2gether.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dream2gether.core.model.Category

/** Placeholder home screen. Recording arrives in B-103, the space folder in B-102. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { Home() }
    }
}

/** Dark and dim: this app is used in bed with the lights off. */
private val Night = darkColorScheme(
    background = Color(0xFF0E1020),
    surface = Color(0xFF15182B),
    primary = Color(0xFFE9C46A),
    onPrimary = Color(0xFF1B1B1F),
    onBackground = Color(0xFFD9D6E8),
)

@Composable
fun Home() {
    MaterialTheme(colorScheme = Night) {
        Column(
            modifier = Modifier.fillMaxSize().background(Night.background).padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("🌙", fontSize = 64.sp)
            Spacer(Modifier.height(16.dp))
            Text("dream2gether", style = MaterialTheme.typography.headlineMedium, color = Night.onBackground)
            Spacer(Modifier.height(8.dp))
            Text(
                "What was your favourite moment today?",
                style = MaterialTheme.typography.bodyLarge,
                color = Night.onBackground.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(32.dp))
            Button(onClick = {}, enabled = false) { Text("Record (coming soon)") }
            Spacer(Modifier.height(24.dp))
            Text(
                Category.entries.joinToString(" ") { it.emoji },
                color = Night.onBackground.copy(alpha = 0.5f),
            )
        }
    }
}

@Preview
@Composable
private fun HomePreview() = Home()
