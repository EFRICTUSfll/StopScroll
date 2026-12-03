package com.stopscroll.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
fun SettingsScreen() {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(Store.getName(ctx)) }
    var mode by remember { mutableStateOf(Store.getMode(ctx).ifBlank { Modes.FOCUS }) }
    var diagOn by remember { mutableStateOf(Store.diagEnabled(ctx)) }
    var diagLines by remember { mutableStateOf(Store.getDiag(ctx).lines().count { it.isNotBlank() }) }
    var copied by remember { mutableStateOf(false) }
    var goal by remember { mutableStateOf(Store.goalMinutes(ctx)) }
    var hour by remember { mutableStateOf(Store.reportHour(ctx)) }
    var tested by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1500)
            copied = false
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(top = 16.dp, bottom = 130.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            "Réglages",
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp,
            modifier = Modifier.staggerIn(0)
        )

        Column(Modifier.staggerIn(1), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Mode", fontSize = 13.sp, color = TextSoft)
            ModeOption(
                emoji = "🎯",
                title = "Mode focus",
                description = "Les apps choisies sont bloquées. Les messages restent libres.",
                selected = mode == Modes.FOCUS,
                onClick = {
                    mode = Modes.FOCUS
                    Store.setMode(ctx, Modes.FOCUS)
                }
            )
            ModeOption(
                emoji = "🧘",
                title = "Mode conscient",
                description = "Aucun blocage. Rappel après 5 min sur tes apps ciblées, puis à 25 min.",
                selected = mode == Modes.CONSCIOUS,
                onClick = {
                    mode = Modes.CONSCIOUS
                    Store.setMode(ctx, Modes.CONSCIOUS)
                }
            )
        }

        GlassCard(Modifier.fillMaxWidth().staggerIn(2)) {
            Text("Ton prénom", fontSize = 13.sp, color = TextSoft)
            Spacer(Modifier.height(8.dp))
            GlassTextField(
                value = name,
                onValueChange = {
                    name = it
                    Store.setName(ctx, it)
                },
                placeholder = "Prénom"
            )
        }

        GlassCard(Modifier.fillMaxWidth().staggerIn(3)) {
            Text("Objectif quotidien", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "Chaque jour sous cet objectif prolonge ta série 🔥",
                fontSize = 12.sp,
                color = TextSoft
            )
            Spacer(Modifier.height(10.dp))
            Stepper(
                text = formatMinutes(goal) + " / jour",
                onMinus = {
                    goal = (goal - 15).coerceAtLeast(30)
                    Store.setGoalMinutes(ctx, goal)
                },
                onPlus = {
                    goal = (goal + 15).coerceAtMost(720)
                    Store.setGoalMinutes(ctx, goal)
                }
            )
        }

        GlassCard(Modifier.fillMaxWidth().staggerIn(3)) {
            Text("Bilan du soir", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "Chaque soir : ta moyenne par jour et la comparaison avec la semaine dernière.",
                fontSize = 12.sp,
                color = TextSoft
            )
            Spacer(Modifier.height(10.dp))
            Stepper(
                text = "%d h 00".format(hour),
                onMinus = {
                    hour = if (hour <= 17) 23 else hour - 1
                    Store.setReportHour(ctx, hour)
                    ReportScheduler.schedule(ctx)
                },
                onPlus = {
                    hour = if (hour >= 23) 17 else hour + 1
                    Store.setReportHour(ctx, hour)
                    ReportScheduler.schedule(ctx)
                }
            )
            Spacer(Modifier.height(10.dp))
            GlassButton(
                text = if (tested) "Envoyé ✓" else "Tester la notification",
                onClick = { tested = ReportScheduler.sendNow(ctx) },
                primary = false,
                modifier = Modifier.fillMaxWidth()
            )
        }

        GlassCard(Modifier.fillMaxWidth().staggerIn(4)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Mode diagnostic", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Si le blocage d'une app ne réagit pas bien : active, ouvre l'app " +
                            "(fil, messages, Reels/Shorts), reviens ici, copie et envoie le résultat.",
                        fontSize = 12.sp,
                        color = TextSoft
                    )
                }
                Spacer(Modifier.width(12.dp))
                GlassSwitch(diagOn) {
                    diagOn = it
                    Store.setDiagEnabled(ctx, it)
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("$diagLines ligne(s) enregistrée(s)", fontSize = 12.sp, color = TextSoft)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassButton(
                    text = "Actualiser",
                    onClick = { diagLines = Store.getDiag(ctx).lines().count { it.isNotBlank() } },
                    primary = false,
                    modifier = Modifier.weight(1f)
                )
                GlassButton(
                    text = if (copied) "Copié ✓" else "Copier",
                    onClick = {
                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("diagnostic", Store.getDiag(ctx)))
                        copied = true
                    },
                    modifier = Modifier.weight(1f)
                )
                GlassButton(
                    text = "Effacer",
                    onClick = {
                        Store.setDiag(ctx, "")
                        diagLines = 0
                    },
                    primary = false,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun Stepper(text: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassButton(text = "−", onClick = onMinus, primary = false, modifier = Modifier.width(72.dp))
        Text(
            text,
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        GlassButton(text = "+", onClick = onPlus, primary = false, modifier = Modifier.width(72.dp))
    }
}
