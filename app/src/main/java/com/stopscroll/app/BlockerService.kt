package com.stopscroll.app

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class BlockerService : AccessibilityService() {

    companion object {
        // Délai minimum entre deux notifications de blocage (le blocage reste immédiat)
        const val NOTIF_COOLDOWN_MS = 30_000L

        // Pause journalière : rappel après 10 min consécutives dans une app ciblée (puis à 20 min)
        const val SESSION_REMINDER_MS = 10 * 60_000L
        const val CHECK_MS = 15_000L                // fréquence de vérification (batterie)
        const val SESSION_GRACE_MS = 2 * 60_000L    // pause tolérée avant de remettre la session à zéro

        // Analyse de l'écran : au plus une fois toutes les 600 ms (batterie)
        const val SCAN_INTERVAL_MS = 600L

        const val INSTAGRAM = "com.instagram.android"
        const val SNAPCHAT = "com.snapchat.android"
        const val YOUTUBE = "com.google.android.youtube"
        const val FACEBOOK = "com.facebook.katana"
    }

    private var lastBlockTime = 0L
    private var lastNotifTime = 0L
    private var lastDiagTime = 0L
    private var lastScanTime = 0L

    // Configuration lue dans les réglages (rafraîchie toutes les 3 s)
    private var cfg: BlockConfig? = null
    private var cfgAt = 0L

    private fun config(): BlockConfig {
        val now = System.currentTimeMillis()
        val c = cfg
        if (c != null && now - cfgAt < 3000) return c
        val fresh = BlockCatalog.load(this)
        cfg = fresh
        cfgAt = now
        return fresh
    }

    // Suivi de session (pause journalière)
    private val handler = Handler(Looper.getMainLooper())
    private var sessionPkg: String? = null
    private var sessionStart = 0L
    private var sessionLastSeen = 0L
    private var randomAtMs = 0L
    private var randomSent = false
    private var reminders = 0

    private val tick = object : Runnable {
        override fun run() {
            try {
                checkDailyPause()
                ReportScheduler.sendIfDue(this@BlockerService)
            } catch (e: Exception) {
                // on ne plante jamais le service
            }
            handler.postDelayed(this, CHECK_MS)
        }
    }

    override fun onServiceConnected() {
        Notifier.ensureChannels(this)
        ReportScheduler.schedule(this)
        AlarmScheduler.schedule(this)
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        super.onDestroy()
    }

    // ---------------- Pause journalière ----------------

    private fun resetSession() {
        sessionPkg = null
        sessionStart = 0L
        sessionLastSeen = 0L
        randomAtMs = 0L
        randomSent = false
        reminders = 0
    }

    /**
     * Toutes les 15 s : fin du temps libre, rappel après 10 min consécutives, rappel aléatoire de
     * l'objectif (une fois par session, entre 3 et 8 min).
     */
    private fun checkDailyPause() {
        if (Store.getMode(this) != Modes.DAILY || Store.isWakeBlockActive(this) ||
            !UsageStatsHelper.hasPermission(this)
        ) {
            resetSession()
            return
        }
        val now = System.currentTimeMillis()
        val state = DailyPause.state(this, maxAgeMs = 5_000L)
        val fg = AppUsageProvider.currentForeground(this)
        val targets = config().watched

        if (state.exhausted) {
            DailyPause.notifyEndIfNeeded(this, state)
            resetSession()
            if (fg != null && fg in config().fullPackages) block(goHome = true)
            return
        }

        if (fg != null && fg in targets) {
            if (fg != sessionPkg) {
                resetSession()
                sessionPkg = fg
                sessionStart = now
                randomAtMs = (3..8).random() * 60_000L
            }
            sessionLastSeen = now
            val elapsed = now - sessionStart
            val label = AppUsageProvider.labelOf(this, fg)

            if (!randomSent && elapsed >= randomAtMs) {
                randomSent = true
                Notifier.send(this, DailyPause.NOTIF_SESSION, Messages.build(this))
            }
            if (reminders < 2 && elapsed >= SESSION_REMINDER_MS * (reminders + 1)) {
                reminders++
                val minutes = (elapsed / 60_000L).toInt()
                Notifier.send(
                    this, DailyPause.NOTIF_SESSION,
                    Messages.sessionReminder(this, minutes, label, state.remainingMs)
                )
            }
        } else if (sessionPkg != null && now - sessionLastSeen > SESSION_GRACE_MS) {
            resetSession()
        }
    }

    // ---------------- Blocage ----------------

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        if (event.eventType == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) return
        // Sans accord explicite (écran de divulgation), aucune analyse d'écran
        if (!Consent.hasAccessibility(this)) return
        val c = config()
        if (pkg !in c.watched) return                         // app non choisie : on ignore

        // Blocage de 15 min après le réveil : toutes les apps ciblées sont bloquées entièrement,
        // rien ne le suspend (ni pause journalière, ni pause d'urgence)
        if (Store.isWakeBlockActive(this)) {
            block(goHome = true)
            return
        }

        // Pause journalière : tant que le temps libre du jour n'est pas épuisé, les apps sont accessibles
        if (Store.getMode(this) == Modes.DAILY) {
            val st = DailyPause.state(this)
            if (!st.exhausted) return
            DailyPause.notifyEndIfNeeded(this, st)
        }

        if (Store.isUnlocked(this)) return                    // pause d'urgence active

        when {
            pkg in c.fullPackages -> block(goHome = true)
            pkg == INSTAGRAM && c.instagram -> handleInstagram(event)
            pkg == SNAPCHAT && c.snapSpotlight -> handleSnap()
            pkg == YOUTUBE && c.youtubeShorts -> handleYoutube()
            pkg == FACEBOOK && c.facebookReels -> handleFacebook()
            c.sections.containsKey(pkg) -> handleSection(c.sections.getValue(pkg))
        }
    }

    /**
     * Instagram : seuls les Reels sont bloqués. Messages, profils, recherche et fil restent libres.
     *  - onglet Reels de la barre du bas → on renvoie vers le fil ;
     *  - reel ouvert en plein écran (depuis un message, un profil…) : on peut le regarder,
     *    mais passer au suivant est bloqué.
     */
    private fun handleInstagram(event: AccessibilityEvent) {
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            val src = event.source?.viewIdResourceName ?: ""
            if (src.endsWith("clips_viewer_view_pager")) {
                block(goHome = false)
                return
            }
        }

        if (!shouldScan()) return
        val root = rootInActiveWindow ?: return
        if (BuildConfig.DEBUG && Store.diagEnabled(this)) recordDiag(root)

        if (root.isReelsTabSelected(resources.displayMetrics.heightPixels)) {
            block(goHome = false) { clickInstagramFeed(root) }
        }
    }

    /** Ramène sur le fil d'actualité en touchant l'onglet d'accueil d'Instagram. */
    private fun clickInstagramFeed(root: AccessibilityNodeInfo): Boolean {
        val tab = root.findAccessibilityNodeInfosByViewId("$INSTAGRAM:id/feed_tab").firstOrNull()
            ?: return false
        var n: AccessibilityNodeInfo? = tab
        var depth = 0
        while (n != null && depth < 4) {
            if (n.isClickable && n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            n = n.parent
            depth++
        }
        return false
    }

    private fun handleSnap() {
        if (!shouldScan()) return
        val root = rootInActiveWindow ?: return
        if (BuildConfig.DEBUG && Store.diagEnabled(this)) recordDiag(root)
        val spotlight = root.findAccessibilityNodeInfosByText("Spotlight").any { it.isSelected }
        if (spotlight) block(goHome = false)
    }

    private fun handleYoutube() {
        if (!shouldScan()) return
        val root = rootInActiveWindow ?: return
        if (BuildConfig.DEBUG && Store.diagEnabled(this)) recordDiag(root)
        if (root.isShortsSurface()) block(goHome = false)
    }

    private fun handleFacebook() {
        if (!shouldScan()) return
        val root = rootInActiveWindow ?: return
        if (BuildConfig.DEBUG && Store.diagEnabled(this)) recordDiag(root)
        if (root.isFacebookReelsTab()) block(goHome = false)
    }

    /** Apps ajoutées depuis le téléphone : blocage d'une seule section (onglet) choisie par l'utilisateur. */
    private fun handleSection(keyword: String) {
        if (!shouldScan()) return
        val root = rootInActiveWindow ?: return
        if (root.hasSelectedNamed(keyword.trim().lowercase())) block(goHome = false)
    }

    /** Évite de parcourir l'écran à chaque micro-événement (batterie). */
    private fun shouldScan(): Boolean {
        val now = System.currentTimeMillis()
        if (now - lastScanTime < SCAN_INTERVAL_MS) return false
        lastScanTime = now
        return true
    }

    /**
     * Bloque : retour, accueil, ou action personnalisée (redirect) qui renvoie true si elle a réussi.
     */
    private fun block(goHome: Boolean, redirect: (() -> Boolean)? = null) {
        val now = System.currentTimeMillis()
        if (now - lastBlockTime < 3000) return
        lastBlockTime = now

        val done = redirect?.invoke() ?: false
        if (!done) performGlobalAction(if (goHome) GLOBAL_ACTION_HOME else GLOBAL_ACTION_BACK)
        BlockStats.increment(this)

        if (now - lastNotifTime >= NOTIF_COOLDOWN_MS) {
            lastNotifTime = now
            Notifier.send(this, Notifier.ID_BLOCK, Messages.build(this))
        }
    }

    // ---------------- Détection ----------------

    /**
     * Onglet Reels de la barre du bas sélectionné. On ne se fie plus à n'importe quel élément
     * nommé « Reels » (l'onglet Reels d'un profil, par exemple) : seulement l'identifiant de l'onglet,
     * ou un élément « Reels » placé tout en bas de l'écran.
     */
    private fun AccessibilityNodeInfo.isReelsTabSelected(screenH: Int, depth: Int = 0): Boolean {
        if (depth > 25) return false
        if (isSelected) {
            val id = viewIdResourceName ?: ""
            if (id.endsWith("clips_tab")) return true
            val desc = contentDescription?.toString()?.trim()?.lowercase() ?: ""
            if (desc == "reels" || desc == "reel") {
                val r = Rect()
                getBoundsInScreen(r)
                if (r.top > screenH * 0.8f) return true
            }
        }
        for (i in 0 until childCount) {
            val child = getChild(i) ?: continue
            if (child.isReelsTabSelected(screenH, depth + 1)) return true
        }
        return false
    }

    /** YouTube : lecteur Shorts visible ou onglet Shorts sélectionné. */
    private fun AccessibilityNodeInfo.isShortsSurface(depth: Int = 0): Boolean {
        if (depth > 25) return false
        val id = viewIdResourceName ?: ""
        if (isVisibleToUser && (id.endsWith("reel_recycler") || id.endsWith("reel_player_page_container"))) {
            return true
        }
        val desc = contentDescription?.toString()?.trim()?.lowercase() ?: ""
        if (isSelected && desc == "shorts") return true
        for (i in 0 until childCount) {
            val child = getChild(i) ?: continue
            if (child.isShortsSurface(depth + 1)) return true
        }
        return false
    }

    /** Facebook : onglet Reels sélectionné. */
    private fun AccessibilityNodeInfo.isFacebookReelsTab(depth: Int = 0): Boolean {
        if (depth > 25) return false
        val desc = contentDescription?.toString()?.trim()?.lowercase() ?: ""
        if (isSelected && desc.startsWith("reels")) return true
        for (i in 0 until childCount) {
            val child = getChild(i) ?: continue
            if (child.isFacebookReelsTab(depth + 1)) return true
        }
        return false
    }

    /** Section choisie par l'utilisateur : un élément sélectionné dont le nom correspond. */
    private fun AccessibilityNodeInfo.hasSelectedNamed(keyword: String, depth: Int = 0): Boolean {
        if (keyword.isEmpty() || depth > 25) return false
        if (isSelected) {
            val desc = contentDescription?.toString()?.trim()?.lowercase() ?: ""
            val txt = text?.toString()?.trim()?.lowercase() ?: ""
            if (desc == keyword || txt == keyword || desc.startsWith(keyword) || txt.startsWith(keyword)) {
                return true
            }
        }
        for (i in 0 until childCount) {
            val child = getChild(i) ?: continue
            if (child.hasSelectedNamed(keyword, depth + 1)) return true
        }
        return false
    }

    // ---------------- Diagnostic (versions de développement uniquement) ----------------

    private fun recordDiag(root: AccessibilityNodeInfo) {
        val now = System.currentTimeMillis()
        if (now - lastDiagTime < 1500) return
        lastDiagTime = now

        val seen = Store.getDiag(this).lines().filter { it.isNotBlank() }.toMutableList()
        collectDiag(root, seen, 0)
        Store.setDiag(this, seen.joinToString("\n"))
    }

    private fun collectDiag(node: AccessibilityNodeInfo, out: MutableList<String>, depth: Int) {
        if (depth > 25 || out.size >= 120) return
        val id = node.viewIdResourceName
        if (id != null && listOf("tab", "clips", "direct", "viewer", "feed", "reel", "short").any { id.contains(it) }) {
            val line = "${id.substringAfter(":id/")} sel=${node.isSelected} desc=${node.contentDescription}"
            if (line !in out) out.add(line)
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectDiag(child, out, depth + 1)
        }
    }

    override fun onInterrupt() {}
}
