package com.stopscroll.app

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class BlockerService : AccessibilityService() {

    companion object {
        const val NOTIF_COOLDOWN_MS = 30_000L
        const val CONSCIOUS_FIRST_MS = 5 * 60_000L
        const val CONSCIOUS_SECOND_MS = 10 * 60_000L
        const val CONSCIOUS_CHECK_MS = 10_000L
        const val SESSION_GRACE_MS = 2 * 60_000L

        const val INSTAGRAM = "com.instagram.android"
        const val SNAPCHAT = "com.snapchat.android"
        const val YOUTUBE = "com.google.android.youtube"
        const val FACEBOOK = "com.facebook.katana"
    }

    private var lastBlockTime = 0L
    private var lastNotifTime = 0L
    private var lastDiagTime = 0L
    private var lastScanTime = 0L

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

    private val handler = Handler(Looper.getMainLooper())
    private var sessionPkg: String? = null
    private var sessionStart = 0L
    private var sessionLastSeen = 0L
    private var sent5 = false
    private var sent25 = false

    private val tick = object : Runnable {
        override fun run() {
            try {
                checkConscious()
                ReportScheduler.sendIfDue(this@BlockerService)
            } catch (e: Exception) {
            }
            handler.postDelayed(this, CONSCIOUS_CHECK_MS)
        }
    }

    override fun onServiceConnected() {
        Notifier.ensureChannels(this)
        ReportScheduler.schedule(this)
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        super.onDestroy()
    }

    // ---------------- Mode conscient ----------------

    private fun resetSession() {
        sessionPkg = null
        sessionStart = 0L
        sessionLastSeen = 0L
        sent5 = false
        sent25 = false
    }

    private fun onConsciousEnded() {
        Notifier.send(this, Notifier.ID_CONSCIOUS, "Le mode conscient est terminé. Retour au mode focus.")
        if (UsageStatsHelper.hasPermission(this)) {
            val fg = AppUsageProvider.currentForeground(this)
            if (fg != null && fg in config().fullPackages) block(goHome = true)
        }
    }

    private fun checkConscious() {
        val mode = Store.getMode(this)
        if (Store.consumeReverted(this)) {
            resetSession()
            onConsciousEnded()
        }
        if (mode != Modes.CONSCIOUS) {
            resetSession()
            return
        }
        if (!UsageStatsHelper.hasPermission(this)) return

        val now = System.currentTimeMillis()
        val fg = AppUsageProvider.currentForeground(this)
        val targets = config().fullPackages

        if (fg != null && fg in targets) {
            if (fg != sessionPkg) {
                resetSession()
                sessionPkg = fg
                sessionStart = now
            }
            sessionLastSeen = now
            val elapsed = now - sessionStart
            val minutes = (elapsed / 60_000L).toInt()
            val label = AppUsageProvider.labelOf(this, fg)

            if (!sent5 && elapsed >= CONSCIOUS_FIRST_MS) {
                sent5 = true
                Notifier.send(this, Notifier.ID_CONSCIOUS, Messages.conscious(this, minutes, label))
            }
            if (!sent25 && elapsed >= CONSCIOUS_SECOND_MS) {
                sent25 = true
                Notifier.send(this, Notifier.ID_CONSCIOUS, Messages.conscious(this, minutes, label))
            }
        } else if (sessionPkg != null && now - sessionLastSeen > SESSION_GRACE_MS) {
            resetSession()
        }
    }

    // ---------------- Mode focus ----------------

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        val c = config()
        if (pkg !in c.watched) return
        if (Store.getMode(this) == Modes.CONSCIOUS) return
        if (Store.isUnlocked(this)) return

        when {
            pkg in c.fullPackages -> block(goHome = true)
            pkg == INSTAGRAM && c.instagram -> handleInstagram(event, c.instagramStories)
            pkg == SNAPCHAT && c.snapSpotlight -> handleSnap()
            pkg == YOUTUBE && c.youtubeShorts -> handleYoutube()
            pkg == FACEBOOK && c.facebookReels -> handleFacebook()
        }
    }

    /**
     * Instagram : seuls l'onglet Reels de la barre du bas et le défilement dans le lecteur
     * de Reels sont bloqués. Messages, profils, recherche et fil restent accessibles.
     * (Avant, l'onglet « Reels » d'un profil ou de la recherche déclenchait le blocage.)
     */
    private fun handleInstagram(event: AccessibilityEvent, stories: Boolean) {
        val root = rootInActiveWindow ?: return
        if (Store.diagEnabled(this)) recordDiag(root)

        if (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            val src = event.source?.viewIdResourceName ?: ""
            if (src.endsWith("clips_viewer_view_pager")) {
                block(goHome = false)
                return
            }
        }

        if (root.isReelsTabSelected(inTabBar = false)) {
            block(goHome = false)
            return
        }

        // Stories (expérimental) : dans Instagram, le lecteur de stories s'appelle « reel_viewer »
        if (stories && shouldScan() && root.isStoryViewer()) block(goHome = false)
    }

    private fun handleSnap() {
        val root = rootInActiveWindow ?: return
        if (Store.diagEnabled(this)) recordDiag(root)
        val spotlight = root.findAccessibilityNodeInfosByText("Spotlight").any { it.isSelected }
        if (spotlight) block(goHome = false)
    }

    private fun handleYoutube() {
        if (!shouldScan()) return
        val root = rootInActiveWindow ?: return
        if (Store.diagEnabled(this)) recordDiag(root)
        if (root.isShortsSurface()) block(goHome = false)
    }

    private fun handleFacebook() {
        if (!shouldScan()) return
        val root = rootInActiveWindow ?: return
        if (Store.diagEnabled(this)) recordDiag(root)
        if (root.isFacebookReelsTab()) block(goHome = false)
    }

    private fun shouldScan(): Boolean {
        val now = System.currentTimeMillis()
        if (now - lastScanTime < 400) return false
        lastScanTime = now
        return true
    }

    private fun block(goHome: Boolean) {
        val now = System.currentTimeMillis()
        if (now - lastBlockTime < 3000) return
        lastBlockTime = now

        performGlobalAction(if (goHome) GLOBAL_ACTION_HOME else GLOBAL_ACTION_BACK)
        BlockStats.increment(this)

        if (now - lastNotifTime >= NOTIF_COOLDOWN_MS) {
            lastNotifTime = now
            Notifier.send(this, Notifier.ID_BLOCK, Messages.build(this))
        }
    }

    // ---------------- Détection ----------------

    /** Onglet Reels de la barre de navigation du bas uniquement (visible et sélectionné). */
    private fun AccessibilityNodeInfo.isReelsTabSelected(inTabBar: Boolean, depth: Int = 0): Boolean {
        if (depth > 25) return false
        val id = viewIdResourceName ?: ""
        val bar = inTabBar || id.contains("tab_bar") || id.contains("bottom_navigation")
        if (isSelected && isVisibleToUser) {
            if (id.endsWith("clips_tab")) return true
            val desc = contentDescription?.toString()?.trim()?.lowercase() ?: ""
            if (bar && (desc == "reels" || desc == "reel")) return true
        }
        for (i in 0 until childCount) {
            val child = getChild(i) ?: continue
            if (child.isReelsTabSelected(bar, depth + 1)) return true
        }
        return false
    }

    private fun AccessibilityNodeInfo.isStoryViewer(depth: Int = 0): Boolean {
        if (depth > 12) return false
        val id = viewIdResourceName ?: ""
        if (isVisibleToUser && id.contains("reel_viewer")) return true
        for (i in 0 until childCount) {
            val child = getChild(i) ?: continue
            if (child.isStoryViewer(depth + 1)) return true
        }
        return false
    }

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

    // ---------------- Diagnostic ----------------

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
