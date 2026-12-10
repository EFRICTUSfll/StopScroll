package com.stopscroll.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun HomeScreen(refreshKey: Int) {
    val ctx = LocalContext.current
    val name = remember(refreshKey) { Store.getName(ctx) }
    var mode by remember(refreshKey) { mutableStateOf(Store.getMode(ctx).ifBlank { Modes.FOCUS }) }
    var consciousLeftMs by remember(refreshKey) { mutableStateOf(Store.consciousRemainingMs(ctx)) }
    val hasUsage = remember(refreshKey) { UsageStatsHelper.hasPermission(ctx) }
    val blockerOn = remember(refreshKey) { UsageStatsHelper.isAccessibilityEnabled(ctx) }
    val goalMin = remember(refreshKey) { Store.goalMinutes(ctx).coerceAtLeast(1) }
    var projection by remember(refreshKey) { mutableStateOf<ScreenTimeProjection?>(null) }
    var report by remember(refreshKey) { mutableStateOf<ScreenReport?>(null) }
    var usage by remember { mutableStateOf<UsageSnapshot?>(null) }
    val selectedApps = remember(refreshKey) { BlockCatalog.selectedApps(ctx) }
    val targetPkgs = remember(refreshKey) { BlockCatalog.load(ctx).fullPackages }

    LaunchedEffect(refreshKey) {
        while (true) {
            mode = Store.getMode(ctx).ifBlank { Modes.FOCUS }
            consciousLeftMs = Store.consciousRemainingMs(ctx)
            delay(3000)
        }
    }

    LaunchedEffect(hasUsage, refreshKey) {
        if (hasUsage) {
            val (rep, hours) = withContext(Dispatchers.Default) {
                runCatching { ScreenHistory.refresh(ctx) }
                val r = runCatching { ScreenHistory.report(ctx) }.getOrNull()
                val avgH = if (r != null) r.avgMs / 3_600_000.0
                else UsageStatsHelper.averageDailyHours(ctx)
                Pair(r, avgH)
            }
            report = rep
            projection = UsageStatsHelper.project(hours)
        }
    }

    LaunchedEffect(hasUsage, refreshKey) {
        if (hasUsage) {
            while (true) {
                val s = withContext(Dispatchers.Default) {
                    runCatching { AppUsageProvider.snapshot(ctx) }.getOrNull()
                }
                if (s != null) usage = s
                delay(5000)
            }
        }
    }

    val needsSetup = !(hasUsage && blockerOn)
    val todayMs = usage?.totalMillis ?: (report?.todayMs ?: 0L)
    val goalPct = (todayMs * 100.0 / (goalMin * 60_000L)).toFloat()

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(top = 16.dp, bottom = 130.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // ----- En-tête -----
        Row(Modifier.staggerIn(0), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (name.isBlank()) "Bonjour" else "Bonjour $name", fontSize = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
                Text(
                    if (mode == Modes.FOCUS) "Mode focus" else "Mode conscient",
                    color = TextSoft,
                    fontSize = 15.sp
                )
            }
            StatusPill(ok = !needsSetup)
        }

        // ----- Configuration -----
        AnimatedVisibility(
            visible = needsSetup,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            GlassCard(Modifier.fillMaxWidth()) {
                Text("Configuration", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(14.dp))
                GlassStep(1, "Temps d'écran", "Pour suivre tes apps en direct", hasUsage, "Autoriser") {
                    UsageStatsHelper.openUsageSettings(ctx)
                }
                Spacer(Modifier.height(14.dp))
                GlassStep(2, "Service StopScroll", "Active-le en accessibilité", blockerOn, "Activer") {
                    UsageStatsHelper.openAccessibilitySettings(ctx)
                }
            }
        }

        // ----- Objectif du jour -----
        GlassCard(Modifier.fillMaxWidth().staggerIn(1)) {
            Text("Objectif du jour", fontSize = 13.sp, color = TextSoft)
            Row(verticalAlignment = Alignment.Bottom) {
                CountUpText(
                    target = goalPct,
                    format = { "${it.roundToInt()} %" },
                    fontSize = 48.sp
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "${formatDuration(todayMs)} sur ${formatMinutes(goalMin)}",
                    fontSize = 14.sp,
                    color = TextSoft,
                    modifier = Modifier.padding(bottom = 10.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            GoalBar(goalPct / 100f)
            report?.yesterdayMs?.let { y ->
                if (y > 0 && todayMs > 0) {
                    val d = ((todayMs - y) * 100.0 / y).roundToInt()
                    Spacer(Modifier.height(10.dp))
                    Text(
                        when {
                            d < 0 -> "${-d} % de moins qu'hier à cette heure-ci du bilan"
                            d > 0 -> "$d % de plus qu'hier"
                            else -> "Comme hier"
                        }.replace(" à cette heure-ci du bilan", ""),
                        fontSize = 13.sp,
                        color = if (d <= 0) GlassMint else GlassGold
                    )
                }
            }
        }

        // ----- Tuiles du mode -----
        Row(
            Modifier
                .fillMaxWidth()
                .height(150.dp)
                .staggerIn(2),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            GlassCard(Modifier.weight(1f).fillMaxHeight()) {
                Text("Bloqué", fontSize = 13.sp, color = TextSoft)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    selectedApps.take(3).forEach { AppIcon(it.packages, it.name, 36.dp) }
                }
                Spacer(Modifier.weight(1f))
                Text(
                    if (selectedApps.size <= 1) "${selectedApps.size} app" else "${selectedApps.size} apps",
                    fontSize = 12.sp,
                    color = TextSoft
                )
            }
            if (mode == Modes.FOCUS) {
                GlassCard(Modifier.weight(1f).fillMaxHeight()) {
                    Text("Déverrouillages", fontSize = 13.sp, color = TextSoft)
                    Spacer(Modifier.weight(1f))
                    val u = usage?.unlocks ?: 0
                    Text(if (u > 0) "$u" else "—", fontSize = 38.sp, fontWeight = FontWeight.SemiBold)
                    Text("aujourd'hui", fontSize = 12.sp, color = TextSoft)
                }
            } else {
                val targetMs = usage?.perPackage?.filterKeys { it in targetPkgs }?.values?.sum() ?: 0L
                val leftMin = ((consciousLeftMs + 59_999L) / 60_000L).toInt()
                GlassCard(Modifier.weight(1f).fillMaxHeight()) {
                    Text("Apps ciblées", fontSize = 13.sp, color = TextSoft)
                    Spacer(Modifier.weight(1f))
                    Text(formatMinutes((targetMs / 60_000L).toInt()), fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
                    Text("Retour au focus dans $leftMin min", fontSize = 12.sp, color = TextSoft)
                }
            }
        }

        if (mode == Modes.FOCUS) {
            Box(Modifier.staggerIn(3)) { EmergencyTile() }
        }

        // ----- Top 5 des apps -----
        GlassCard(Modifier.fillMaxWidth().staggerIn(4)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Tes apps aujourd'hui",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                if (hasUsage) {
                    LiveDot()
                    Spacer(Modifier.width(6.dp))
                    Text("en direct", fontSize = 12.sp, color = TextSoft)
                }
            }
            Spacer(Modifier.height(4.dp))
            val snap = usage
            when {
                !hasUsage -> Text(
                    "Autorise l'accès aux statistiques pour voir tes apps les plus utilisées.",
                    fontSize = 13.sp,
                    color = TextSoft
                )
                snap == null -> Text("Chargement…", fontSize = 13.sp, color = TextSoft)
                snap.top.isEmpty() -> Text("Rien à afficher pour l'instant.", fontSize = 13.sp, color = TextSoft)
                else -> {
                    Spacer(Modifier.height(10.dp))
                    val maxMs = snap.top.first().millis
                    snap.top.forEachIndexed { i, app ->
                        if (i > 0) Spacer(Modifier.height(14.dp))
                        AppUsageRow(app, maxMs)
                    }
                }
            }
        }

        // ----- Bilan et projections -----
        projection?.let { p ->
            BilanCard(report, p.hoursPerDay, Modifier.staggerIn(5))
            Row(Modifier.staggerIn(6), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                GlassCard(Modifier.weight(1f)) {
                    Text("En 1 an", fontSize = 13.sp, color = TextSoft)
                    Text("${p.daysPerYear.roundToInt()} jours", fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                    Text("${p.hoursPerYear.roundToInt()} h", fontSize = 13.sp, color = TextSoft)
                }
                GlassCard(Modifier.weight(1f)) {
                    Text("Sur 20 ans", fontSize = 13.sp, color = TextSoft)
                    Text(
                        "%.1f ans".format(p.yearsOver20Years),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = GlassGold
                    )
                    Text("au rythme actuel", fontSize = 13.sp, color = TextSoft)
                }
            }
        }

        if (Ads.ENABLED) BannerAd(Modifier.staggerIn(7))
    }
}

@Composable
private fun GoalBar(fraction: Float) {
    val f by animateFloatAsState(
        targetValue = fraction.coerceIn(0.02f, 1f),
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow),
        label = "goal"
    )
    Box(
        Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Color.White.copy(alpha = 0.15f))
    ) {
        Box(
            Modifier
                .fillMaxWidth(f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(4.dp))
                .background(if (fraction > 1f) GlassGold else Color.White.copy(alpha = 0.9f))
        )
    }
}

@Composable
private fun AppUsageRow(app: AppUsage, maxMs: Long) {
    val frac = animateFloatAsState(
        targetValue = if (maxMs > 0) (app.millis.toFloat() / maxMs).coerceIn(0.03f, 1f) else 0.03f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow),
        label = "usageBar"
    )
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val icon = app.icon
        if (icon != null) {
            Image(
                bitmap = icon,
                contentDescription = null,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(11.dp))
            )
        } else {
            GlassCircle(40.dp) { Text(app.label.take(1).uppercase()) }
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    app.label,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Text(formatDuration(app.millis), fontSize = 14.sp, color = TextSoft)
            }
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.White.copy(alpha = 0.15f))
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(frac.value)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(3.dp))
                        .background(Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.9f), GlassLav)))
                )
            }
        }
    }
}

private const val PAUSE_SECONDS = 10

@Composable
private fun EmergencyTile() {
    val ctx = LocalContext.current
    var unlockedUntil by remember { mutableStateOf(Store.unlockUntil(ctx)) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var phase by remember { mutableStateOf(0) }
    var request by remember { mutableStateOf(0) }
    var adRewards by remember { mutableStateOf(0) }
    val sweep = remember { Animatable(0f) }

    LaunchedEffect(unlockedUntil) {
        while (System.currentTimeMillis() < unlockedUntil) {
            now = System.currentTimeMillis()
            delay(1000)
        }
        now = System.currentTimeMillis()
    }

    LaunchedEffect(request) {
        if (request > 0) {
            phase = 1
            sweep.snapTo(0f)
            sweep.animateTo(1f, tween(PAUSE_SECONDS * 1000, easing = LinearEasing))
            phase = 2
            delay(1600)
            Store.unlockFor(ctx, Store.UNLOCK_MINUTES)
            unlockedUntil = Store.unlockUntil(ctx)
            now = System.currentTimeMillis()
            phase = 0
        }
    }

    LaunchedEffect(adRewards) {
        if (adRewards > 0) {
            phase = 2
            delay(1600)
            Store.unlockFor(ctx, Store.UNLOCK_MINUTES)
            unlockedUntil = Store.unlockUntil(ctx)
            now = System.currentTimeMillis()
            phase = 0
        }
    }

    val remainingSec = ((unlockedUntil - now) / 1000).coerceAtLeast(0)
    val ui = when {
        phase == 1 -> 1
        phase == 2 -> 2
        remainingSec > 0 -> 3
        else -> 0
    }

    GlassCard(
        Modifier
            .fillMaxWidth()
            .animateContentSize(spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow))
    ) {
        AnimatedContent(
            targetState = ui,
            transitionSpec = {
                (fadeIn(tween(350)) + scaleIn(initialScale = 0.9f, animationSpec = tween(350))) togetherWith
                    fadeOut(tween(200))
            },
            label = "urgence"
        ) { state ->
            when (state) {
                1 -> Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    CountdownRing(progress = { sweep.value }, totalSeconds = PAUSE_SECONDS)
                    Column {
                        Text("Respire", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        Text("Est-ce vraiment nécessaire ?", fontSize = 13.sp, color = TextSoft)
                    }
                }
                2 -> Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    ValidatedBadge()
                    Column {
                        Text("Validé", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Text("Blocage suspendu pendant ${Store.UNLOCK_MINUTES} min.", fontSize = 13.sp, color = TextSoft)
                    }
                }
                3 -> Column(Modifier.fillMaxWidth()) {
                    Text("Blocage suspendu", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "%d:%02d".format(remainingSec / 60, remainingSec % 60),
                        fontSize = 52.sp,
                        fontWeight = FontWeight.Light,
                        color = GlassMint,
                        letterSpacing = (-1).sp
                    )
                    Spacer(Modifier.height(10.dp))
                    GlassButton(
                        text = "Réactiver le blocage",
                        onClick = {
                            Store.relock(ctx)
                            unlockedUntil = 0L
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                else -> Column(Modifier.fillMaxWidth()) {
                    Text("Pause", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Suspends le blocage ${Store.UNLOCK_MINUTES} min après une courte pub " +
                            "(ou $PAUSE_SECONDS secondes d'attente).",
                        fontSize = 13.sp,
                        color = TextSoft
                    )
                    Spacer(Modifier.height(14.dp))
                    GlassButton(
                        text = "Faire une pause",
                        onClick = {
                            val act = ctx.findActivity()
                            if (act != null && Ads.rewardedReady()) {
                                Ads.showRewarded(act) { earned -> if (earned) adRewards += 1 }
                            } else {
                                Ads.loadRewarded(ctx)
                                request += 1
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

/** Bilan : moyenne 7 jours, comparaison avec la semaine dernière, objectif. */
@Composable
private fun BilanCard(report: ScreenReport?, fallbackHours: Double, modifier: Modifier = Modifier) {
    val hours = if (report != null) report.avgMs / 3_600_000.0 else fallbackHours
    GlassCard(modifier.fillMaxWidth()) {
        Text("Moyenne sur 7 jours", fontSize = 13.sp, color = TextSoft)
        Row(verticalAlignment = Alignment.Bottom) {
            CountUpText(
                target = hours.toFloat(),
                format = { "%.1f".format(it) },
                fontSize = 48.sp
            )
            Text(" h / jour", fontSize = 16.sp, color = TextSoft, modifier = Modifier.padding(bottom = 9.dp))
        }
        if (report != null) {
            val pct = report.changePct
            Spacer(Modifier.height(4.dp))
            when {
                pct == null -> Text(
                    "Comparaison avec la semaine dernière dès qu'il y aura assez de données.",
                    fontSize = 13.sp, color = TextSoft
                )
                pct < 0 -> Text("${-pct} % de moins que la semaine dernière", fontSize = 14.sp, color = GlassMint)
                pct > 0 -> Text("$pct % de plus que la semaine dernière", fontSize = 14.sp, color = GlassGold)
                else -> Text("Stable par rapport à la semaine dernière", fontSize = 14.sp, color = TextSoft)
            }
            if (report.streak > 1) {
                Spacer(Modifier.height(6.dp))
                Text("${report.streak} jours d'affilée sous ton objectif", fontSize = 12.sp, color = TextSoft)
            }
        }
    }
}
