package com.stopscroll.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

data class TodoItem(val text: String, val done: Boolean)

object Modes {
    const val FOCUS = "focus"

    /** Pause journalière : un temps libre par jour dans les apps bloquées (remplace l'ancien mode conscient). */
    const val DAILY = "daily"
}

object Store {
    const val UNLOCK_MINUTES = 10   // durée du déblocage d'urgence

    /** Durée du blocage qui suit l'arrêt du réveil. */
    const val WAKE_BLOCK_MINUTES = 15

    /** Nombre maximum d'apps qu'on peut retirer de la liste de blocage par jour. */
    const val MAX_REMOVALS_PER_DAY = 2

    private fun p(ctx: Context) = ctx.getSharedPreferences("stopscroll_store", Context.MODE_PRIVATE)

    // ---- Prénom ----
    fun getName(ctx: Context): String = p(ctx).getString("name", "") ?: ""
    fun setName(ctx: Context, name: String) = p(ctx).edit().putString("name", name.trim()).apply()

    // ---- Mode : focus ou pause journalière ("" = pas encore choisi) ----
    fun getMode(ctx: Context): String {
        val prefs = p(ctx)
        val m = prefs.getString("mode", "") ?: ""
        // Migration : l'ancien mode conscient devient la pause journalière
        if (m == "conscious") {
            prefs.edit().putString("mode", Modes.DAILY).apply()
            return Modes.DAILY
        }
        return m
    }

    fun setMode(ctx: Context, mode: String) = p(ctx).edit().putString("mode", mode).apply()

    // ---- Pause journalière : durée quotidienne choisie (minutes) ----
    val DAILY_PAUSE_OPTIONS = listOf(30, 45, 60, 90)

    fun dailyPauseMinutes(ctx: Context): Int {
        val v = p(ctx).getInt("daily_pause_min", 60)
        return if (v in DAILY_PAUSE_OPTIONS) v else 60
    }

    fun setDailyPauseMinutes(ctx: Context, m: Int) = p(ctx).edit().putInt("daily_pause_min", m).apply()

    /** Une seule notification de fin de temps libre par jour (et par durée choisie). */
    fun dailyEndNotified(ctx: Context): String = p(ctx).getString("daily_end_notified", "") ?: ""
    fun setDailyEndNotified(ctx: Context, key: String) = p(ctx).edit().putString("daily_end_notified", key).apply()

    // ---- Réveil ----
    fun alarmEnabled(ctx: Context): Boolean = p(ctx).getBoolean("alarm_on", false)
    fun setAlarmEnabled(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("alarm_on", on).apply()
    fun alarmHour(ctx: Context): Int = p(ctx).getInt("alarm_h", 7)
    fun alarmMinute(ctx: Context): Int = p(ctx).getInt("alarm_m", 0)
    fun setAlarmTime(ctx: Context, h: Int, m: Int) = p(ctx).edit().putInt("alarm_h", h).putInt("alarm_m", m).apply()

    /** Adresse de la sonnerie choisie, "" = sonnerie d'alarme par défaut du téléphone. */
    fun alarmSound(ctx: Context): String = p(ctx).getString("alarm_sound", "") ?: ""
    fun setAlarmSound(ctx: Context, uri: String) = p(ctx).edit().putString("alarm_sound", uri).apply()

    // ---- Blocage de 15 min après l'arrêt du réveil ----
    fun startWakeBlock(ctx: Context) {
        p(ctx).edit().putLong("wake_until", System.currentTimeMillis() + WAKE_BLOCK_MINUTES * 60_000L).commit()
    }

    fun wakeBlockRemainingMs(ctx: Context): Long =
        (p(ctx).getLong("wake_until", 0L) - System.currentTimeMillis()).coerceAtLeast(0L)

    fun isWakeBlockActive(ctx: Context): Boolean = wakeBlockRemainingMs(ctx) > 0L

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

    // ---- Type de blocage par app ----
    // Apps connues (Instagram, YouTube…) : blocage partiel (Reels, Shorts…) par défaut,
    // ou application entière si l'utilisateur le choisit.
    fun isFullBlock(ctx: Context, id: String): Boolean = p(ctx).getBoolean("full_$id", false)
    fun setFullBlock(ctx: Context, id: String, full: Boolean) =
        p(ctx).edit().putBoolean("full_$id", full).apply()

    // Apps ajoutées depuis le téléphone : entières par défaut, ou seulement une section
    // (nom de l'onglet, par exemple « Clips »).
    fun sectionKeyword(ctx: Context, pkg: String): String = p(ctx).getString("section_$pkg", "") ?: ""
    fun setSectionKeyword(ctx: Context, pkg: String, keyword: String) =
        p(ctx).edit().putString("section_$pkg", keyword.trim()).apply()

    // ---- Retraits d'apps (limités par jour) ----
    // Ajouter ou remettre une app : illimité et sans pub.
    // En retirer une : pub obligatoire, et 2 fois par jour maximum.
    // Pendant le blocage du réveil, aucun retrait n'est possible.
    fun removalsToday(ctx: Context): Int {
        val prefs = p(ctx)
        return if (prefs.getString("removal_day", "") == LocalDate.now().toString())
            prefs.getInt("removal_count", 0)
        else 0
    }

    fun removalsLeft(ctx: Context): Int {
        if (isWakeBlockActive(ctx)) return 0
        return (MAX_REMOVALS_PER_DAY - removalsToday(ctx)).coerceAtLeast(0)
    }

    fun recordRemoval(ctx: Context) {
        val n = removalsToday(ctx) + 1
        p(ctx).edit()
            .putString("removal_day", LocalDate.now().toString())
            .putInt("removal_count", n)
            .apply()
    }

    // ---- Objectif quotidien (minutes) ----
    fun hasGoal(ctx: Context): Boolean = p(ctx).contains("goal_min")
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
    /** Rappel après une longue session dans une app bloquée, pendant la pause journalière. */
    fun sessionReminder(ctx: Context, minutes: Int, app: String, remainingMs: Long): String {
        val name = Store.getName(ctx)
        val p = if (name.isBlank()) "" else "$name, "
        val msg = "${p}ça fait $minutes minutes que tu es sur $app : tu es en train de scroller. " +
            "Il te reste ${formatDuration(remainingMs)} de temps libre aujourd'hui."
        return msg.replaceFirstChar { it.uppercase() }
    }

    fun build(ctx: Context): String {
        val name = Store.getName(ctx)
        val p = if (name.isBlank()) "" else "$name, "
        val todos = Store.getTodos(ctx).filter { !it.done }

        val msg = if (todos.isNotEmpty() && (0..99).random() < 70) {
            val task = todos.random().text.trim().replaceFirstChar { it.lowercase() }
            listOf(
                "${p}ton projet t'attend : $task.",
                "${p}c'est le bon moment pour $task.",
                "${p}au lieu de scroller, va $task.",
                "${p}tu avais prévu de $task."
            ).random()
        } else {
            listOf(
                "${p}le scroll attendra, ton projet non.",
                "${p}une heure de scroll, c'est une heure en moins pour ton projet.",
                "${p}tu avais mieux à faire que ça.",
                "${p}ton premier client vaut mieux qu'un like.",
                "${p}chaque minute reprise est une minute pour ton projet."
            ).random()
        }
        return msg.replaceFirstChar { it.uppercase() }
    }
}
