package com.stopscroll.app

import android.content.Context
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.concurrent.Executors
import kotlin.math.roundToInt

// =====================================================================================
// Statistiques : stockage local des données réelles, jour par jour.
//
// Choix de stockage : SharedPreferences, une clé JSON par jour ("u_<date>" pour le temps d'écran,
// "b_<date>" pour les blocages). Raisons : aucune dépendance en plus, lecture immédiate, données
// très petites (environ 1 Ko par jour, 90 jours conservés), et « Effacer toutes mes données »
// (DataWipe) supprime déjà tous les fichiers de préférences, donc ce stockage aussi.
// Une base Room n'apporterait rien ici : pas de requêtes complexes, pas de volume.
// =====================================================================================

/** Types de blocage enregistrés. */
object StatKind {
    const val FULL = "full"
    const val REELS = "reels"
    const val SHORTS = "shorts"
    const val SPOTLIGHT = "spotlight"
    const val SECTION = "section"
    const val CONSCIOUS_END = "conscious_end"

    fun label(kind: String): String = when (kind) {
        FULL -> "Application entière"
        REELS -> "Reels"
        SHORTS -> "Shorts"
        SPOTLIGHT -> "Spotlight"
        SECTION -> "Section choisie"
        CONSCIOUS_END -> "Fin du mode conscient"
        else -> kind
    }
}

/** Temps d'écran d'un jour : total, détail par app, et objectif en vigueur ce jour-là. */
data class DayUsage(
    val date: LocalDate,
    val totalMs: Long,
    val perApp: Map<String, Long>,   // vide pour les anciens jours importés (total seul)
    val goalMin: Int
)

/** Blocages d'un jour. attempts = null quand seul le total est connu (anciennes données). */
data class DayBlocks(
    val total: Int,
    val attempts: Int?,
    val byApp: Map<String, Int>,
    val byKind: Map<String, Int>
)

class StatsData(
    val today: LocalDate,
    val since: LocalDate?,
    val usage: Map<LocalDate, DayUsage>,
    val blocks: Map<LocalDate, DayBlocks>,
    val hasPermission: Boolean
) {
    /** Jour antérieur à la première collecte en direct : reconstitué depuis l'historique du téléphone. */
    fun reconstructed(d: LocalDate): Boolean = since == null || d.isBefore(since)
}

object StatsStore {
    private const val KEEP_DAYS = 90
    private const val CAPTURE_EVERY_MS = 30 * 60_000L

    private val bg = Executors.newSingleThreadExecutor()

    private fun p(ctx: Context) =
        ctx.applicationContext.getSharedPreferences("stopscroll_stats", Context.MODE_PRIVATE)

    /** Premier jour où l'app a collecté des données en direct. */
    fun since(ctx: Context): LocalDate? =
        p(ctx).getString("since", null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    private fun ensureSince(ctx: Context) {
        val prefs = p(ctx)
        if (!prefs.contains("since")) prefs.edit().putString("since", LocalDate.now().toString()).apply()
    }

    private fun JSONObject.toLongMap(): Map<String, Long> {
        val m = HashMap<String, Long>()
        val it = keys()
        while (it.hasNext()) {
            val k = it.next()
            m[k] = getLong(k)
        }
        return m
    }

    private fun JSONObject.toIntMap(): Map<String, Int> {
        val m = HashMap<String, Int>()
        val it = keys()
        while (it.hasNext()) {
            val k = it.next()
            m[k] = getInt(k)
        }
        return m
    }

    // ---------------- Lecture ----------------

    fun usage(ctx: Context, d: LocalDate): DayUsage? {
        val s = p(ctx).getString("u_$d", null) ?: return null
        return try {
            val o = JSONObject(s)
            DayUsage(d, o.getLong("t"), o.optJSONObject("a")?.toLongMap() ?: emptyMap(), o.optInt("g", 180))
        } catch (e: Exception) {
            null
        }
    }

    /**
     * null = inconnu (jamais un 0 inventé).
     * Un jour sans enregistrement n'est un vrai 0 que s'il est postérieur à la première collecte.
     */
    fun blocks(ctx: Context, d: LocalDate): DayBlocks? {
        val s = p(ctx).getString("b_$d", null)
        if (s != null) {
            try {
                val o = JSONObject(s)
                return DayBlocks(
                    o.optInt("n", 0),
                    o.optInt("t", 0),
                    o.optJSONObject("a")?.toIntMap() ?: emptyMap(),
                    o.optJSONObject("k")?.toIntMap() ?: emptyMap()
                )
            } catch (e: Exception) {
                // enregistrement illisible : on retombe sur les autres sources
            }
        }
        // Avant le détail par app, seul le total du jour était compté
        val days = ChronoUnit.DAYS.between(d, LocalDate.now()).toInt()
        if (days in 0..KEEP_DAYS) {
            val legacy = BlockStats.lastDays(ctx, days + 1).first()
            if (legacy > 0) return DayBlocks(legacy, null, emptyMap(), emptyMap())
        }
        val since = since(ctx)
        return if (since != null && !d.isBefore(since)) DayBlocks(0, 0, emptyMap(), emptyMap()) else null
    }

    fun load(ctx: Context): StatsData {
        val today = LocalDate.now()
        val u = HashMap<LocalDate, DayUsage>()
        val b = HashMap<LocalDate, DayBlocks>()
        for (i in 0..KEEP_DAYS) {
            val d = today.minusDays(i.toLong())
            usage(ctx, d)?.let { u[d] = it }
            blocks(ctx, d)?.let { b[d] = it }
        }
        return StatsData(today, since(ctx), u, b, UsageStatsHelper.hasPermission(ctx))
    }

    // ---------------- Collecte ----------------

    private fun save(ctx: Context, d: LocalDate, per: Map<String, Long>) {
        val prefs = p(ctx)
        val old = prefs.getString("u_$d", null)
        val current = Store.goalMinutes(ctx)
        // L'objectif d'un jour passé n'est jamais réécrit : seul celui d'aujourd'hui suit les réglages
        val goal = if (d == LocalDate.now() || old == null) current
        else runCatching { JSONObject(old).optInt("g", current) }.getOrDefault(current)
        val a = JSONObject()
        per.forEach { (k, v) -> a.put(k, v) }
        val o = JSONObject().put("t", per.values.sum()).put("a", a).put("g", goal)
        prefs.edit().putString("u_$d", o.toString()).apply()
    }

    private fun capture(ctx: Context, d: LocalDate) {
        val per = AppUsageProvider.perAppFor(ctx, d)
        if (per.isEmpty()) {
            // Jour passé sans aucune donnée fournie par le système : on le note pour ne pas le re-scanner
            if (d.isBefore(LocalDate.now())) p(ctx).edit().putBoolean("z_$d", true).apply()
            return
        }
        save(ctx, d, per)
    }

    /** Jours manquants récupérables auprès du système (il en garde environ 7 à 10), plus l'ancien historique. */
    private fun backfill(ctx: Context) {
        val prefs = p(ctx)
        val today = LocalDate.now()
        for (i in 1..10) {
            val d = today.minusDays(i.toLong())
            if (!prefs.contains("u_$d") && !prefs.contains("z_$d")) capture(ctx, d)
        }
        // Anciens totaux (avant le détail par app) : on les garde, sans détail
        val old = ctx.applicationContext.getSharedPreferences("stopscroll_history", Context.MODE_PRIVATE)
        for (i in 1..30) {
            val d = today.minusDays(i.toLong())
            if (prefs.contains("u_$d")) continue
            val ms = old.getLong("ms_$d", -1L)
            if (ms > 0L) {
                val o = JSONObject().put("t", ms).put("a", JSONObject()).put("g", Store.goalMinutes(ctx))
                prefs.edit().putString("u_$d", o.toString()).apply()
            }
        }
    }

    private fun prune(ctx: Context, today: LocalDate) {
        val prefs = p(ctx)
        val limit = today.minusDays(KEEP_DAYS.toLong())
        val ed = prefs.edit()
        prefs.all.keys.forEach { k ->
            if (k.length > 2 && k[1] == '_' && (k[0] == 'u' || k[0] == 'b' || k[0] == 'z')) {
                val d = runCatching { LocalDate.parse(k.substring(2)) }.getOrNull()
                if (d != null && d.isBefore(limit)) ed.remove(k)
            }
        }
        ed.apply()
    }

    /** Collecte immédiate (ouverture de l'écran Statistiques). À appeler hors du thread principal. */
    fun refreshNow(ctx: Context) {
        if (!UsageStatsHelper.hasPermission(ctx)) return
        ensureSince(ctx)
        val prefs = p(ctx)
        val today = LocalDate.now()
        capture(ctx, today)
        // Hier est figé une fois la journée terminée
        val y = today.minusDays(1)
        if (prefs.getString("final", "") != y.toString()) {
            capture(ctx, y)
            prefs.edit().putString("final", y.toString()).apply()
        }
        // Jours manquants si l'app n'a pas tourné (le système en garde une semaine environ)
        for (i in 2..7) {
            val d = today.minusDays(i.toLong())
            if (!prefs.contains("u_$d") && !prefs.contains("z_$d")) capture(ctx, d)
        }
        if (!prefs.getBoolean("backfilled", false)) {
            backfill(ctx)
            prefs.edit().putBoolean("backfilled", true).apply()
        }
        prune(ctx, today)
        prefs.edit().putLong("last_capture", System.currentTimeMillis()).apply()
    }

    /** Collecte périodique légère (au plus toutes les 30 min), sur un thread d'arrière-plan. */
    fun captureIfDue(ctx: Context) {
        val last = p(ctx).getLong("last_capture", 0L)
        if (System.currentTimeMillis() - last < CAPTURE_EVERY_MS) return
        // On marque tout de suite pour ne pas lancer deux collectes en parallèle
        p(ctx).edit().putLong("last_capture", System.currentTimeMillis()).apply()
        bg.execute { runCatching { refreshNow(ctx) } }
    }

    /**
     * Enregistre un blocage effectif. attempt = nouvelle ouverture d'une app entièrement bloquée
     * (au moins 1 minute après la précédente), et non chaque événement.
     */
    fun recordBlock(ctx: Context, pkg: String, kind: String, attempt: Boolean) {
        ensureSince(ctx)
        val prefs = p(ctx)
        val key = "b_${LocalDate.now()}"
        val o = try {
            JSONObject(prefs.getString(key, null) ?: "{}")
        } catch (e: Exception) {
            JSONObject()
        }
        o.put("n", o.optInt("n", 0) + 1)
        if (attempt) o.put("t", o.optInt("t", 0) + 1)
        val a = o.optJSONObject("a") ?: JSONObject()
        a.put(pkg, a.optInt(pkg, 0) + 1)
        o.put("a", a)
        val k = o.optJSONObject("k") ?: JSONObject()
        k.put(kind, k.optInt(kind, 0) + 1)
        o.put("k", k)
        prefs.edit().putString(key, o.toString()).apply()
    }
}

// =====================================================================================
// Calculs (purs : aucune lecture Android, donc testables)
// =====================================================================================

enum class Period(val label: String) {
    TODAY("Aujourd'hui"),
    YESTERDAY("Hier"),
    THIS_WEEK("Cette semaine"),
    LAST_WEEK("Semaine précédente"),
    DAYS30("30 jours")
}

/** days = la période ; prev = la période de comparaison (même longueur). */
class PeriodRange(val days: List<LocalDate>, val prev: List<LocalDate>)

class WeekPoint(val monday: LocalDate, val avgMs: Long?, val goalMin: Int?, val days: Int)

class AppStat(
    val pkg: String,
    val ms: Long,
    val share: Double,
    val changePct: Int?,
    val todayMs: Long?,
    val yesterdayMs: Long?,
    val last7Ms: Long,
    val blocks: Int?
)

class BlocksSummary(val total: Int?, val attempts: Int?, val byKind: List<Pair<String, Int>>)

object StatsCalc {

    fun mondayOf(d: LocalDate): LocalDate = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    fun range(p: Period, today: LocalDate): PeriodRange = when (p) {
        Period.TODAY -> PeriodRange(listOf(today), listOf(today.minusDays(1)))
        Period.YESTERDAY -> PeriodRange(listOf(today.minusDays(1)), listOf(today.minusDays(2)))
        Period.THIS_WEEK -> {
            val m = mondayOf(today)
            val days = generateSequence(m) { it.plusDays(1) }.takeWhile { !it.isAfter(today) }.toList()
            PeriodRange(days, days.map { it.minusDays(7) })
        }
        Period.LAST_WEEK -> {
            val m = mondayOf(today).minusDays(7)
            val days = (0..6).map { m.plusDays(it.toLong()) }
            PeriodRange(days, days.map { it.minusDays(7) })
        }
        Period.DAYS30 -> {
            val days = (29 downTo 0).map { today.minusDays(it.toLong()) }
            PeriodRange(days, days.map { it.minusDays(30) })
        }
    }

    fun withData(data: StatsData, days: List<LocalDate>): List<DayUsage> = days.mapNotNull { data.usage[it] }

    /**
     * Jours évalués pour les moyennes et comparaisons : la journée en cours est exclue dès qu'il y a
     * d'autres jours, car elle est incomplète et fausserait la moyenne.
     */
    fun settled(data: StatsData, days: List<LocalDate>): List<DayUsage> {
        val all = withData(data, days)
        if (days.size == 1) return all
        return all.filter { it.date != data.today }.ifEmpty { all }
    }

    fun avg(list: List<DayUsage>): Long? =
        if (list.isEmpty()) null else list.sumOf { it.totalMs } / list.size

    /** Variation en % de cur par rapport à prev. null si la comparaison n'a pas de sens. */
    fun pct(cur: Long?, prev: Long?): Int? =
        if (cur == null || prev == null || prev <= 0L) null else ((cur - prev) * 100.0 / prev).roundToInt()

    /** Atteindre exactement l'objectif est une réussite. */
    fun respected(list: List<DayUsage>): Int = list.count { it.totalMs <= it.goalMin * 60_000L }

    fun weekly(data: StatsData, n: Int = 8): List<WeekPoint> {
        val m0 = mondayOf(data.today)
        return (n - 1 downTo 0).map { k ->
            val m = m0.minusDays(7L * k)
            val days = (0..6).map { m.plusDays(it.toLong()) }.filter { !it.isAfter(data.today) }
            val list = settled(data, days)
            WeekPoint(
                m,
                avg(list),
                if (list.isEmpty()) null else list.map { it.goalMin }.average().roundToInt(),
                list.size
            )
        }
    }

    private fun sums(list: List<DayUsage>): Map<String, Long> {
        val m = HashMap<String, Long>()
        list.forEach { d -> d.perApp.forEach { (k, v) -> m[k] = (m[k] ?: 0L) + v } }
        return m
    }

    private fun appOn(data: StatsData, d: LocalDate, pkg: String): Long? =
        data.usage[d]?.takeIf { it.perApp.isNotEmpty() }?.let { it.perApp[pkg] ?: 0L }

    fun apps(data: StatsData, range: PeriodRange, period: Period): List<AppStat> {
        fun withApps(days: List<LocalDate>) = withData(data, days).filter { it.perApp.isNotEmpty() }

        val cur = withApps(range.days)
        if (cur.isEmpty()) return emptyList()
        val prev = withApps(range.prev)
        val curSettled = if (range.days.size == 1) cur else cur.filter { it.date != data.today }.ifEmpty { cur }

        val sum = sums(cur)
        val curSettledSum = sums(curSettled)
        val prevSum = sums(prev)
        val total = sum.values.sum().coerceAtLeast(1L)

        val blocksByApp = HashMap<String, Int>()
        range.days.mapNotNull { data.blocks[it] }.forEach { b ->
            b.byApp.forEach { (k, v) -> blocksByApp[k] = (blocksByApp[k] ?: 0) + v }
        }

        val t = data.today
        return sum.entries.sortedByDescending { it.value }.take(10).map { (pkg, ms) ->
            val curAvg = (curSettledSum[pkg] ?: 0L) / curSettled.size
            // Aujourd'hui est incomplet : pas de comparaison en %
            val chg = if (period == Period.TODAY || prev.isEmpty()) null
            else pct(curAvg, (prevSum[pkg] ?: 0L) / prev.size)
            val last7 = (0..6).sumOf { i -> appOn(data, t.minusDays(i.toLong()), pkg) ?: 0L }
            AppStat(
                pkg = pkg,
                ms = ms,
                share = ms.toDouble() / total,
                changePct = chg,
                todayMs = appOn(data, t, pkg),
                yesterdayMs = appOn(data, t.minusDays(1), pkg),
                last7Ms = last7,
                blocks = blocksByApp[pkg]
            )
        }
    }

    fun blocks(data: StatsData, days: List<LocalDate>): BlocksSummary {
        val list = days.mapNotNull { data.blocks[it] }
        if (list.isEmpty()) return BlocksSummary(null, null, emptyList())
        val kinds = HashMap<String, Int>()
        list.forEach { b -> b.byKind.forEach { (k, v) -> kinds[k] = (kinds[k] ?: 0) + v } }
        val attempts = if (list.any { it.attempts != null }) list.sumOf { it.attempts ?: 0 } else null
        return BlocksSummary(
            list.sumOf { it.total },
            attempts,
            kinds.entries.sortedByDescending { it.value }.map { it.key to it.value }
        )
    }
}
