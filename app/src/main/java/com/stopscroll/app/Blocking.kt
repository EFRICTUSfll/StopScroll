package com.stopscroll.app

import android.content.Context

/** Type de détection possible pour une app. */
enum class Rule { INSTAGRAM, SNAP_SPOTLIGHT, YOUTUBE_SHORTS, FACEBOOK_REELS, FULL }

/** Niveau de blocage choisi par l'utilisateur. */
enum class Level { FULL, PARTIAL, PARTIAL_STORIES }

data class BlockableApp(
    val id: String,
    val name: String,
    val packages: Set<String>,
    val rule: Rule,
    /** Nom de la partie bloquée en mode partiel (null = seul le blocage complet existe). */
    val partialLabel: String? = null,
    /** Ce qui reste libre en mode partiel. */
    val partialKeeps: String = "",
    val supportsStories: Boolean = false,
    val level: Level = Level.FULL
) {
    val emoji: String get() = ""
    val levels: List<Level>
        get() = when {
            partialLabel == null -> listOf(Level.FULL)
            supportsStories -> listOf(Level.PARTIAL, Level.PARTIAL_STORIES, Level.FULL)
            else -> listOf(Level.PARTIAL, Level.FULL)
        }

    fun levelName(l: Level): String = when (l) {
        Level.FULL -> "Toute l'app"
        Level.PARTIAL -> "$partialLabel"
        Level.PARTIAL_STORIES -> "$partialLabel + stories"
    }

    val description: String
        get() = when (level) {
            Level.FULL -> BlockCatalog.FULL_TEXT
            Level.PARTIAL -> "$partialLabel bloqués. $partialKeeps"
            Level.PARTIAL_STORIES -> "$partialLabel et stories bloqués (expérimental). Messages, profils et recherche libres."
        }
}

/** Configuration de blocage, lue par le service (mise en cache). */
class BlockConfig(
    val fullPackages: Set<String>,
    val instagram: Boolean,
    val instagramStories: Boolean,
    val snapSpotlight: Boolean,
    val youtubeShorts: Boolean,
    val facebookReels: Boolean,
    val watched: Set<String>
)

object BlockCatalog {

    const val FULL_TEXT = "Application entièrement bloquée."

    val apps = listOf(
        BlockableApp(
            "instagram", "Instagram", setOf("com.instagram.android"), Rule.INSTAGRAM,
            "Reels", "Messages, profils, recherche et fil restent libres.", supportsStories = true
        ),
        BlockableApp("tiktok", "TikTok", setOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill"), Rule.FULL),
        BlockableApp(
            "snapchat", "Snapchat", setOf("com.snapchat.android"), Rule.SNAP_SPOTLIGHT,
            "Spotlight", "Chats et snaps restent libres."
        ),
        BlockableApp(
            "youtube", "YouTube", setOf("com.google.android.youtube"), Rule.YOUTUBE_SHORTS,
            "Shorts", "Les vidéos classiques restent libres."
        ),
        BlockableApp(
            "facebook", "Facebook", setOf("com.facebook.katana"), Rule.FACEBOOK_REELS,
            "Reels", "Le fil reste libre."
        ),
        BlockableApp("x", "X", setOf("com.twitter.android"), Rule.FULL),
        BlockableApp("reddit", "Reddit", setOf("com.reddit.frontpage"), Rule.FULL),
        BlockableApp("pinterest", "Pinterest", setOf("com.pinterest"), Rule.FULL)
    )

    val DEFAULT_IDS = setOf("instagram", "tiktok")

    private val PROTECTED = listOf(
        "com.android.settings", "com.android.systemui", "com.android.phone",
        "com.android.dialer", "com.google.android.dialer", "com.samsung.android.dialer"
    )

    fun isProtected(pkg: String, ctx: Context): Boolean =
        pkg == ctx.packageName || PROTECTED.any { pkg.startsWith(it) }

    /** App du catalogue correspondant à un paquet installé (pour l'ajout depuis le téléphone). */
    fun catalogFor(pkg: String): BlockableApp? = apps.firstOrNull { pkg in it.packages }

    fun withLevel(ctx: Context, app: BlockableApp): BlockableApp {
        val def = if (app.partialLabel != null) Level.PARTIAL else Level.FULL
        val lvl = Store.blockLevel(ctx, app.id) ?: def
        return app.copy(level = if (lvl in app.levels) lvl else def)
    }

    fun selectedApps(ctx: Context): List<BlockableApp> {
        val ids = Store.blockedIds(ctx)
        val fromCatalog = apps.filter { it.id in ids }.map { withLevel(ctx, it) }
        val custom = Store.customBlocked(ctx).map {
            BlockableApp("custom:$it", AppUsageProvider.labelOf(ctx, it), setOf(it), Rule.FULL)
        }
        return fromCatalog + custom
    }

    fun load(ctx: Context): BlockConfig {
        val sel = selectedApps(ctx)
        val full = HashSet<String>()
        val watched = HashSet<String>()
        sel.forEach {
            watched.addAll(it.packages)
            if (it.level == Level.FULL) full.addAll(it.packages)
        }
        fun partial(r: Rule) = sel.any { it.rule == r && it.level != Level.FULL }
        return BlockConfig(
            fullPackages = full,
            instagram = partial(Rule.INSTAGRAM),
            instagramStories = sel.any { it.rule == Rule.INSTAGRAM && it.level == Level.PARTIAL_STORIES },
            snapSpotlight = partial(Rule.SNAP_SPOTLIGHT),
            youtubeShorts = partial(Rule.YOUTUBE_SHORTS),
            facebookReels = partial(Rule.FACEBOOK_REELS),
            watched = watched
        )
    }
}
