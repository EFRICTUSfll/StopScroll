package com.stopscroll.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val Bg = Color(0xFF0E0F1A)
private val CardBg = Color(0xFF1A1C2E)
private val Accent = Color(0xFF7C5CFF)
private val Accent2 = Color(0xFF2EE6B8)
private val Muted = Color(0xFF9AA0B5)

@Composable
fun StopScrollTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            background = Bg,
            surface = CardBg,
            onBackground = Color.White,
            onSurface = Color.White
        ),
        content = content
    )
}

@Composable
fun OnboardingScreen(refreshKey: Int) {
    val ctx = LocalContext.current
    val hasUsage = remember(refreshKey) { UsageStatsHelper.hasPermission(ctx) }
    val blockerOn = remember(refreshKey) { UsageStatsHelper.isAccessibilityEnabled(ctx) }
    val todayBlocks = remember(refreshKey) { BlockStats.today(ctx) }
    val totalBlocks = remember(refreshKey) { BlockStats.total(ctx) }
    var projection by remember(refreshKey) { mutableStateOf<ScreenTimeProjection?>(null) }

    LaunchedEffect(hasUsage, refreshKey) {
        if (hasUsage) {
            projection = UsageStatsHelper.project(UsageStatsHelper.averageDailyHours(ctx))
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF1A1440), Bg)))
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 48.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("StopScroll", fontSize = 34.sp, fontWeight = FontWeight.Black)
            Text("Reprends le contrôle de ton temps.", color = Muted, fontSize = 16.sp)

            // ----- Protection active -----
            if (hasUsage && blockerOn) {
                AppCard {
                    Text("🛡️ Protection active", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Accent2)
                    Spacer(Modifier.height(6.dp))
                    Text("Aujourd'hui : $todayBlocks blocage(s)  •  Total : $totalBlocks", color = Muted)
                }
            } else {
                // ----- Étapes de configuration -----
                AppCard {
                    Text("Configuration", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(14.dp))
                    StepRow(
                        number = 1,
                        title = "Temps d'écran",
                        subtitle = "Pour calculer ta moyenne",
                        done = hasUsage,
                        buttonText = "Autoriser"
                    ) { UsageStatsHelper.openUsageSettings(ctx) }
                    Spacer(Modifier.height(14.dp))
                    StepRow(
                        number = 2,
                        title = "Blocage",
                        subtitle = "Active StopScroll en accessibilité",
                        done = blockerOn,
                        buttonText = "Activer"
                    ) { UsageStatsHelper.openAccessibilitySettings(ctx) }
                }
            }

            // ----- Temps d'écran -----
            projection?.let { p ->
                AppCard {
                    Text("Ton temps d'écran moyen", color = Muted)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            "%.1f".format(p.hoursPerDay),
                            fontSize = 64.sp,
                            fontWeight = FontWeight.Black,
                            color = Accent2
                        )
                        Text(
                            " h / jour",
                            fontSize = 20.sp,
                            color = Muted,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AppCard(Modifier.weight(1f)) {
                        Text("En 1 an", color = Muted, fontSize = 13.sp)
                        Text("${p.daysPerYear.roundToInt()} jours", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Text("${p.hoursPerYear.roundToInt()} h", color = Muted, fontSize = 13.sp)
                    }
                    AppCard(Modifier.weight(1f)) {
                        Text("Sur 20 ans", color = Muted, fontSize = 13.sp)
                        Text("%.1f ans".format(p.yearsOver20Years), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Accent)
                        Text("${p.daysOver20Years.roundToInt()} jours", color = Muted, fontSize = 13.sp)
                    }
                }

                AppCard {
                    Text(
                        "Imagine ce temps investi à apprendre un métier, une langue, un sport " +
                            "ou à lancer ton projet. C'est là que tu peux le reprendre. 💪",
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun AppCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(CardBg)
            .padding(20.dp),
        content = content
    )
}

@Composable
private fun StepRow(
    number: Int,
    title: String,
    subtitle: String,
    done: Boolean,
    buttonText: String,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(if (done) Accent2 else Color(0x33FFFFFF)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                if (done) "✓" else number.toString(),
                color = if (done) Bg else Color.White,
                fontWeight = FontWeight.Bold
            )
        }
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Text(subtitle, color = Muted, fontSize = 13.sp)
        }
        if (!done) {
            Button(
                onClick = onClick,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Accent)
            ) { Text(buttonText) }
        }
    }
}
