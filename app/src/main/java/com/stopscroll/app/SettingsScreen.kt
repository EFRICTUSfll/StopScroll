package com.stopscroll.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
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

/** Attente imposée (secondes) si aucune pub n'est disponible pour quitter le mode focus. */
private const val MODE_WAIT_SECONDS = 20

@Composable
fun SettingsScreen() {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(Store.getName(ctx)) }
    var mode by remember { mutableStateOf(Store.getMode(ctx).ifBlank { Modes.FOCUS }) }
    var consciousLeftMs by remember { mutableStateOf(Store.consciousRemainingMs(ctx)) }
    var diagOn by remember { mutableStateOf(Store.diagEnabled(ctx)) }
    var diagLines by remember { mutableStateOf(Store.getDiag(ctx).lines().count { it.isNotBlank() }) }
    var copied by remember { mutableStateOf(false) }
    var goal by remember { mutableStateOf(Store.goalMinutes(ctx)) }
    var hour by remember { mutableStateOf(Store.reportHour(ctx)) }
    var tested by remember { mutableStateOf(false) }
    var gate by remember { mutableStateOf(0) }          // 0 rien, 1 explication, 2 attente
    var waitRequest by remember { mutableStateOf(0) }
    val sweep = remember { Animatable(0f) }

    fun finishSwitch() {
        Store.setMode(ctx, Modes.CONSCIOUS)   // démarre les 15 minutes
        mode = Modes.CONSCIOUS
        consciousLeftMs = Store.consciousRemainingMs(ctx)
        gate = 0
    }

    // Le mode conscient s'arrête tout seul après 15 min : on suit l'état en direct
    LaunchedEffect(Unit) {
        while (true) {
            mode = Store.getMode(ctx).ifBlank { Modes.FOCUS }
            consciousLeftMs = Store.consciousRemainingMs(ctx)
            delay(2000)
        }
    }

    // Sans pub disponible : compte à rebours, puis le changement est validé
    LaunchedEffect(waitRequest) {
        if (waitRequest > 0) {
            gate = 2
            sweep.snapTo(0f)
            sweep.animateTo(1f, tween(MODE_WAIT_SECONDS * 1000, easing = LinearEasing))
            finishSwitch()
        }
    }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1500)
            copied = false
        }
    }

    val consciousDescription =
        if (mode == Modes.CONSCIOUS && consciousLeftMs > 0L) {
            val left = ((consciousLeftMs + 59_999L) / 60_000L).toInt()
            "Aucun blocage. Retour automatique au focus dans $left min. Rappels à 5 et 10 min."
        } else {
            "Aucun blocage pendant ${Store.CONSCIOUS_MINUTES} min (après une pub), puis retour automatique au " +
                "focus. Rappels à 5 et 10 min."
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
                title = "Mode focus",
                description = "Les apps choisies sont bloquées. Les messages restent libres.",
                selected = mode == Modes.FOCUS,
                onClick = {
                    gate = 0
                    waitRequest = 0
                    mode = Modes.FOCUS
                    Store.setMode(ctx, Modes.FOCUS)
                }
            )
            ModeOption(
                title = "Mode conscient",
                description = consciousDescription,
                selected = mode == Modes.CONSCIOUS,
                onClick = {
                    // Quitter le focus demande un effort : une pub après un délai de réflexion
                    if (mode != Modes.CONSCIOUS && gate == 0) gate = 1
                }
            )
        }

        if (gate != 0) {
            GlassCard(Modifier.fillMaxWidth()) {
                if (gate == 1) {
                    Text("Désactiver le blocage ?", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Le mode conscient dure ${Store.CONSCIOUS_MINUTES} minutes, puis le focus revient " +
                            "tout seul (et bloque l'app où tu es si elle est choisie). " +
                            "Un délai de $MIN_FRICTION_SECONDS secondes s'applique avant la pub.",
                        fontSize = 13.sp,
                        color = TextSoft
                    )
                    Spacer(Modifier.height(14.dp))
                    ReflectButton(
                        text = "Regarder la pub",
                        seconds = MIN_FRICTION_SECONDS,
                        onClick = {
                            val act = ctx.findActivity()
                            if (act != null && Ads.rewardedReady()) {
                                Ads.showRewarded(act) { earned -> if (earned) finishSwitch() }
                            } else {
                                Ads.loadRewarded(ctx)   // pour la prochaine fois
                                waitRequest += 1        // sinon : attente supplémentaire
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    GlassButton(
                        text = "Annuler",
                        onClick = { gate = 0 },
                        primary = false,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        CountdownRing(progress = { sweep.value }, totalSeconds = MODE_WAIT_SECONDS)
                        Column {
                            Text("Patiente…", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Aucune pub disponible : le blocage se désactive dans un instant. " +
                                    "Reste sur cet écran, ou reviens au focus.",
                                fontSize = 13.sp,
                                color = TextSoft
                            )
                        }
                    }
                }
            }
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
                "Temps d'écran maximum que tu vises par jour. Ton bilan du soir s'appuie dessus.",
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
                "Chaque soir : ton temps d'écran du jour, où tu en es par rapport à ton objectif, " +
                    "et la comparaison avec hier.",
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
                text = if (tested) "Envoyé" else "Tester la notification",
                onClick = { tested = ReportScheduler.sendNow(ctx) },
                primary = false,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // ----- Diagnostic : uniquement dans les versions de développement -----
        if (BuildConfig.DEBUG) {
            GlassCard(Modifier.fillMaxWidth().staggerIn(4)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Mode diagnostic (développement)", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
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
                        text = if (copied) "Copié" else "Copier",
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

        // ----- Confidentialité et légal -----
        PrivacySection(Modifier.staggerIn(5))

        // ----- Pub (bannière) -----
        if (Ads.ENABLED) BannerAd()
    }
}

@Composable
internal fun Stepper(text: String, onMinus: () -> Unit, onPlus: () -> Unit) {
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
