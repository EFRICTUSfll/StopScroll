package com.stopscroll.app

import android.accessibilityservice.AccessibilityService
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.app.NotificationCompat

class BlockerService : AccessibilityService() {

    companion object {
        const val CHANNEL_ID = "stopscroll_channel"

        // Mode focus : délai minimum entre deux notifications (le blocage reste immédiat)
        const val NOTIF_COOLDOWN_MS = 30_000L

        // true = bloque aussi Snap Spotlight (mode focus)
        const val BLOCK_SNAP_SPOTLIGHT = false

        // Mode conscient : rappels après 5 min puis 25 min sur TikTok
        const val CONSCIOUS_FIRST_MS = 5 * 60_000L
        const val CONSCIOUS_SECOND_MS = 25 * 60_000L
        const val CONSCIOUS_CHECK_MS = 10_000L      // fréquence de vérification
        const val SESSION_GRACE_MS = 2 * 60_000L    // pause tolérée avant de remettre à zéro

        val TIKTOK_PACKAGES = setOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill")
        const val INSTAGRAM = "com.instagram.android"
        const val SNAPCHAT = "com.snapchat.android"
    }

    private var lastBlockTime = 0L
    private var lastNotifTime = 0L
    private var lastDiagTime = 0L

    // Suivi de session TikTok (mode conscient)
    private val handler = Handler(Looper.getMainLooper())
    private var tiktokStart = 0L
    private var tiktokLastSeen = 0L
    private var sent5 = false
    private var sent25 = false

    private val tick = object : Runnable {
        override fun run() {
            try {
                checkConscious()
            } catch (e: Exception) {
                // on ne plante jamais le service
            }
            handler.postDelayed(this, CONSCIOUS_CHECK_MS)
        }
    }

    override fun onServiceConnected() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Motivation", NotificationManager.IMPORTANCE_HIGH)
        )
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        super.onDestroy()
    }

    // ---------------- Mode conscient ----------------

    private fun resetSession() {
        tiktokStart = 0L
        tiktokLastSeen = 0L
        sent5 = false
        sent25 = false
    }

    private fun checkConscious() {
        if (Store.getMode(this) != Modes.CONSCIOUS) {
            resetSession()
            return
        }
        if (!UsageStatsHelper.hasPermission(this)) return

        val now = System.currentTimeMillis()
        val fg = AppUsageProvider.currentForeground(this)

        if (fg != null && fg in TIKTOK_PACKAGES) {
            if (tiktokStart == 0L) {
                tiktokStart = now
                sent5 = false
                sent25 = false
            }
            tiktokLastSeen = now
            val elapsed = now - tiktokStart
            val minutes = (elapsed / 60_000L).toInt()

            if (!sent5 && elapsed >= CONSCIOUS_FIRST_MS) {
                sent5 = true
                notify(Messages.conscious(this, minutes), 2)
            }
            if (!sent25 && elapsed >= CONSCIOUS_SECOND_MS) {
                sent25 = true
                notify(Messages.conscious(this, minutes), 2)
            }
        } else if (tiktokStart != 0L && now - tiktokLastSeen > SESSION_GRACE_MS) {
            resetSession()
        }
    }

    // ---------------- Mode focus ----------------

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        if (Store.getMode(this) == Modes.CONSCIOUS) return   // aucun blocage en mode conscient
        if (Store.isUnlocked(this)) return                   // déblocage d'urgence actif

        when {
            pkg in TIKTOK_PACKAGES -> block(goHome = true)
            pkg == INSTAGRAM -> handleInstagram(event)
            pkg == SNAPCHAT && BLOCK_SNAP_SPOTLIGHT -> handleSnap()
        }
    }

    private fun handleInstagram(event: AccessibilityEvent) {
        val root = rootInActiveWindow ?: return

        if (Store.diagEnabled(this)) recordDiag(root)

        // 1) Scroll dans le lecteur de reels plein écran (ex. reel reçu en message) → bloque
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            val src = event.source?.viewIdResourceName ?: ""
            if (src.endsWith("clips_viewer_view_pager")) {
                block(goHome = false)
                return
            }
        }

        // 2) Onglet Reels sélectionné → bloque. Fil d'actu et messages restent libres.
        if (root.isReelsTabSelected()) block(goHome = false)
    }

    private fun handleSnap() {
        val root = rootInActiveWindow ?: return
        val spotlight = root.findAccessibilityNodeInfosByText("Spotlight").any { it.isSelected }
        if (spotlight) block(goHome = false)
    }

    private fun block(goHome: Boolean) {
        val now = System.currentTimeMillis()
        if (now - lastBlockTime < 3000) return
        lastBlockTime = now

        performGlobalAction(if (goHome) GLOBAL_ACTION_HOME else GLOBAL_ACTION_BACK)
        BlockStats.increment(this)

        if (now - lastNotifTime >= NOTIF_COOLDOWN_MS) {
            lastNotifTime = now
            notify(Messages.build(this), 1)
        }
    }

    private fun notify(text: String, id: Int) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val n = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("StopScroll")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        nm.notify(id, n)
    }

    // ---------------- Détection ----------------

    private fun AccessibilityNodeInfo.isReelsTabSelected(depth: Int = 0): Boolean {
        if (depth > 25) return false
        val id = viewIdResourceName ?: ""
        val desc = contentDescription?.toString()?.trim()?.lowercase() ?: ""
        if (isSelected && (id.endsWith("clips_tab") || desc == "reels" || desc == "reel")) return true
        for (i in 0 until childCount) {
            val child = getChild(i) ?: continue
            if (child.isReelsTabSelected(depth + 1)) return true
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
        if (id != null && listOf("tab", "clips", "direct", "viewer", "feed").any { id.contains(it) }) {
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
