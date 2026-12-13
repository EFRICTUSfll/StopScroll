package com.stopscroll.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.media.Ringtone
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Attente imposée (secondes) quand aucune pub n'est disponible. */
private const val GATE_WAIT_SECONDS = 20

@Composable
fun SettingsScreen() {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(Store.getName(ctx)) }
    var mode by remember { mutableStateOf(Store.getMode(ctx).ifBlank { Modes.FOCUS }) }
    var wakeLeftMs by remember { mutableStateOf(Store.wakeBlockRemainingMs(ctx)) }
    var dailyMin by remember { mutableStateOf(Store.dailyPauseMinutes(ctx)) }
    var dailyUsedMs by remember { mutableStateOf<Long?>(null) }
    var diagOn by remember { mutableStateOf(Store.diagEnabled(ctx)) }
    var diagLines by remember { mutableStateOf(Store.getDiag(ctx).lines().count { it.isNotBlank() }) }
    var copied by remember { mutableStateOf(false) }
    var goal by remember { mutableStateOf(Store.goalMinutes(ctx)) }
    var hour by remember { mutableStateOf(Store.reportHour(ctx)) }
    var tested by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }

    // Parcours "effort" : délai de réflexion, puis pub (ou attente si aucune pub)
    var gateKind by remember { mutableStateOf(0) }       // 0 aucun, 1 passage en pause journalière, 2 durée plus longue
    var gatePhase by remember { mutableStateOf(0) }      // 1 explication, 2 attente sans pub
    var pendingMinutes by remember { mutableStateOf(0) }
    var waitRequest by remember { mutableStateOf(0) }
    val sweep = remember { Animatable(0f) }

    // Réveil
    var alarmOn by remember { mutableStateOf(Store.alarmEnabled(ctx)) }
    var alarmH by remember { mutableStateOf(Store.alarmHour(ctx)) }
    var alarmM by remember { mutableStateOf(Store.alarmMinute(ctx)) }
    var alarmUri by remember { mutableStateOf(Store.alarmSound(ctx)) }
    var picking by remember { mutableStateOf(false) }
    var sounds by remember { mutableStateOf<List<AlarmSounds.Sound>>(emptyList()) }
    var preview by remember { mutableStateOf<Ringtone?>(null) }
    var previewKey by remember { mutableStateOf(0) }
    val alarmTitle = remember(alarmUri) { AlarmSounds.titleOf(ctx, alarmUri) }

    fun resetGate() {
        gateKind = 0
        gatePhase = 0
        waitRequest = 0
        pendingMinutes = 0
    }

    fun applyGate() {
        if (gateKind == 1) {
            Store.setMode(ctx, Modes.DAILY)
            mode = Modes.DAILY
        } else if (gateKind == 2 && pendingMinutes > 0) {
            Store.setDailyPauseMinutes(ctx, pendingMinutes)
            dailyMin = pendingMinutes
        }
        resetGate()
    }

    fun saveAlarm() {
        Store.setAlarmTime(ctx, alarmH, alarmM)
        AlarmScheduler.schedule(ctx)
    }

    fun chooseDuration(m: Int) {
        if (m == dailyMin) return
        notice = null
        if (m < dailyMin) {
            // Moins de temps libre : plus strict, donc immédiat
            Store.setDailyPauseMinutes(ctx, m)
            dailyMin = m
        } else if (gateKind == 0) {
            gateKind = 2
            gatePhase = 1
            pendingMinutes = m
        }
    }

    // État en direct : mode, blocage du réveil, temps utilisé dans la pause journalière
    LaunchedEffect(Unit) {
        while (true) {
            mode = Store.getMode(ctx).ifBlank { Modes.FOCUS }
            wakeLeftMs = Store.wakeBlockRemainingMs(ctx)
            dailyUsedMs = if (UsageStatsHelper.hasPermission(ctx)) {
                withContext(Dispatchers.Default) {
                    runCatching { DailyPause.state(ctx, 4_000L).usedMs }.getOrNull()
                }
            } else null
            delay(5000)
        }
    }

    // Sans pub disponible : compte à rebours, puis le changement est validé
    LaunchedEffect(waitRequest) {
        if (waitRequest > 0) {
            gatePhase = 2
            sweep.snapTo(0f)
            sweep.animateTo(1f, tween(GATE_WAIT_SECONDS * 1000, easing = LinearEasing))
            applyGate()
        }
    }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1500)
            copied = false
        }
    }

    // Liste des sonneries : chargée à la première ouverture
    LaunchedEffect(picking) {
        if (picking && sounds.isEmpty()) {
            sounds = withContext(Dispatchers.Default) { AlarmSounds.list(ctx) }
        }
    }

    // L'écoute d'une sonnerie s'arrête seule après 4 s
    LaunchedEffect(previewKey) {
        if (previewKey > 0) {
            delay(4000)
            runCatching { preview?.stop() }
        }
    }
    DisposableEffect(Unit) {
        onDispose { runCatching { preview?.stop() } }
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
                    resetGate()
                    notice = null
                    mode = Modes.FOCUS
                    Store.setMode(ctx, Modes.FOCUS)
                }
            )
            ModeOption(
                title = "Pause journalière",
                description = if (wakeLeftMs > 0L) {
                    "Indisponible pendant le blocage du réveil (encore ${((wakeLeftMs + 59_999L) / 60_000L)} min)."
                } else {
                    "Un temps libre de ${DailyPause.label(dailyMin)} par jour dans tes apps bloquées, cumulé sur " +
                        "toutes les apps. Ensuite, le blocage revient jusqu'au lendemain."
                },
                selected = mode == Modes.DAILY,
                onClick = {
                    if (wakeLeftMs > 0L) {
                        notice = "La pause journalière est indisponible pendant le blocage du réveil."
                    } else if (mode != Modes.DAILY && gateKind == 0) {
                        notice = null
                        gateKind = 1
                        gatePhase = 1
                    }
                }
            )
        }

        notice?.let {
            GlassCard(Modifier.fillMaxWidth()) {
                Text(it, fontSize = 13.sp, color = GlassGold)
            }
        }

        if (gateKind != 0) {
            GlassCard(Modifier.fillMaxWidth()) {
                if (gatePhase == 1) {
                    Text(
                        if (gateKind == 1) "Passer en pause journalière ?" else "Allonger ta pause journalière ?",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        if (gateKind == 1) {
                            "Tes apps bloquées seront accessibles jusqu'à ${DailyPause.label(dailyMin)} par jour, " +
                                "cumulé sur toutes les apps. Un délai de $MIN_FRICTION_SECONDS secondes s'applique avant la pub."
                        } else {
                            "Tu avais fixé cette limite pour t'aider à contrôler ton utilisation. Passer de " +
                                "${DailyPause.label(dailyMin)} à ${DailyPause.label(pendingMinutes)} se décide à tête " +
                                "reposée : un délai de $MIN_FRICTION_SECONDS secondes, puis une pub."
                        },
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
                                Ads.showRewarded(act) { earned -> if (earned) applyGate() }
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
                        onClick = { resetGate() },
                        primary = false,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        CountdownRing(progress = { sweep.value }, totalSeconds = GATE_WAIT_SECONDS)
                        Column {
                            Text("Patiente…", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Aucune pub disponible : le changement sera validé dans un instant. " +
                                    "Reste sur cet écran, ou annule.",
                                fontSize = 13.sp,
                                color = TextSoft
                            )
                            Spacer(Modifier.height(8.dp))
                            GlassButton(
                                text = "Annuler",
                                onClick = { resetGate() },
                                primary = false,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        // ----- Durée de la pause journalière -----
        GlassCard(Modifier.fillMaxWidth().staggerIn(2)) {
            Text("Durée de la pause journalière", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "Temps libre total par jour dans tes apps bloquées, toutes apps confondues. Seul le temps " +
                    "passé dans ces apps compte. Il se remet à zéro chaque jour.",
                fontSize = 12.sp,
                color = TextSoft
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Store.DAILY_PAUSE_OPTIONS.forEach { m ->
                    DurationChip(
                        label = DailyPause.label(m),
                        selected = m == dailyMin,
                        modifier = Modifier.weight(1f),
                        onClick = { chooseDuration(m) }
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                dailyUsedMs?.let { "Aujourd'hui : ${formatDuration(it)} utilisés sur ${DailyPause.label(dailyMin)}" }
                    ?: "Aujourd'hui : — (l'accès au temps d'écran est nécessaire pour le mesurer)",
                fontSize = 12.sp,
                color = TextSoft
            )
            Text(
                "Diminuer la durée est immédiat. L'allonger demande un délai et une pub.",
                fontSize = 12.sp,
                color = TextSoft
            )
        }

        // ----- Réveil -----
        GlassCard(Modifier.fillMaxWidth().staggerIn(3)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Réveil", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Sonne même si l'app est fermée. Quand tu l'arrêtes, tes apps bloquées restent " +
                            "bloquées ${Store.WAKE_BLOCK_MINUTES} minutes, et la pause journalière est indisponible.",
                        fontSize = 12.sp,
                        color = TextSoft
                    )
                }
                Spacer(Modifier.width(12.dp))
                GlassSwitch(alarmOn) {
                    alarmOn = it
                    Store.setAlarmEnabled(ctx, it)
                    AlarmScheduler.schedule(ctx)
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("Heure du réveil", fontSize = 13.sp, color = TextSoft)
            Spacer(Modifier.height(6.dp))
            Stepper(
                text = "%02d h".format(alarmH),
                onMinus = {
                    alarmH = (alarmH + 23) % 24
                    saveAlarm()
                },
                onPlus = {
                    alarmH = (alarmH + 1) % 24
                    saveAlarm()
                }
            )
            Spacer(Modifier.height(8.dp))
            Stepper(
                text = "%02d min".format(alarmM),
                onMinus = {
                    alarmM = (alarmM + 55) % 60
                    saveAlarm()
                },
                onPlus = {
                    alarmM = (alarmM + 5) % 60
                    saveAlarm()
                }
            )
            Spacer(Modifier.height(14.dp))
            Text("Sonnerie", fontSize = 13.sp, color = TextSoft)
            Text(alarmTitle, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(8.dp))
            GlassButton(
                text = if (picking) "Fermer la liste" else "Choisir la sonnerie",
                onClick = { picking = !picking },
                primary = false,
                modifier = Modifier.fillMaxWidth()
            )
            if (picking) {
                Spacer(Modifier.height(8.dp))
                if (sounds.isEmpty()) {
                    Text("Chargement…", fontSize = 13.sp, color = TextSoft)
                }
                sounds.forEach { s ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .pressable {
                                alarmUri = s.uri
                                Store.setAlarmSound(ctx, s.uri)
                                runCatching { preview?.stop() }
                                val uri = if (s.uri.isBlank()) AlarmSounds.defaultUri() else Uri.parse(s.uri)
                                preview = AlarmSounds.ringtone(ctx, uri, loop = false)
                                runCatching { preview?.play() }
                                previewKey += 1
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(s.title, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        if (s.uri == alarmUri) {
                            Text("Choisie", fontSize = 12.sp, color = GlassBlue, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "Le réveil utilise le volume « alarme » du téléphone.",
                fontSize = 12.sp,
                color = TextSoft
            )
        }

        GlassCard(Modifier.fillMaxWidth().staggerIn(4)) {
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

        GlassCard(Modifier.fillMaxWidth().staggerIn(4)) {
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

        GlassCard(Modifier.fillMaxWidth().staggerIn(5)) {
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
            GlassCard(Modifier.fillMaxWidth().staggerIn(6)) {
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
        PrivacySection(Modifier.staggerIn(7))

        // ----- Pub (bannière) -----
        if (Ads.ENABLED) BannerAd()
    }
}

@Composable
private fun DurationChip(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) GlassBlue.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.08f))
            .pressable(onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) Color.White else TextSoft,
            maxLines = 1,
            softWrap = false
        )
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
