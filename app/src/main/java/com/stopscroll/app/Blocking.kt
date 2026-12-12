package com.stopscroll.app

import android.content.Context

/** Type de blocage appliqué à une app. */
enum class Rule { INSTAGRAM, SNAP_SPOTLIGHT, YOUTUBE_SHORTS, FACEBOOK_REELS, FULL }

data class BlockableApp(
    val id: String,
    val name: String,
    val packages: Set<String>,
    val rule: Rule,
    val description: String,
    /** Nom de la partie bloquée quand on ne bloque pas l'app entière (Reels, Shorts…). */
    val partialName: String? = null
)

/** Configuration de blocage, lue par le service (mise en cache). */
class BlockConfig(
    val fullPackages: Set<String>,
    val instagram: Boolean,
    val snapSpotlight: Boolean,
    val youtubeShorts: Boolean,
    val facebookReels: Boolean,
    /** Apps du téléphone dont on bloque seulement une section : paquet → nom de l'onglet. */
    val sections: Map<String, String>,
    val watched: Set<String>
)

object BlockCatalog {

    const val FULL_TEXT = "Application entièrement bloquée"

    val apps = listOf(
        BlockableApp(
            "instagram", "Instagram", setOf("com.instagram.android"), Rule.INSTAGRAM,
            "Reels bloqués. Messages, profils, recherche et fil restent libres.", "Reels"
        ),
        BlockableApp(
            "tiktok", "TikTok",
            setOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill"), Rule.FULL, FULL_TEXT
        ),
        BlockableApp(
            "snapchat", "Snapchat", setOf("com.snapchat.android"), Rule.SNAP_SPOTLIGHT,
            "Spotlight bloqué. Chats et snaps restent libres.", "Spotlight"
        ),
        BlockableApp(
            "youtube", "YouTube", setOf("com.google.android.youtube"), Rule.YOUTUBE_SHORTS,
            "Shorts bloqués. Vidéos normales libres.", "Shorts"
        ),
        BlockableApp(
            "facebook", "Facebook", setOf("com.facebook.katana"), Rule.FACEBOOK_REELS,
            "Reels bloqués. Fil d'actualité libre (Messenger n'est pas touché).", "Reels"
        ),
        BlockableApp("x", "X (Twitter)", setOf("com.twitter.android"), Rule.FULL, FULL_TEXT),
        BlockableApp("reddit", "Reddit", setOf("com.reddit.frontpage"), Rule.FULL, FULL_TEXT),
        BlockableApp("pinterest", "Pinterest", setOf("com.pinterest"), Rule.FULL, FULL_TEXT)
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
            BlockableApp("custom:$it", AppUsageProvider.labelOf(ctx, it), setOf(it), Rule.FULL, FULL_TEXT)
        }
        return fromCatalog + custom
    }

    /** Texte court décrivant ce qui est bloqué pour cette app (accueil). */
    fun describe(ctx: Context, app: BlockableApp): String {
        if (app.id.startsWith("custom:")) {
            val kw = Store.sectionKeyword(ctx, app.packages.first())
            return if (kw.isBlank()) FULL_TEXT else "Section « $kw » bloquée"
        }
        val partial = app.partialName
        return if (partial != null && !Store.isFullBlock(ctx, app.id)) "$partial bloqués" else FULL_TEXT
    }

    fun load(ctx: Context): BlockConfig {
        val ids = Store.blockedIds(ctx)
        val full = HashSet<String>()
        val watched = HashSet<String>()
        val sections = HashMap<String, String>()
        var instagram = false
        var snap = false
        var youtube = false
        var facebook = false

        for (app in apps) {
            if (app.id !in ids) continue
            watched.addAll(app.packages)
            val partial = app.rule != Rule.FULL && !Store.isFullBlock(ctx, app.id)
            if (!partial) {
                full.addAll(app.packages)
            } else {
                when (app.rule) {
                    Rule.INSTAGRAM -> instagram = true
                    Rule.SNAP_SPOTLIGHT -> snap = true
                    Rule.YOUTUBE_SHORTS -> youtube = true
                    Rule.FACEBOOK_REELS -> facebook = true
                    Rule.FULL -> full.addAll(app.packages)
                }
            }
        }

        for (pkg in Store.customBlocked(ctx)) {
            watched.add(pkg)
            val kw = Store.sectionKeyword(ctx, pkg)
            if (kw.isBlank()) full.add(pkg) else sections[pkg] = kw
        }

        return BlockConfig(
            fullPackages = full,
            instagram = instagram,
            snapSpotlight = snap,
            youtubeShorts = youtube,
            facebookReels = facebook,
            sections = sections,
            watched = watched
        )
    }
}
