package com.stopscroll.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

data class TodoItem(val text: String, val done: Boolean)

object Modes {
    const val FOCUS = "focus"
    const val CONSCIOUS = "conscious"
}

object Store {
    const val UNLOCK_MINUTES = 10
    const val CONSCIOUS_MINUTES = 15
    const val MAX_REMOVALS_PER_DAY = 2

    private fun p(ctx: Context) = ctx.getSharedPreferences("stopscroll_store", Context.MODE_PRIVATE)

    // ---- Prénom ----
    fun getName(ctx: Context): String = p(ctx).getString("name", "") ?: ""
    fun setName(ctx: Context, name: String) = p(ctx).edit().putString("name", name.trim()).apply()

    // ---- Mode ----
    fun getMode(ctx: Context): String {
        val prefs = p(ctx)
        val m = prefs.getString("mode", "") ?: ""
        if (m == Modes.CONSCIOUS && System.currentTimeMillis() >= prefs.getLong("conscious_until", 0L)) {
            prefs.edit()
                .putString("mode", Modes.FOCUS)
                .putLong("conscious_until", 0L)
                .putBoolean("conscious_reverted", true)
                .apply()
            return Modes.FOCUS
        }
        return m
    }

    fun setMode(ctx: Context, mode: String) {
        val e = p(ctx).edit().putString("mode", mode)
        if (mode == Modes.CONSCIOUS) {
            e.putLong("conscious_until", System.currentTimeMillis() + CONSCIOUS_MINUTES * 60_000L)
        } else {
            e.putLong("conscious_until", 0L)
        }
        e.putBoolean("conscious_reverted", false)
        e.apply()
    }

    fun consciousRemainingMs(ctx: Context): Long {
        if (getMode(ctx) != Modes.CONSCIOUS) return 0L
        return (p(ctx).getLong("conscious_until", 0L) - System.currentTimeMillis()).coerceAtLeast(0L)
    }

    fun consumeReverted(ctx: Context): Boolean {
        val prefs = p(ctx)
        val r = prefs.getBoolean("conscious_reverted", false)
        if (r) prefs.edit().putBoolean("conscious_reverted", false).apply()
        return r
    }

    // ---- Projets (todo) ----
    fun getTodos(ctx: Context): List<TodoItem> {
        val arr = JSONArray(p(ctx).getString("todos", "[]") ?: "[]")
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            TodoItem(o.getString("text"), o.optBoolean("done", false))
        }
    }

    fun saveTodos(ctx: Context, list: List<TodoItem>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("text", it.text).put("done", it.done)) }
        p(ctx).edit().putString("todos", arr.toString()).apply()
    }

    // ---- Déblocage d'urgence ----
    fun unlockUntil(ctx: Context): Long = p(ctx).getLong("unlock_until", 0L)
    fun isUnlocked(ctx: Context): Boolean = System.currentTimeMillis() < unlockUntil(ctx)
    fun unlockFor(ctx: Context, minutes: Int) =
        p(ctx).edit().putLong("unlock_until", System.currentTimeMillis() + minutes * 60_000L).apply()
    fun relock(ctx: Context) = p(ctx).edit().putLong("unlock_until", 0L).apply()

    // ---- Apps à bloquer ----
    fun blockedIds(ctx: Context): Set<String> {
        val prefs = p(ctx)
        return if (prefs.contains("blocked_ids"))
            prefs.getStringSet("blocked_ids", emptySet())?.toSet() ?: emptySet()
        else BlockCatalog.DEFAULT_IDS
    }
    fun setBlockedIds(ctx: Context, ids: Set<String>) =
        p(ctx).edit().putStringSet("blocked_ids", ids.toSet()).apply()

    fun customBlocked(ctx: Context): Set<String> =
        p(ctx).getStringSet("custom_blocked", emptySet())?.toSet() ?: emptySet()
    fun setCustomBlocked(ctx: Context, pkgs: Set<String>) =
        p(ctx).edit().putStringSet("custom_blocked", pkgs.toSet()).apply()

    // ---- Niveau de blocage par app (toute l'app / partiel / partiel + stories) ----
    fun blockLevel(ctx: Context, id: String): Level? =
        p(ctx).getString("level_$id", null)?.let { runCatching { Level.valueOf(it) }.getOrNull() }
    fun setBlockLevel(ctx: Context, id: String, level: Level) =
        p(ctx).edit().putString("level_$id", level.name).apply()

    // ---- Retraits d'apps (limités par jour) ----
    fun removalsToday(ctx: Context): Int {
        val prefs = p(ctx)
        return if (prefs.getString("removal_day", "") == LocalDate.now().toString())
            prefs.getInt("removal_count", 0)
        else 0
    }

    fun removalsLeft(ctx: Context): Int =
        (MAX_REMOVALS_PER_DAY - removalsToday(ctx)).coerceAtLeast(0)

    fun recordRemoval(ctx: Context) {
        val n = removalsToday(ctx) + 1
        p(ctx).edit()
            .putString("removal_day", LocalDate.now().toString())
            .putInt("removal_count", n)
            .apply()
    }

    // ---- Objectif quotidien (minutes) ----
    fun goalMinutes(ctx: Context): Int = p(ctx).getInt("goal_min", 180)
    fun setGoalMinutes(ctx: Context, m: Int) = p(ctx).edit().putInt("goal_min", m).apply()

    // ---- Bilan du soir ----
    fun reportHour(ctx: Context): Int = p(ctx).getInt("report_hour", 21)
    fun setReportHour(ctx: Context, h: Int) = p(ctx).edit().putInt("report_hour", h).apply()
    fun lastReportDate(ctx: Context): String = p(ctx).getString("last_report", "") ?: ""
    fun setLastReportDate(ctx: Context, d: String) = p(ctx).edit().putString("last_report", d).apply()

    // ---- Moyenne de départ ----
    fun baselineMs(ctx: Context): Long = p(ctx).getLong("baseline_ms", 0L)
    fun setBaselineMs(ctx: Context, ms: Long) = p(ctx).edit().putLong("baseline_ms", ms).apply()

    // ---- Diagnostic ----
    fun diagEnabled(ctx: Context): Boolean = p(ctx).getBoolean("diag_on", false)
    fun setDiagEnabled(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("diag_on", on).apply()
    fun getDiag(ctx: Context): String = p(ctx).getString("diag", "") ?: ""
    fun setDiag(ctx: Context, s: String) = p(ctx).edit().putString("diag", s).apply()
}

/** Compteur de blocages, jour par jour (statistique interne). */
object BlockStats {
    const val MINUTES_PER_BLOCK = 5

    private fun p(ctx: Context) = ctx.getSharedPreferences("stopscroll_blocks", Context.MODE_PRIVATE)
    private fun key(d: LocalDate) = "d_$d"

    fun increment(ctx: Context) {
        val k = key(LocalDate.now())
        val prefs = p(ctx)
        prefs.edit()
            .putInt(k, prefs.getInt(k, 0) + 1)
            .putInt("total", prefs.getInt("total", 0) + 1)
            .apply()
    }

    fun today(ctx: Context): Int = p(ctx).getInt(key(LocalDate.now()), 0)
    fun total(ctx: Context): Int = p(ctx).getInt("total", 0)

    fun lastDays(ctx: Context, n: Int = 7): List<Int> {
        val today = LocalDate.now()
        return (n - 1 downTo 0).map { p(ctx).getInt(key(today.minusDays(it.toLong())), 0) }
    }
}

fun formatMinutes(min: Int): String =
    if (min < 60) "$min min" else "${min / 60} h %02d".format(min % 60)

/** Messages des notifications : sobres, personnalisés avec le prénom et les projets. */
object Messages {
    fun conscious(ctx: Context, minutes: Int, app: String): String {
        val name = Store.getName(ctx)
        val p = if (name.isBlank()) "" else "$name, "
        val msg = if (minutes < 10) {
            "${p}tu es sur $app depuis $minutes minutes."
        } else {
            "${p}ça fait $minutes minutes que tu es sur $app. C'est peut-être le moment de poser le téléphone."
        }
        return msg.replaceFirstChar { it.uppercase() }
    }

    fun build(ctx: Context): String {
        val name = Store.getName(ctx)
        val p = if (name.isBlank()) "" else "$name, "
        val todos = Store.getTodos(ctx).filter { !it.done }

        val msg = if (todos.isNotEmpty() && (0..99).random() < 70) {
            val task = todos.random().text.trim().replaceFirstChar { it.lowercase() }
            listOf(
                "${p}tu as arrêté de scroller. Et si tu avançais sur : $task ?",
                "${p}ton projet t'attend : $task.",
                "${p}c'est le bon moment pour : $task."
            ).random()
        } else {
            listOf(
                "${p}tu viens d'éviter un scroll.",
                "${p}une heure de scroll, c'est une heure de moins sur ton projet.",
                "${p}ton temps vaut mieux qu'un fil sans fin.",
                "${p}ce que tu construis compte plus que ce que tu regardes."
            ).random()
        }
        return msg.replaceFirstChar { it.uppercase() }
    }
}
