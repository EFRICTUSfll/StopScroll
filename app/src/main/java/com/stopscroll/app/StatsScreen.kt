package com.stopscroll.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/** Une barre du graphique. valueMs = null : pas de donnée (jamais un zéro inventé). */
private class BarPoint(
    val label: String,
    val valueMs: Long?,
    val goalMin: Int?,
    val highlight: Boolean
)

@Composable
fun StatsScreen(refreshKey: Int) {
    val ctx = LocalContext.current
    var period by remember { mutableStateOf(Period.TODAY) }
    var data by remember { mutableStateOf<StatsData?>(null) }
    var expanded by remember { mutableStateOf<String?>(null) }

    // Collecte des données du jour puis lecture, hors du thread principal
    LaunchedEffect(refreshKey) {
        data = withContext(Dispatchers.Default) {
            runCatching { StatsStore.refreshNow(ctx) }
            runCatching { StatsStore.load(ctx) }.getOrNull()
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
        Column(Modifier.staggerIn(0)) {
            Text("Statistiques", fontSize = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
            Text(
                "Ton temps d'écran, jour par jour, et ce qui t'en prend le plus.",
                color = TextSoft,
                fontSize = 15.sp
            )
        }

        PeriodChips(period) {
            period = it
            expanded = null
        }

        val d = data
        if (d == null) {
            GlassCard(Modifier.fillMaxWidth()) {
                Text("Chargement…", fontSize = 13.sp, color = TextSoft)
            }
        } else {
            StatsBody(d, period, expanded) { pkg -> expanded = if (expanded == pkg) null else pkg }
        }

        if (Ads.ENABLED) BannerAd()
    }
}

@Composable
private fun PeriodChips(selected: Period, onSelect: (Period) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Period.values().forEach { p ->
            val on = p == selected
            Box(
                Modifier
                    .pressable { onSelect(p) }
                    .glass(
                        RoundedCornerShape(50),
                        tint = if (on) GlassBlue else Color.White,
                        intensity = if (on) 1.8f else 0.9f
                    )
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    p.label,
                    fontSize = 13.sp,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (on) Color.White else TextSoft,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

private fun signed(p: Int): String = if (p > 0) "+$p %" else if (p < 0) "−${-p} %" else "0 %"

private fun shortDate(d: LocalDate): String = "${d.dayOfMonth}/${d.monthValue}"

@Composable
private fun StatsBody(d: StatsData, period: Period, expanded: String?, onToggle: (String) -> Unit) {
    val ctx = LocalContext.current
    val today = d.today
    val range = StatsCalc.range(period, today)
    val single = range.days.size == 1

    val settledCur = StatsCalc.settled(d, range.days)
    val settledPrev = StatsCalc.settled(d, range.prev)
    val curAvg = StatsCalc.avg(settledCur)
    val prevAvg = StatsCalc.avg(settledPrev)
    val change = if (period == Period.TODAY) null else StatsCalc.pct(curAvg, prevAvg)
    val dayUsage = if (single) d.usage[range.days.first()] else null
    val allCur = StatsCalc.withData(d, range.days)

    // ----- Accès manquant -----
    if (!d.hasPermission) {
        GlassCard(Modifier.fillMaxWidth()) {
            Text("Collecte en pause", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(
                "L'accès au temps d'écran n'est pas actif : les données déjà enregistrées restent " +
                    "affichées, mais rien de nouveau n'est ajouté.",
                fontSize = 13.sp,
                color = TextSoft
            )
            Spacer(Modifier.height(12.dp))
            GlassButton(
                text = "Activer l'accès",
                onClick = { UsageStatsHelper.openUsageSettings(ctx) },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    // ----- Résumé de la période -----
    GlassCard(Modifier.fillMaxWidth()) {
        val title = when {
            period == Period.TODAY -> "Temps d'écran aujourd'hui"
            period == Period.YESTERDAY -> "Temps d'écran hier"
            else -> "Moyenne par jour : ${period.label.lowercase(Locale.FRENCH)}"
        }
        Text(title, fontSize = 13.sp, color = TextSoft)
        Spacer(Modifier.height(4.dp))
        val big = if (single) dayUsage?.let { formatDuration(it.totalMs) } else curAvg?.let { formatDuration(it) }
        Text(big ?: "—", fontSize = 40.sp, fontWeight = FontWeight.Bold, maxLines = 1)

        if (single) {
            val u = dayUsage
            if (u == null) {
                Spacer(Modifier.height(6.dp))
                Text("Pas de données pour ce jour.", fontSize = 13.sp, color = TextSoft)
            } else {
                val goalMs = u.goalMin * 60_000L
                val pct = if (goalMs > 0L) (u.totalMs * 100 / goalMs).toInt() else 0
                val verdict = when {
                    u.date == today && pct <= 100 -> "En cours : $pct % de ton objectif (${formatMinutes(u.goalMin)})"
                    pct <= 100 -> "Objectif respecté : $pct % de ${formatMinutes(u.goalMin)}"
                    else -> "Objectif dépassé de ${pct - 100} % (${formatMinutes(u.goalMin)})"
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    verdict,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (pct <= 100) GlassMint else GlassGold
                )
                if (d.reconstructed(u.date)) {
                    Text("Jour reconstitué à partir de l'historique du téléphone.", fontSize = 11.sp, color = TextSoft)
                }
            }
        } else {
            Spacer(Modifier.height(6.dp))
            if (allCur.isEmpty()) {
                Text("Pas encore de données sur cette période.", fontSize = 13.sp, color = TextSoft)
            } else {
                val totalAll = allCur.sumOf { it.totalMs }
                Text(
                    "Total ${formatDuration(totalAll)} • ${allCur.size} jour(s) de données sur ${range.days.size}",
                    fontSize = 13.sp,
                    color = TextSoft
                )
                if (settledCur.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Objectif respecté ${StatsCalc.respected(settledCur)} jour(s) sur ${settledCur.size}",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = GlassMint
                    )
                }
            }
        }

        // Comparaison avec la période précédente
        if (period != Period.TODAY) {
            val prevLabel = when (period) {
                Period.YESTERDAY -> "avant-hier"
                Period.THIS_WEEK -> "la semaine dernière (mêmes jours)"
                Period.LAST_WEEK -> "la semaine d'avant"
                else -> "les 30 jours précédents"
            }
            Spacer(Modifier.height(8.dp))
            val c = change
            when {
                c == null -> Text(
                    "Comparaison indisponible : pas assez de données avant cette période.",
                    fontSize = 12.sp,
                    color = TextSoft
                )
                c > 0 -> Text("$c % de plus que $prevLabel", fontSize = 13.sp, color = GlassGold)
                c < 0 -> Text("${-c} % de moins que $prevLabel", fontSize = 13.sp, color = GlassMint)
                else -> Text("Identique à $prevLabel", fontSize = 13.sp, color = TextSoft)
            }
        }
    }

    // ----- Aujourd'hui et hier -----
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        GlassCard(Modifier.weight(1f)) {
            Text("Aujourd'hui", fontSize = 13.sp, color = TextSoft)
            Text(
                d.usage[today]?.let { formatDuration(it.totalMs) } ?: "—",
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
        GlassCard(Modifier.weight(1f)) {
            Text("Hier", fontSize = 13.sp, color = TextSoft)
            Text(
                d.usage[today.minusDays(1)]?.let { formatDuration(it.totalMs) } ?: "—",
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }

    // ----- Graphique jour par jour -----
    val chartDays = when (period) {
        Period.TODAY, Period.YESTERDAY -> (6 downTo 0).map { range.days.first().minusDays(it.toLong()) }
        Period.THIS_WEEK -> {
            val m = StatsCalc.mondayOf(today)
            (0..6).map { m.plusDays(it.toLong()) }
        }
        Period.LAST_WEEK, Period.DAYS30 -> range.days
    }
    val chartTitle = when (period) {
        Period.TODAY, Period.YESTERDAY -> "Les 7 derniers jours"
        Period.THIS_WEEK -> "Cette semaine, jour par jour"
        Period.LAST_WEEK -> "Semaine précédente, jour par jour"
        Period.DAYS30 -> "30 derniers jours"
    }
    val points = chartDays.mapIndexed { i, date ->
        val u = if (date.isAfter(today)) null else d.usage[date]
        val label = if (period == Period.DAYS30) {
            if (i % 5 == 0 || i == chartDays.lastIndex) date.dayOfMonth.toString() else ""
        } else {
            date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.FRENCH).take(3)
        }
        BarPoint(label, u?.totalMs, u?.goalMin, if (single) date == range.days.first() else date == today)
    }
    GlassCard(Modifier.fillMaxWidth()) {
        Text(chartTitle, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        BarsChart(
            points = points,
            description = chartTitle + " : " + points.joinToString(", ") {
                "${it.label.ifBlank { "jour" }} ${it.valueMs?.let { v -> formatDuration(v) } ?: "sans donnée"}"
            }
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Trait blanc : objectif du jour. Vert : objectif respecté. Doré : objectif dépassé. " +
                "Trait fin : pas de donnée.",
            fontSize = 11.sp,
            color = TextSoft
        )
    }

    // ----- Évolution sur 8 semaines -----
    val weeks = StatsCalc.weekly(d)
    GlassCard(Modifier.fillMaxWidth()) {
        Text("Évolution sur 8 semaines", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Text("Moyenne par jour, semaine par semaine", fontSize = 12.sp, color = TextSoft)
        Spacer(Modifier.height(12.dp))
        if (weeks.all { it.avgMs == null }) {
            Text("Pas encore assez de données.", fontSize = 13.sp, color = TextSoft)
        } else {
            val wPoints = weeks.mapIndexed { i, w ->
                BarPoint(shortDate(w.monday), w.avgMs, w.goalMin, i == weeks.lastIndex)
            }
            BarsChart(
                points = wPoints,
                description = "Moyenne par jour sur 8 semaines : " + wPoints.joinToString(", ") {
                    "semaine du ${it.label} ${it.valueMs?.let { v -> formatDuration(v) } ?: "sans donnée"}"
                }
            )
        }
    }

    // ----- Repères -----
    val scopeDays = if (single) (29 downTo 0).map { today.minusDays(it.toLong()) } else range.days
    val scopeLabel = if (single) "30 derniers jours" else period.label.lowercase(Locale.FRENCH)
    val scope = StatsCalc.settled(d, scopeDays)
    val scopeAvg = StatsCalc.avg(scope)
    val best = if (scope.size >= 2) scope.minByOrNull { it.totalMs } else null
    val worst = if (scope.size >= 2) scope.maxByOrNull { it.totalMs } else null
    val weeklyAvg = weeks.mapNotNull { w -> if (w.days >= 3 && w.avgMs != null) w.avgMs * 7 else null }
        .let { if (it.isEmpty()) null else it.sum() / it.size }
    val base = Store.baselineMs(ctx)
    val sinceBase = if (base > 0L && scopeAvg != null) StatsCalc.pct(scopeAvg, base) else null

    GlassCard(Modifier.fillMaxWidth()) {
        Text("Repères", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Text(scopeLabel.replaceFirstChar { it.uppercase() }, fontSize = 12.sp, color = TextSoft)
        Spacer(Modifier.height(8.dp))
        KpiRow("Moyenne quotidienne", scopeAvg?.let { formatDuration(it) } ?: "—")
        KpiRow("Moyenne par semaine (8 sem.)", weeklyAvg?.let { formatDuration(it) } ?: "—")
        KpiRow(
            "Jours sous l'objectif",
            if (scope.isEmpty()) "—" else "${StatsCalc.respected(scope)} sur ${scope.size}"
        )
        KpiRow(
            "Meilleur jour",
            best?.let { "${shortDate(it.date)} • ${formatDuration(it.totalMs)}" } ?: "—"
        )
        KpiRow(
            "Jour le plus élevé",
            worst?.let { "${shortDate(it.date)} • ${formatDuration(it.totalMs)}" } ?: "—",
            GlassGold.takeIf { worst != null } ?: Color.White
        )
        KpiRow(
            "Par rapport à ton point de départ",
            sinceBase?.let { signed(it) } ?: "—",
            when {
                sinceBase == null -> Color.White
                sinceBase < 0 -> GlassMint
                sinceBase > 0 -> GlassGold
                else -> Color.White
            }
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Le point de départ est ta moyenne des premiers jours d'utilisation. C'est une comparaison, " +
                "pas un temps gagné.",
            fontSize = 11.sp,
            color = TextSoft
        )
    }

    // ----- Blocages -----
    val bs = StatsCalc.blocks(d, range.days)
    GlassCard(Modifier.fillMaxWidth()) {
        Text("Blocages", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        if (bs.total == null) {
            Text("Pas de données de blocage pour cette période.", fontSize = 13.sp, color = TextSoft)
        } else {
            Text(bs.total.toString(), fontSize = 34.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            KpiRow("Tentatives d'ouverture d'apps bloquées", bs.attempts?.toString() ?: "—")
            if (bs.byKind.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                val maxN = bs.byKind.maxOf { it.second }.coerceAtLeast(1)
                bs.byKind.forEach { (kind, n) ->
                    KindRow(StatKind.label(kind), n, n.toFloat() / maxN)
                }
            }
        }
    }

    // ----- Applications -----
    val apps = StatsCalc.apps(d, range, period)
    GlassCard(Modifier.fillMaxWidth()) {
        Text("Applications", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text("Touche une app pour voir le détail", fontSize = 12.sp, color = TextSoft)
        Spacer(Modifier.height(12.dp))
        if (apps.isEmpty()) {
            Text(
                if (!d.hasPermission) "Active l'accès au temps d'écran pour voir le classement."
                else "Pas de détail par application pour cette période. Il est enregistré " +
                    "depuis le début de la collecte.",
                fontSize = 13.sp,
                color = TextSoft
            )
        } else {
            val maxMs = apps.first().ms.coerceAtLeast(1L)
            apps.forEachIndexed { i, app ->
                if (i > 0) Spacer(Modifier.height(14.dp))
                AppStatRow(app, maxMs, expanded == app.pkg) { onToggle(app.pkg) }
            }
        }
    }

    // ----- Notes sur les données -----
    GlassCard(Modifier.fillMaxWidth(), padding = 14.dp) {
        val sinceText = d.since?.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH))
        Text(
            if (sinceText != null) "Données enregistrées depuis le $sinceText."
            else "Aucune donnée enregistrée pour l'instant.",
            fontSize = 12.sp,
            color = TextSoft
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Les jours plus anciens viennent de l'historique du téléphone (une semaine environ). " +
                "Une tentative d'ouverture est une nouvelle ouverture d'une app entièrement bloquée, " +
                "au moins une minute après la précédente. Le temps économisé n'est pas affiché : il ne peut " +
                "pas être calculé de façon fiable.",
            fontSize = 11.sp,
            color = TextSoft
        )
    }
}

@Composable
private fun KpiRow(label: String, value: String, color: Color = Color.White) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 13.sp, color = TextSoft, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(10.dp))
        Text(value, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1)
    }
}

@Composable
private fun KindRow(label: String, count: Int, frac: Float) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text(count.toString(), fontSize = 13.sp, color = TextSoft)
        }
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color.White.copy(alpha = 0.18f))
        ) {
            Box(
                Modifier
                    .fillMaxWidth(frac.coerceIn(0.03f, 1f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.White.copy(alpha = 0.9f))
            )
        }
    }
}

@Composable
private fun AppStatRow(app: AppStat, maxMs: Long, open: Boolean, onToggle: () -> Unit) {
    val ctx = LocalContext.current
    val label = remember(app.pkg) { AppUsageProvider.labelOf(ctx, app.pkg) }
    val frac = (app.ms.toFloat() / maxMs).coerceIn(0.03f, 1f)

    Column(
        Modifier
            .fillMaxWidth()
            .pressable(onToggle)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AppIcon(setOf(app.pkg), label, 38.dp)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        label,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "${formatDuration(app.ms)}  •  ${(app.share * 100).roundToInt()} %",
                        fontSize = 13.sp,
                        color = TextSoft,
                        maxLines = 1
                    )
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
                            .fillMaxWidth(frac)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color.White.copy(alpha = 0.92f))
                    )
                }
            }
        }
        if (open) {
            Spacer(Modifier.height(8.dp))
            KpiRow("Part du temps total", "${(app.share * 100).roundToInt()} %")
            KpiRow("Aujourd'hui", app.todayMs?.let { formatDuration(it) } ?: "—")
            KpiRow("Hier", app.yesterdayMs?.let { formatDuration(it) } ?: "—")
            KpiRow("7 derniers jours", formatDuration(app.last7Ms))
            val c = app.changePct
            KpiRow(
                "Évolution par rapport à la période précédente",
                c?.let { signed(it) } ?: "—",
                when {
                    c == null -> Color.White
                    c > 0 -> GlassGold
                    c < 0 -> GlassMint
                    else -> Color.White
                }
            )
            KpiRow("Blocages associés", app.blocks?.toString() ?: "—")
        }
    }
}

/**
 * Histogramme dessiné avec Canvas. Une barre par point ; le trait blanc marque l'objectif propre
 * à chaque jour. Pas de donnée : un trait fin, jamais une barre à zéro.
 */
@Composable
private fun BarsChart(points: List<BarPoint>, description: String, height: Dp = 130.dp) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(points.map { it.valueMs }) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(600, easing = FastOutSlowInEasing))
    }
    val maxMs = points.maxOf { maxOf(it.valueMs ?: 0L, (it.goalMin ?: 0) * 60_000L) }
        .coerceAtLeast(60_000L) * 1.15f

    Column(Modifier.semantics { contentDescription = description }) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(height)
        ) {
            val n = points.size
            val slot = size.width / n
            val barW = slot * (if (n > 14) 0.62f else 0.5f)
            val base = size.height
            points.forEachIndexed { i, pt ->
                val x = i * slot + (slot - barW) / 2f
                val v = pt.valueMs
                if (v != null) {
                    val h = (v / maxMs) * size.height * progress.value
                    val goal = pt.goalMin
                    val color = if (goal != null && v > goal * 60_000L) GlassGold else GlassMint
                    drawRoundRect(
                        color = color.copy(alpha = if (pt.highlight) 1f else 0.78f),
                        topLeft = Offset(x, base - h.coerceAtLeast(2f)),
                        size = Size(barW, h.coerceAtLeast(2f)),
                        cornerRadius = CornerRadius(barW / 3f, barW / 3f)
                    )
                } else {
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.18f),
                        topLeft = Offset(x, base - 3f),
                        size = Size(barW, 3f),
                        cornerRadius = CornerRadius(1.5f, 1.5f)
                    )
                }
                pt.goalMin?.let { g ->
                    val gy = base - (g * 60_000f / maxMs) * size.height
                    drawLine(
                        color = Color.White.copy(alpha = 0.75f),
                        start = Offset(x - 3f, gy),
                        end = Offset(x + barW + 3f, gy),
                        strokeWidth = 2f
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth()) {
            points.forEach { pt ->
                Text(
                    pt.label,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    fontSize = 10.sp,
                    fontWeight = if (pt.highlight) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (pt.highlight) Color.White else TextSoft,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
