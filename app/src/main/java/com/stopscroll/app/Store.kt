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
    const val UNLOCK_MINUTES = 10   // durée du déblocage d'urgence

    private fun p(ctx: Context) = ctx.getSharedPreferences("stopscroll_store", Context.MODE_PRIVATE)

    // ---- Prénom ----
    fun getName(ctx: Context): String = p(ctx).getString("name", "") ?: ""
    fun setName(ctx: Context, name: String) = p(ctx).edit().putString("name", name.trim()).apply()

    // ---- Mode : focus ou conscient ("" = pas encore choisi) ----
    fun getMode(ctx: Context): String = p(ctx).getString("mode", "") ?: ""
    fun setMode(ctx: Context, mode: String) = p(ctx).edit().putString("mode", mode).apply()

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

    // ---- Objectif quotidien (minutes) ----
    fun goalMinutes(ctx: Context): Int = p(ctx).getInt("goal_min", 180)
    fun setGoalMinutes(ctx: Context, m: Int) = p(ctx).edit().putInt("goal_min", m).apply()

    // ---- Bilan du soir ----
    fun reportHour(ctx: Context): Int = p(ctx).getInt("report_hour", 21)
    fun setReportHour(ctx: Context, h: Int) = p(ctx).edit().putInt("report_hour", h).apply()
    fun lastReportDate(ctx: Context): String = p(ctx).getString("last_report", "") ?: ""
    fun setLastReportDate(ctx: Context, d: String) = p(ctx).edit().putString("last_report", d).apply()

    // ---- Moyenne de départ (point de comparaison depuis le début) ----
    fun baselineMs(ctx: Context): Long = p(ctx).getLong("baseline_ms", 0L)
    fun setBaselineMs(ctx: Context, ms: Long) = p(ctx).edit().putLong("baseline_ms", ms).apply()

    // ---- Diagnostic (pour régler la détection d'Instagram) ----
    fun diagEnabled(ctx: Context): Boolean = p(ctx).getBoolean("diag_on", false)
    fun setDiagEnabled(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("diag_on", on).apply()
    fun getDiag(ctx: Context): String = p(ctx).getString("diag", "") ?: ""
    fun setDiag(ctx: Context, s: String) = p(ctx).edit().putString("diag", s).apply()
}

/** Compteur de blocages, jour par jour. */
object BlockStats {
    const val MINUTES_PER_BLOCK = 5   // estimation : 1 blocage = 5 min gagnées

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

    /** Blocages des n derniers jours, du plus ancien à aujourd'hui. */
    fun lastDays(ctx: Context, n: Int = 7): List<Int> {
        val today = LocalDate.now()
        return (n - 1 downTo 0).map { p(ctx).getInt(key(today.minusDays(it.toLong())), 0) }
    }
}

fun formatMinutes(min: Int): String =
    if (min < 60) "$min min" else "${min / 60} h %02d".format(min % 60)

/** Messages des notifications : personnalisés avec le prénom et les projets. */
object Messages {
    /** Rappel simple du mode conscient. */
    fun conscious(ctx: Context, minutes: Int, app: String): String {
        val name = Store.getName(ctx)
        val p = if (name.isBlank()) "" else "$name, "
        val msg = if (minutes < 15) {
            "${p}tu es sur $app depuis $minutes minutes. Il y a mieux à faire 🙂"
        } else {
            "${p}ça fait $minutes minutes que tu es sur $app. Tu mérites mieux que ça ✋"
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
                "${p}tu as arrêté de scroll : va $task !",
                "${p}ton projet t'attend : $task. Passe à l'action 🚀",
                "${p}pendant que les autres scrollent, toi tu vas $task 💪",
                "${p}stop le scroll, c'est le moment de $task 🔥"
            ).random()
        } else {
            listOf(
                "${p}les entrepreneurs construisent pendant que les autres scrollent 🚀",
                "${p}ton futur business ne se lance pas tout seul 🛠️",
                "${p}une heure de scroll, c'est une heure de moins sur ton projet.",
                "${p}ton premier client vaut mieux qu'un like 💼",
                "${p}chaque minute gagnée, c'est une minute investie dans ta liberté 🔥",
                "${p}tu me remercieras quand tu auras réussi 💪",
                "${p}ta réussite vaut mieux qu'une heure de scroll."
            ).random()
        }
        return msg.replaceFirstChar { it.uppercase() }
    }
}
