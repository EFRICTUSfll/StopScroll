package com.stopscroll.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.ui.text.style.TextAlign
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
    val mode = remember(refreshKey) { Store.getMode(ctx).ifBlank { Modes.FOCUS } }
    val hasUsage = remember(refreshKey) { UsageStatsHelper.hasPermission(ctx) }
    val blockerOn = remember(refreshKey) { UsageStatsHelper.isAccessibilityEnabled(ctx) }
    val todayBlocks = remember(refreshKey) { BlockStats.today(ctx) }
    val totalBlocks = remember(refreshKey) { BlockStats.total(ctx) }
    val week = remember(refreshKey) { BlockStats.lastDays(ctx) }
    var projection by remember(refreshKey) { mutableStateOf<ScreenTimeProjection?>(null) }
    var usage by remember { mutableStateOf<UsageSnapshot?>(null) }

    LaunchedEffect(hasUsage, refreshKey) {
        if (hasUsage) {
            projection = UsageStatsHelper.project(UsageStatsHelper.averageDailyHours(ctx))
        }
    }

    // Temps d'écran par app : rafraîchi toutes les 5 secondes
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
    val showFocusStats = mode == Modes.FOCUS || totalBlocks > 0
    val todayMin = todayBlocks * BlockStats.MINUTES_PER_BLOCK
    val totalMin = totalBlocks * BlockStats.MINUTES_PER_BLOCK
    val weekMin = week.sum() * BlockStats.MINUTES_PER_BLOCK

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
                Text("Salut $name", fontSize = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
                Text(
                    if (mode == Modes.FOCUS) "Mode focus : tout ce qui t'aspire est bloqué."
                    else "Mode conscient : tu restes maître de ton temps.",
                    color = TextSoft,
                    fontSize = 15.sp
                )
            }
            StatusPill(ok = !needsSetup)
        }

        // ----- Configuration (disparaît quand tout est actif) -----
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

        // ----- Tuiles du mode -----
        Row(
            Modifier
                .fillMaxWidth()
                .height(176.dp)
                .staggerIn(1),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (mode == Modes.FOCUS) {
                GlassCard(Modifier.weight(1f).fillMaxHeight()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ProtectionDot("🎬", blocked = true)
                        ProtectionDot("🎵", blocked = true)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ProtectionDot("👻", blocked = BlockerService.BLOCK_SNAP_SPOTLIGHT)
                        ProtectionDot("💬", blocked = false)
                    }
                    Spacer(Modifier.weight(1f))
                    Text("Bleu = bloqué", fontSize = 11.sp, color = TextSoft)
                }
                GlassCard(Modifier.weight(1f).fillMaxHeight()) {
                    Text("Temps gagné aujourd'hui", fontSize = 13.sp, color = TextSoft)
                    Spacer(Modifier.weight(1f))
                    CountUpText(
                        target = todayMin.toFloat(),
                        format = { formatMinutes(it.roundToInt()) },
                        fontSize = 38.sp
                    )
                    Text("$todayBlocks blocage(s)", fontSize = 12.sp, color = TextSoft)
                }
            } else {
                val tiktokMs = usage?.perPackage
                    ?.filterKeys { it in BlockerService.TIKTOK_PACKAGES }
                    ?.values?.sum() ?: 0L
                GlassCard(Modifier.weight(1f).fillMaxHeight()) {
                    GlassCircle(48.dp, intensity = 1.4f) { Text("🧘", fontSize = 22.sp) }
                    Spacer(Modifier.weight(1f))
                    Text("Mode conscient", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text("Rappel à 5 min, puis à 25 min sur TikTok", fontSize = 12.sp, color = TextSoft)
                }
                GlassCard(Modifier.weight(1f).fillMaxHeight()) {
                    Text("TikTok aujourd'hui", fontSize = 13.sp, color = TextSoft)
                    Spacer(Modifier.weight(1f))
                    CountUpText(
                        target = (tiktokMs / 60_000L).toFloat(),
                        format = { formatMinutes(it.roundToInt()) },
                        fontSize = 38.sp
                    )
                    Text(if (hasUsage) "en direct" else "accès requis", fontSize = 12.sp, color = TextSoft)
                }
            }
        }

        // ----- Urgence (mode focus uniquement) -----
        if (mode == Modes.FOCUS) {
            Box(Modifier.staggerIn(2)) { EmergencyTile() }
        }

        // ----- Top 5 des apps, en direct -----
        GlassCard(Modifier.fillMaxWidth().staggerIn(3)) {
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
                    "Autorise l'accès aux statistiques pour voir tes 5 apps les plus utilisées.",
                    fontSize = 13.sp,
                    color = TextSoft
                )
                snap == null -> Text("Chargement…", fontSize = 13.sp, color = TextSoft)
                snap.top.isEmpty() -> Text("Rien à afficher pour l'instant.", fontSize = 13.sp, color = TextSoft)
                else -> {
                    Text(
                        "Total sur tes apps : ${formatDuration(snap.totalMillis)}",
                        fontSize = 13.sp,
                        color = TextSoft
                    )
                    Spacer(Modifier.height(14.dp))
                    val maxMs = snap.top.first().millis
                    snap.top.forEachIndexed { i, app ->
                        if (i > 0) Spacer(Modifier.height(14.dp))
                        AppUsageRow(app, maxMs)
                    }
                }
            }
        }

        // ----- Semaine + jauges (blocages du mode focus) -----
        if (showFocusStats) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(230.dp)
                    .staggerIn(4),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                GlassCard(Modifier.weight(1f).fillMaxHeight()) {
                    Text("7 derniers jours", fontSize = 13.sp, color = TextSoft)
                    CountUpText(
                        target = weekMin.toFloat(),
                        format = { formatMinutes(it.roundToInt()) },
                        fontSize = 28.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    WeekBars(week, Modifier.weight(1f))
                }
                GaugeColumn(todayMin / 60f, "⏱️", "Jour")
                GaugeColumn(weekMin / 420f, "📅", "Semaine")
            }

            GlassCard(Modifier.fillMaxWidth().staggerIn(5)) {
                Text("Temps gagné depuis le début", fontSize = 13.sp, color = TextSoft)
                CountUpText(
                    target = totalMin.toFloat(),
                    format = { formatMinutes(it.roundToInt()) },
                    fontSize = 40.sp
                )
                Text("$totalBlocks blocages au total", fontSize = 12.sp, color = TextSoft)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Estimation : 1 blocage = ${BlockStats.MINUTES_PER_BLOCK} min gagnées.",
                    fontSize = 11.sp,
                    color = TextSoft
                )
            }
        }

        // ----- Projections -----
        projection?.let { p ->
            GlassCard(Modifier.fillMaxWidth().staggerIn(6)) {
                Text("Ton temps d'écran moyen", fontSize = 13.sp, color = TextSoft)
                Row(verticalAlignment = Alignment.Bottom) {
                    CountUpText(
                        target = p.hoursPerDay.toFloat(),
                        format = { "%.1f".format(it) },
                        fontSize = 56.sp
                    )
                    Text(
                        " h / jour",
                        fontSize = 18.sp,
                        color = TextSoft,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                }
            }
            Row(Modifier.staggerIn(7), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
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
                    Text("${p.daysOver20Years.roundToInt()} jours", fontSize = 13.sp, color = TextSoft)
                }
            }
            GlassCard(Modifier.fillMaxWidth().staggerIn(8)) {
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
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
            )
        } else {
            GlassCircle(42.dp) { Text("📱") }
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
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.White.copy(alpha = 0.18f))
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(frac.value)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(3.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color.White.copy(alpha = 0.95f), GlassLav)
                            )
                        )
                )
            }
        }
    }
}

@Composable
private fun ProtectionDot(emoji: String, blocked: Boolean) {
    GlassCircle(
        diameter = 48.dp,
        tint = if (blocked) GlassBlue else Color.White,
        intensity = if (blocked) 2.3f else 1f
    ) { Text(emoji, fontSize = 22.sp) }
}

@Composable
private fun GaugeColumn(progress: Float, icon: String, label: String) {
    Column(
        Modifier
            .width(66.dp)
            .fillMaxHeight(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        GlassGauge(progress, icon, Modifier.weight(1f).fillMaxWidth())
        Spacer(Modifier.height(6.dp))
        Text(label, fontSize = 11.sp, color = TextSoft)
    }
}

@Composable
private fun WeekBars(values: List<Int>, modifier: Modifier = Modifier) {
    val maxV = (values.maxOrNull() ?: 0).coerceAtLeast(1)
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(350)
        shown = true
    }
    val today = java.time.LocalDate.now()

    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        values.forEachIndexed { i, v ->
            val day = today.minusDays((values.size - 1 - i).toLong())
            val target = if (shown) (84 * v / maxV).coerceAtLeast(5).dp else 5.dp
            val h by animateDpAsState(
                targetValue = target,
                animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow),
                label = "bar"
            )
            val isToday = i == values.lastIndex
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier
                        .width(13.dp)
                        .height(h)
                        .clip(RoundedCornerShape(7.dp))
                        .background(
                            Brush.verticalGradient(
                                if (isToday) listOf(GlassGold, GlassGold.copy(alpha = 0.55f))
                                else listOf(Color.White.copy(alpha = 0.95f), Color.White.copy(alpha = 0.45f))
                            )
                        )
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    day.dayOfWeek
                        .getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.FRENCH)
                        .take(1)
                        .uppercase(),
                    fontSize = 10.sp,
                    color = TextSoft
                )
            }
        }
    }
}

/**
 * Déblocage d'urgence (mode focus).
 * La « pub » est simulée (anneau de 5 s puis ✓ Validé). C'est ici qu'on branchera
 * une vraie pub récompensée AdMob plus tard.
 */
@Composable
private fun EmergencyTile() {
    val ctx = LocalContext.current
    var unlockedUntil by remember { mutableStateOf(Store.unlockUntil(ctx)) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var phase by remember { mutableStateOf(0) }       // 0 normal, 1 attente pub, 2 validé
    var request by remember { mutableStateOf(0) }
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
            sweep.animateTo(1f, tween(5000, easing = LinearEasing))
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
                    CountdownRing(progress = { sweep.value })
                    Column {
                        Text("Publicité en cours", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        Text("Ton déblocage arrive dans un instant.", fontSize = 13.sp, color = TextSoft)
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
                        Text(
                            "Blocage suspendu pendant ${Store.UNLOCK_MINUTES} min.",
                            fontSize = 13.sp,
                            color = TextSoft
                        )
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
                    Text("Urgence", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Une pub de 5 secondes suspend le blocage pendant ${Store.UNLOCK_MINUTES} min.",
                        fontSize = 13.sp,
                        color = TextSoft
                    )
                    Spacer(Modifier.height(14.dp))
                    GlassButton(
                        text = "🚨  Débloquer en cas d'urgence",
                        onClick = { request += 1 },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
