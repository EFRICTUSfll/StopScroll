package com.stopscroll.app

import android.content.Context

/** Type de blocage appliqué à une app. */
enum class Rule { INSTAGRAM, SNAP_SPOTLIGHT, YOUTUBE_SHORTS, FACEBOOK_REELS, FULL }

data class BlockableApp(
    val id: String,
    val name: String,
    val emoji: String,
    val packages: Set<String>,
    val rule: Rule,
    val description: String
)

/** Configuration de blocage, lue par le service (mise en cache). */
class BlockConfig(
    val fullPackages: Set<String>,
    val instagram: Boolean,
    val snapSpotlight: Boolean,
    val youtubeShorts: Boolean,
    val facebookReels: Boolean,
    val watched: Set<String>
)

object BlockCatalog {

    const val FULL_TEXT = "Application entièrement bloquée"

    val apps = listOf(
        BlockableApp(
            "instagram", "Instagram", "📸", setOf("com.instagram.android"), Rule.INSTAGRAM,
            "Reels bloqués • messages, fil et stories restent libres"
        ),
        BlockableApp(
            "tiktok", "TikTok", "🎵",
            setOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill"), Rule.FULL, FULL_TEXT
        ),
        BlockableApp(
            "snapchat", "Snapchat", "👻", setOf("com.snapchat.android"), Rule.SNAP_SPOTLIGHT,
            "Spotlight bloqué • chats et snaps restent libres"
        ),
        BlockableApp(
            "youtube", "YouTube", "▶️", setOf("com.google.android.youtube"), Rule.YOUTUBE_SHORTS,
            "Shorts bloqués • vidéos normales libres"
        ),
        BlockableApp(
            "facebook", "Facebook", "👍", setOf("com.facebook.katana"), Rule.FACEBOOK_REELS,
            "Reels bloqués • fil d'actu libre (Messenger n'est pas touché)"
        ),
        BlockableApp("x", "X (Twitter)", "🐦", setOf("com.twitter.android"), Rule.FULL, FULL_TEXT),
        BlockableApp("reddit", "Reddit", "👽", setOf("com.reddit.frontpage"), Rule.FULL, FULL_TEXT),
        BlockableApp("pinterest", "Pinterest", "📌", setOf("com.pinterest"), Rule.FULL, FULL_TEXT)
    )

    /** Choix par défaut = comportement des versions précédentes. */
    val DEFAULT_IDS = setOf("instagram", "tiktok")

    private val PROTECTED = listOf(
        "com.android.settings", "com.android.systemui", "com.android.phone",
        "com.android.dialer", "com.google.android.dialer", "com.samsung.android.dialer"
    )

    /** Apps qu'on ne laisse jamais bloquer (sinon on ne pourrait plus désactiver le service). */
    fun isProtected(pkg: String, ctx: Context): Boolean =
        pkg == ctx.packageName || PROTECTED.any { pkg.startsWith(it) }

    fun selectedApps(ctx: Context): List<BlockableApp> {
        val ids = Store.blockedIds(ctx)
        val fromCatalog = apps.filter { it.id in ids }
        val custom = Store.customBlocked(ctx).map {
            BlockableApp("custom:$it", AppUsageProvider.labelOf(ctx, it), "🚫", setOf(it), Rule.FULL, FULL_TEXT)
        }
        return fromCatalog + custom
    }

    fun load(ctx: Context): BlockConfig {
        val sel = selectedApps(ctx)
        val full = HashSet<String>()
        val watched = HashSet<String>()
        sel.forEach {
            watched.addAll(it.packages)
            if (it.rule == Rule.FULL) full.addAll(it.packages)
        }
        return BlockConfig(
            fullPackages = full,
            instagram = sel.any { it.rule == Rule.INSTAGRAM },
            snapSpotlight = sel.any { it.rule == Rule.SNAP_SPOTLIGHT },
            youtubeShorts = sel.any { it.rule == Rule.YOUTUBE_SHORTS },
            facebookReels = sel.any { it.rule == Rule.FACEBOOK_REELS },
            watched = watched
        )
    }
}
