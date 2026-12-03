package com.stopscroll.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun HomeScreen(refreshKey: Int) {
    val ctx = LocalContext.current
    val name = remember(refreshKey) { Store.getName(ctx) }
    val hasUsage = remember(refreshKey) { UsageStatsHelper.hasPermission(ctx) }
    val blockerOn = remember(refreshKey) { UsageStatsHelper.isAccessibilityEnabled(ctx) }
    val todayBlocks = remember(refreshKey) { BlockStats.today(ctx) }
    val totalBlocks = remember(refreshKey) { BlockStats.total(ctx) }
    val week = remember(refreshKey) { BlockStats.lastDays(ctx) }
    val hourValue = remember(refreshKey) { Store.getHourValue(ctx) }
    var projection by remember(refreshKey) { mutableStateOf<ScreenTimeProjection?>(null) }

    LaunchedEffect(hasUsage, refreshKey) {
        if (hasUsage) {
            projection = UsageStatsHelper.project(UsageStatsHelper.averageDailyHours(ctx))
        }
    }

    val todayMin = todayBlocks * BlockStats.MINUTES_PER_BLOCK
    val totalMin = totalBlocks * BlockStats.MINUTES_PER_BLOCK
    fun euros(min: Int): String = "%.0f €".format(min / 60f * hourValue)

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 24.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Salut $name 👋", fontSize = 30.sp, fontWeight = FontWeight.Black)
        Text("Chaque scroll évité, c'est du temps pour ton projet.", color = Muted, fontSize = 15.sp)

        // ----- Configuration / protection -----
        if (hasUsage && blockerOn) {
            AppCard {
                Text("🛡️ Protection active", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Accent2)
                Spacer(Modifier.height(4.dp))
                Text("Reels, TikTok bloqués. Messages Instagram libres.", color = Muted, fontSize = 13.sp)
            }
        } else {
            AppCard {
                Text("Configuration", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(14.dp))
                StepRow(1, "Temps d'écran", "Pour calculer ta moyenne", hasUsage, "Autoriser") {
                    UsageStatsHelper.openUsageSettings(ctx)
                }
                Spacer(Modifier.height(14.dp))
                StepRow(2, "Blocage", "Active StopScroll en accessibilité", blockerOn, "Activer") {
                    UsageStatsHelper.openAccessibilitySettings(ctx)
                }
            }
        }

        // ----- Urgence -----
        EmergencyCard()

        // ----- Dashboard -----
        Text("Ton dashboard", fontSize = 22.sp, fontWeight = FontWeight.Bold)

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AppCard(Modifier.weight(1f)) {
                Text("Temps gagné aujourd'hui", color = Muted, fontSize = 13.sp)
                Text(formatMinutes(todayMin), fontSize = 26.sp, fontWeight = FontWeight.Black, color = Accent2)
            }
            AppCard(Modifier.weight(1f)) {
                Text("Valeur aujourd'hui", color = Muted, fontSize = 13.sp)
                Text(euros(todayMin), fontSize = 26.sp, fontWeight = FontWeight.Black, color = Accent)
            }
        }

        AppCard {
            Text("Depuis le début", color = Muted, fontSize = 13.sp)
            Spacer(Modifier.height(4.dp))
            Text(
                "${formatMinutes(totalMin)}  •  ${euros(totalMin)}",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
            Text("$totalBlocks blocages", color = Muted, fontSize = 13.sp)
            Spacer(Modifier.height(16.dp))
            WeekChart(week)
            Spacer(Modifier.height(8.dp))
            Text(
                "Estimation : 1 blocage = ${BlockStats.MINUTES_PER_BLOCK} min gagnées. " +
                    "La valeur utilise ton tarif horaire (réglages).",
                color = Muted,
                fontSize = 11.sp
            )
        }

        // ----- Temps d'écran & projection -----
        projection?.let { p ->
            AppCard {
                Text("Ton temps d'écran moyen", color = Muted)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        "%.1f".format(p.hoursPerDay),
                        fontSize = 56.sp,
                        fontWeight = FontWeight.Black,
                        color = Accent2
                    )
                    Text(
                        " h / jour",
                        fontSize = 18.sp,
                        color = Muted,
                        modifier = Modifier.padding(bottom = 10.dp)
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
                    Text(
                        "%.1f ans".format(p.yearsOver20Years),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = Accent
                    )
                    Text("${p.daysOver20Years.roundToInt()} jours", color = Muted, fontSize = 13.sp)
                }
            }
            AppCard {
                Text(
                    "Imagine ce temps investi à lancer ton projet, apprendre un métier ou " +
                        "construire ton business. C'est là que tu peux le reprendre. 💪",
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun WeekChart(values: List<Int>) {
    val maxV = (values.maxOrNull() ?: 0).coerceAtLeast(1)
    val today = java.time.LocalDate.now()
    Row(
        Modifier
            .fillMaxWidth()
            .height(110.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        values.forEachIndexed { i, v ->
            val day = today.minusDays((values.size - 1 - i).toLong())
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$v", fontSize = 11.sp, color = Muted)
                Box(
                    Modifier
                        .width(26.dp)
                        .height((70 * v / maxV).coerceAtLeast(4).dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (i == values.lastIndex) Accent2 else Accent)
                )
                Text(
                    day.dayOfWeek
                        .getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.FRENCH)
                        .take(3),
                    fontSize = 11.sp,
                    color = Muted
                )
            }
        }
    }
}

/**
 * Déblocage d'urgence.
 * Pour l'instant la "pub" est simulée (attente de 5 s puis ✓ validé).
 * C'est ici qu'on branchera une vraie pub récompensée AdMob plus tard.
 */
@Composable
private fun EmergencyCard() {
    val ctx = LocalContext.current
    var unlockedUntil by remember { mutableStateOf(Store.unlockUntil(ctx)) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var phase by remember { mutableStateOf(0) }       // 0 normal, 1 attente pub, 2 validé
    var countdown by remember { mutableStateOf(5) }
    var request by remember { mutableStateOf(0) }

    // Met à jour le compte à rebours du déblocage
    LaunchedEffect(unlockedUntil) {
        while (System.currentTimeMillis() < unlockedUntil) {
            now = System.currentTimeMillis()
            delay(1000)
        }
        now = System.currentTimeMillis()
    }

    // Séquence : 5 s d'attente → ✓ validé → déblocage
    LaunchedEffect(request) {
        if (request > 0) {
            phase = 1
            countdown = 5
            while (countdown > 0) {
                delay(1000)
                countdown -= 1
            }
            phase = 2
            delay(1500)
            Store.unlockFor(ctx, Store.UNLOCK_MINUTES)
            unlockedUntil = Store.unlockUntil(ctx)
            now = System.currentTimeMillis()
            phase = 0
        }
    }

    val remainingSec = ((unlockedUntil - now) / 1000).coerceAtLeast(0)
    val unlocked = remainingSec > 0

    AppCard {
        when {
            phase == 1 -> {
                Text("📺 Publicité en cours…", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(color = Accent, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.width(12.dp))
                    Text("Encore ${countdown}s", color = Muted)
                }
            }
            phase == 2 -> {
                Text("✓ Validé", fontSize = 30.sp, fontWeight = FontWeight.Black, color = Accent2)
                Text("Blocage suspendu pour ${Store.UNLOCK_MINUTES} min", color = Muted)
            }
            unlocked -> {
                Text("🔓 Blocage suspendu", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(
                    "%d:%02d".format(remainingSec / 60, remainingSec % 60),
                    fontSize = 40.sp,
                    fontWeight = FontWeight.Black,
                    color = Accent2
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        Store.relock(ctx)
                        unlockedUntil = 0L
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Accent)
                ) { Text("Réactiver le blocage maintenant") }
            }
            else -> {
                Text("Urgence ?", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Regarde une pub pour suspendre le blocage ${Store.UNLOCK_MINUTES} min.",
                    color = Muted,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { request += 1 },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Accent)
                ) { Text("🚨 Débloquer en cas d'urgence") }
            }
        }
    }
}
