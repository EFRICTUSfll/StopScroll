package com.stopscroll.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Attente imposée (secondes) si aucune pub n'est disponible pour retirer une app. */
private const val REMOVE_WAIT_SECONDS = 20

/**
 * Choix des applications à bloquer.
 *
 * Règles :
 *  - ajouter une app : illimité, sans pub ;
 *  - remettre une app retirée : à tout moment, sans pub ;
 *  - retirer une app : un délai de réflexion puis une pub, et 2 retraits maximum par jour.
 *
 * Pour chaque app on choisit ce qui est bloqué : l'application entière, ou seulement
 * la partie qui fait scroller (Reels, Shorts, Spotlight, ou une section choisie).
 */
@Composable
fun BlockScreen() {
    val ctx = LocalContext.current
    var ids by remember { mutableStateOf(Store.blockedIds(ctx)) }
    var custom by remember { mutableStateOf(Store.customBlocked(ctx)) }
    var version by remember { mutableStateOf(0) }
    var picking by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var installed by remember { mutableStateOf<List<AppUsage>>(emptyList()) }

    val sectionText = remember {
        mutableStateMapOf<String, String>().apply {
            Store.customBlocked(ctx).forEach { put(it, Store.sectionKeyword(ctx, it)) }
        }
    }
    val sectionOn = remember {
        mutableStateMapOf<String, Boolean>().apply {
            Store.customBlocked(ctx).forEach { put(it, Store.sectionKeyword(ctx, it).isNotBlank()) }
        }
    }
    val fullSet = remember(version, ids) { ids.filter { Store.isFullBlock(ctx, it) }.toSet() }

    var removalsLeft by remember { mutableStateOf(Store.removalsLeft(ctx)) }
    var pending by remember { mutableStateOf<String?>(null) }   // "app:<id>" ou "custom:<pkg>"
    var waiting by remember { mutableStateOf(false) }
    var waitRequest by remember { mutableStateOf(0) }
    var notice by remember { mutableStateOf<String?>(null) }
    val sweep = remember { Animatable(0f) }

    LaunchedEffect(picking) {
        if (picking && installed.isEmpty()) {
            installed = withContext(Dispatchers.Default) {
                runCatching { AppUsageProvider.installedApps(ctx) }.getOrDefault(emptyList())
            }
        }
    }

    // ---- Ajouts : toujours libres ----
    fun addApp(id: String) {
        ids = ids + id
        Store.setBlockedIds(ctx, ids)
        notice = null
    }

    fun addFromPhone(pkg: String) {
        val known = BlockCatalog.apps.firstOrNull { pkg in it.packages }
        if (known != null) {
            addApp(known.id)   // app connue : on garde le choix Reels / application entière
        } else {
            custom = custom + pkg
            Store.setCustomBlocked(ctx, custom)
            sectionText[pkg] = Store.sectionKeyword(ctx, pkg)
            sectionOn[pkg] = Store.sectionKeyword(ctx, pkg).isNotBlank()
            notice = null
        }
    }

    fun setFull(id: String, full: Boolean) {
        Store.setFullBlock(ctx, id, full)
        version += 1
    }

    fun setSectionMode(pkg: String, on: Boolean) {
        sectionOn[pkg] = on
        Store.setSectionKeyword(ctx, pkg, if (on) (sectionText[pkg] ?: "") else "")
    }

    // ---- Retraits : délai + pub + limite par jour ----
    fun applyRemoval(key: String) {
        if (key.startsWith("custom:")) {
            custom = custom - key.removePrefix("custom:")
            Store.setCustomBlocked(ctx, custom)
        } else {
            ids = ids - key.removePrefix("app:")
            Store.setBlockedIds(ctx, ids)
        }
        Store.recordRemoval(ctx)
        removalsLeft = Store.removalsLeft(ctx)
        pending = null
        waiting = false
        waitRequest = 0
    }

    fun requestRemoval(key: String) {
        waiting = false
        waitRequest = 0
        if (Store.removalsLeft(ctx) <= 0) {
            pending = null
            notice = "Limite atteinte : tu ne peux retirer que ${Store.MAX_REMOVALS_PER_DAY} apps par jour. " +
                "Tu peux en ajouter ou en remettre autant que tu veux, et réessayer demain."
            return
        }
        notice = null
        pending = key
    }

    fun cancelRemoval() {
        pending = null
        waiting = false
        waitRequest = 0
    }

    fun pendingLabel(): String {
        val key = pending ?: return ""
        return if (key.startsWith("custom:")) AppUsageProvider.labelOf(ctx, key.removePrefix("custom:"))
        else BlockCatalog.apps.firstOrNull { it.id == key.removePrefix("app:") }?.name ?: ""
    }

    // Sans pub disponible : compte à rebours, puis le retrait est validé
    LaunchedEffect(waitRequest) {
        if (waitRequest > 0) {
            waiting = true
            sweep.snapTo(0f)
            sweep.animateTo(1f, tween(REMOVE_WAIT_SECONDS * 1000, easing = LinearEasing))
            pending?.let { applyRemoval(it) }
            waiting = false
        }
    }

    val selectedCatalog = BlockCatalog.apps.filter { it.id in ids }
    val availableCatalog = BlockCatalog.apps.filter { it.id !in ids }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(top = 16.dp, bottom = 130.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(Modifier.staggerIn(0)) {
            Text("Blocage", fontSize = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
            Text(
                "Choisis les apps et ce qui est bloqué dans chacune. Les messages restent accessibles.",
                color = TextSoft,
                fontSize = 15.sp
            )
        }

        // ----- Règles + compteur de retraits -----
        GlassCard(Modifier.fillMaxWidth().staggerIn(1), padding = 14.dp) {
            Text(
                "Retraits aujourd'hui : ${Store.MAX_REMOVALS_PER_DAY - removalsLeft} / ${Store.MAX_REMOVALS_PER_DAY}",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Ajouter une app : illimité. La remettre : gratuit, sans pub, à tout moment. " +
                    "La retirer : une pub, et ${Store.MAX_REMOVALS_PER_DAY} fois par jour maximum.",
                fontSize = 12.sp,
                color = TextSoft
            )
        }

        // ----- Message de limite -----
        notice?.let {
            GlassCard(Modifier.fillMaxWidth(), padding = 14.dp) {
                Text(it, fontSize = 13.sp, color = GlassGold)
            }
        }

        // ----- Confirmation d'un retrait (délai + pub) -----
        if (pending != null) {
            GlassCard(Modifier.fillMaxWidth()) {
                if (!waiting) {
                    Text("Débloquer ${pendingLabel()} ?", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Prends un moment et demande-toi si tu en as vraiment besoin. Un délai de " +
                            "$MIN_FRICTION_SECONDS secondes s'applique avant la pub. " +
                            "Il te reste $removalsLeft retrait(s) aujourd'hui.",
                        fontSize = 13.sp,
                        color = TextSoft
                    )
                    Spacer(Modifier.height(14.dp))
                    key(pending) {
                        ReflectButton(
                            text = "Regarder la pub pour débloquer",
                            seconds = MIN_FRICTION_SECONDS,
                            onClick = {
                                val act = ctx.findActivity()
                                if (act != null && Ads.rewardedReady()) {
                                    Ads.showRewarded(act) { earned ->
                                        if (earned) pending?.let { applyRemoval(it) }
                                    }
                                } else {
                                    Ads.loadRewarded(ctx)   // pour la prochaine fois
                                    waitRequest += 1        // sinon : attente supplémentaire
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    GlassButton(
                        text = "Annuler",
                        onClick = { cancelRemoval() },
                        primary = false,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        CountdownRing(progress = { sweep.value }, totalSeconds = REMOVE_WAIT_SECONDS)
                        Column {
                            Text("Patiente…", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Aucune pub disponible : l'app sera débloquée dans un instant. " +
                                    "Reste sur cet écran, ou annule.",
                                fontSize = 13.sp,
                                color = TextSoft
                            )
                            Spacer(Modifier.height(8.dp))
                            GlassButton(
                                text = "Annuler",
                                onClick = { cancelRemoval() },
                                primary = false,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        // ----- Apps bloquées -----
        Text("Apps bloquées", fontSize = 13.sp, color = TextSoft, modifier = Modifier.staggerIn(2))

        if (selectedCatalog.isEmpty() && custom.isEmpty()) {
            GlassCard(Modifier.fillMaxWidth(), padding = 14.dp) {
                Text("Aucune app bloquée pour l'instant. Ajoutes-en ci-dessous.", fontSize = 13.sp, color = TextSoft)
            }
        }

        selectedCatalog.forEach { app ->
            val full = app.id in fullSet
            val partial = app.partialName
            GlassCard(Modifier.fillMaxWidth(), padding = 14.dp) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    AppIcon(app.packages, app.name, 46.dp)
                    Column(Modifier.weight(1f)) {
                        Text(app.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            if (partial != null && !full) app.description else BlockCatalog.FULL_TEXT,
                            fontSize = 12.sp,
                            color = TextSoft
                        )
                    }
                    Text(
                        "Retirer",
                        color = TextSoft,
                        fontSize = 13.sp,
                        modifier = Modifier.pressable { requestRemoval("app:${app.id}") }.padding(8.dp)
                    )
                }
                if (partial != null) {
                    Spacer(Modifier.height(12.dp))
                    SegmentedChoice(
                        options = listOf("$partial seulement", "Application entière"),
                        selected = if (full) 1 else 0,
                        onSelect = { setFull(app.id, it == 1) }
                    )
                }
            }
        }

        custom.forEach { pkg ->
            val label = remember(pkg) { AppUsageProvider.labelOf(ctx, pkg) }
            val isSection = sectionOn[pkg] == true
            GlassCard(Modifier.fillMaxWidth(), padding = 14.dp) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    AppIcon(setOf(pkg), label, 46.dp)
                    Column(Modifier.weight(1f)) {
                        Text(
                            label,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            if (isSection) "Une section est bloquée" else BlockCatalog.FULL_TEXT,
                            fontSize = 12.sp,
                            color = TextSoft
                        )
                    }
                    Text(
                        "Retirer",
                        color = TextSoft,
                        fontSize = 13.sp,
                        modifier = Modifier.pressable { requestRemoval("custom:$pkg") }.padding(8.dp)
                    )
                }
                Spacer(Modifier.height(12.dp))
                SegmentedChoice(
                    options = listOf("Application entière", "Une section"),
                    selected = if (isSection) 1 else 0,
                    onSelect = { setSectionMode(pkg, it == 1) }
                )
                if (isSection) {
                    Spacer(Modifier.height(10.dp))
                    GlassTextField(
                        value = sectionText[pkg] ?: "",
                        onValueChange = {
                            sectionText[pkg] = it
                            Store.setSectionKeyword(ctx, pkg, it)
                        },
                        placeholder = "Nom de l'onglet (ex. Clips)"
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Le blocage se déclenche quand cet onglet est affiché. Il faut que l'app le signale " +
                            "comme sélectionné : à tester. Tant que le nom est vide, l'app est entièrement bloquée.",
                        fontSize = 11.sp,
                        color = TextSoft
                    )
                }
            }
        }

        // ----- Ajouter -----
        Text("Ajouter", fontSize = 13.sp, color = TextSoft)

        if (availableCatalog.isNotEmpty()) {
            GlassCard(Modifier.fillMaxWidth(), padding = 14.dp) {
                availableCatalog.forEachIndexed { i, app ->
                    if (i > 0) Spacer(Modifier.height(4.dp))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .pressable { addApp(app.id) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AppIcon(app.packages, app.name, 38.dp)
                        Text(app.name, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        Text("Ajouter", fontSize = 13.sp, color = GlassBlue, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        GlassButton(
            text = if (picking) "Fermer la liste" else "Ajouter une app du téléphone",
            onClick = {
                picking = !picking
                query = ""
            },
            primary = !picking,
            modifier = Modifier.fillMaxWidth()
        )

        if (picking) {
            GlassCard(Modifier.fillMaxWidth()) {
                GlassTextField(value = query, onValueChange = { query = it }, placeholder = "Rechercher une app")
                Spacer(Modifier.height(10.dp))
                val shown = installed
                    .filter {
                        it.pkg !in custom &&
                            !BlockCatalog.isProtected(it.pkg, ctx) &&
                            BlockCatalog.apps.none { c -> c.id in ids && it.pkg in c.packages } &&
                            it.label.contains(query, ignoreCase = true)
                    }
                    .take(40)
                when {
                    installed.isEmpty() -> Text("Chargement…", fontSize = 13.sp, color = TextSoft)
                    shown.isEmpty() -> Text("Aucune app trouvée.", fontSize = 13.sp, color = TextSoft)
                    else -> shown.forEachIndexed { i, app ->
                        if (i > 0) Spacer(Modifier.height(4.dp))
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .pressable { addFromPhone(app.pkg) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val icon = app.icon
                            if (icon != null) {
                                Image(
                                    bitmap = icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp))
                                )
                            } else {
                                GlassCircle(36.dp) { Text(app.label.take(1).uppercase()) }
                            }
                            Text(
                                app.label,
                                fontSize = 15.sp,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text("Bloquer", fontSize = 13.sp, color = GlassBlue, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        GlassCard(Modifier.fillMaxWidth()) {
            Text(
                "Les réglages système et le téléphone ne peuvent pas être bloqués. Les stories ne sont pas " +
                    "bloquables séparément : l'app ne sait pas les distinguer de façon fiable.",
                fontSize = 12.sp,
                color = TextSoft
            )
        }

        // ----- Pub (bannière) -----
        if (Ads.ENABLED) BannerAd()
    }
}
