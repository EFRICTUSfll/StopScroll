package com.stopscroll.app

import android.accessibilityservice.AccessibilityService
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.app.NotificationCompat

class BlockerService : AccessibilityService() {

    companion object {
        const val CHANNEL_ID = "stopscroll_channel"

        // Délai minimum entre deux notifications (le blocage, lui, reste immédiat)
        const val NOTIF_COOLDOWN_MS = 30_000L

        // true = bloque aussi Snap Spotlight
        const val BLOCK_SNAP_SPOTLIGHT = false

        // On cherche des morceaux de noms d'IDs (plus robuste aux changements d'Instagram)
        const val IG_REELS_ID_PART = "clips_viewer"
        const val IG_DM_ID_PART = "direct_thread"

        val TIKTOK_PACKAGES = setOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill")
        const val INSTAGRAM = "com.instagram.android"
        const val SNAPCHAT = "com.snapchat.android"
    }

    private val quotes = listOf(
        "Tu me remercieras quand tu auras réussi 💪",
        "Ta réussite vaut mieux qu'une heure de scroll 🚀",
        "Chaque minute gagnée est une compétence en plus 🧠",
        "Le futur toi te regarde. Fais-lui plaisir 🔥",
        "Pose le téléphone, construis quelque chose 🛠️",
        "Les rêves ne se réalisent pas en scrollant ✨"
    )

    private var lastBlockTime = 0L
    private var lastNotifTime = 0L
    private var cameFromDm = false

    override fun onServiceConnected() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Motivation", NotificationManager.IMPORTANCE_HIGH)
        )
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        when {
            pkg in TIKTOK_PACKAGES -> block(goHome = true)
            pkg == INSTAGRAM -> handleInstagram(event)
            pkg == SNAPCHAT && BLOCK_SNAP_SPOTLIGHT -> handleSnap()
        }
    }

    private fun handleInstagram(event: AccessibilityEvent) {
        val root = rootInActiveWindow ?: return
        val inReels = root.hasIdContaining(IG_REELS_ID_PART)

        if (!inReels) {
            cameFromDm = root.hasIdContaining(IG_DM_ID_PART)
            return
        }

        if (!cameFromDm) {
            block(goHome = false)
        } else if (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            cameFromDm = false
            block(goHome = false)
        }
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
            notify(quotes.random())
        }
    }

    private fun notify(text: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val n = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("StopScroll")
            .setContentText(text)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        nm.notify(1, n)
    }

    private fun AccessibilityNodeInfo.hasIdContaining(part: String, depth: Int = 0): Boolean {
        if (depth > 25) return false
        if (viewIdResourceName?.contains(part) == true) return true
        for (i in 0 until childCount) {
            val child = getChild(i) ?: continue
            if (child.hasIdContaining(part, depth + 1)) return true
        }
        return false
    }

    override fun onInterrupt() {}
}
