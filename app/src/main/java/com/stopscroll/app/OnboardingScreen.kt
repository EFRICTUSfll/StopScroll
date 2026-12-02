package com.stopscroll.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable
fun OnboardingScreen(refreshKey: Int) {
    val ctx = LocalContext.current
    val hasUsage = remember(refreshKey) { UsageStatsHelper.hasPermission(ctx) }
    var projection by remember(refreshKey) { mutableStateOf<ScreenTimeProjection?>(null) }

    LaunchedEffect(hasUsage, refreshKey) {
        if (hasUsage) {
            projection = UsageStatsHelper.project(UsageStatsHelper.averageDailyHours(ctx))
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(Modifier.height(24.dp))
        Text("StopScroll", fontSize = 32.sp, fontWeight = FontWeight.Bold)

        if (!hasUsage) {
            Text("Pour calculer ton temps d'écran, autorise l'accès aux statistiques d'utilisation.")
            Button(onClick = { UsageStatsHelper.openUsageSettings(ctx) }) {
                Text("Autoriser l'accès")
            }
        } else {
            projection?.let { p ->
                Text("Ton temps d'écran moyen : %.1f h/jour".format(p.hoursPerDay), fontSize = 20.sp)
                Text("En 1 an : ${p.hoursPerYear.roundToInt()} h (${p.daysPerYear.roundToInt()} jours entiers)")
                Text(
                    "Sur 20 ans : ${p.hoursOver20Years.roundToInt()} h (${p.daysOver20Years.roundToInt()} jours, soit " +
                        "%.1f ans de ta vie)".format(p.yearsOver20Years),
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Imagine ce temps investi à apprendre un métier, un sport, " +
                        "une langue ou à lancer ton projet. C'est là que tu peux le reprendre. 💪"
                )
            }

            Spacer(Modifier.height(8.dp))
            Text("Dernière étape : dans les réglages d'accessibilité, ouvre « StopScroll » et active-le.")
            Button(onClick = { UsageStatsHelper.openAccessibilitySettings(ctx) }) {
                Text("Activer le blocage")
            }
        }
    }
}
