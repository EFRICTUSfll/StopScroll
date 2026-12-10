package com.stopscroll.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val REMOVE_WAIT_SECONDS = 30

/** Vraie icône de l'app installée ; à défaut, son initiale. */
@Composable
fun AppIcon(packages: Set<String>, label: String, size: Dp) {
    val ctx = LocalContext.current
    val icon = remember(packages) {
        packages.firstNotNullOfOrNull { runCatching { AppUsageProvider.iconOf(ctx, it) }.getOrNull() }
    }
    if (icon != null) {
        Image(
            bitmap = icon,
            contentDescription = label,
            modifier = Modifier.size(size).clip(RoundedCornerShape(size * 0.28f))
        )
    } else {
        GlassCircle(size) {
            Text(label.take(1).uppercase(), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

private fun strictness(l: Level) = when (l) {
    Level.PARTIAL -> 0
    Level.PARTIAL_STORIES -> 1
    Level.FULL -> 2
}

/**
 * Choix des applications à bloquer et du niveau de blocage.
 *  - ajouter une app ou durcir un blocage : libre ;
 *  - retirer une app ou assouplir un blocage : une pub, 2 fois par jour maximum.
 */
@Composable
fun BlockScreen() {
    val ctx = LocalContext.current
    var ids by remember { mutableStateOf(Store.blockedIds(ctx)) }
    var custom by remember { mutableStateOf(Store.customBlocked(ctx)) }
    var levels by remember {
        mutableStateOf(BlockCatalog.apps.associate { it.id to BlockCatalog.withLevel(ctx, it).level })
    }
    var picking by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var installed by remember { mutableStateOf<List<AppUsage>>(emptyList()) }
    val installedCatalog = remember {
        BlockCatalog.apps.filter { app ->
            app.packages.any { pkg ->
                runCatching { ctx.packageManager.getApplicationInfo(pkg, 0); true }.getOrDefault(false)
            }
        }.map { it.id }.toSet()
    }

    var removalsLeft by remember { mutableStateOf(Store.removalsLeft(ctx)) }
    var pending by remember { mutableStateOf<String?>(null) }   // "app:<id>", "custom:<pkg>", "level:<id>:<LEVEL>"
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

    fun addApp(id: String) {
        ids = ids + id
        Store.setBlockedIds(ctx, ids)
        notice = null
    }

    fun addCustom(pkg: String) {
        custom = custom + pkg
        Store.setCustomBlocked(ctx, custom)
        notice = null
    }

    fun applyRemoval(key: String) {
        when {
            key.startsWith("custom:") -> {
                custom = custom - key.removePrefix("custom:")
                Store.setCustomBlocked(ctx, custom)
            }
            key.startsWith("level:") -> {
                val parts = key.split(":")
                val lvl = Level.valueOf(parts[2])
                Store.setBlockLevel(ctx, parts[1], lvl)
                levels = levels + (parts[1] to lvl)
            }
            else -> {
                ids = ids - key.removePrefix("app:")
                Store.setBlockedIds(ctx, ids)
            }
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
            notice = "Limite atteinte : ${Store.MAX_REMOVALS_PER_DAY} assouplissements par jour maximum. " +
                "Tu peux toujours ajouter ou durcir un blocage, et réessayer demain."
            return
        }
        notice = null
        pending = key
    }

    fun chooseLevel(id: String, l: Level) {
        val cur = levels[id] ?: Level.FULL
        if (l == cur) return
        if (strictness(l) > strictness(cur)) {
            Store.setBlockLevel(ctx, id, l)
            levels = levels + (id to l)
        } else {
            requestRemoval("level:$id:${l.name}")
        }
    }

    fun cancelRemoval() {
        pending = null
        waiting = false
        waitRequest = 0
    }

    fun pendingTitle(): String {
        val key = pending ?: return ""
        return when {
            key.startsWith("custom:") -> "Débloquer ${AppUsageProvider.labelOf(ctx, key.removePrefix("custom:"))} ?"
            key.startsWith("level:") -> {
                val app = BlockCatalog.apps.firstOrNull { it.id == key.split(":")[1] }
                "Assouplir le blocage de ${app?.name ?: ""} ?"
            }
            else -> "Débloquer ${BlockCatalog.apps.firstOrNull { it.id == key.removePrefix("app:") }?.name ?: ""} ?"
        }
    }

    LaunchedEffect(waitRequest) {
        if (waitRequest > 0) {
            waiting = true
            sweep.snapTo(0f)
            sweep.animateTo(1f, tween(REMOVE_WAIT_SECONDS * 1000, easing = LinearEasing))
            pending?.let { applyRemoval(it) }
            waiting = false
        }
    }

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
                "Pour chaque app, choisis ce qui est bloqué.",
                color = TextSoft,
                fontSize = 15.sp
            )
        }

        GlassCard(Modifier.fillMaxWidth().staggerIn(1), padding = 14.dp) {
            Text(
                "Assouplissements aujourd'hui : ${Store.MAX_REMOVALS_PER_DAY - removalsLeft} / ${Store.MAX_REMOVALS_PER_DAY}",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Ajouter une app ou bloquer davantage : libre. Retirer une app ou assouplir un blocage : " +
                    "une pub, ${Store.MAX_REMOVALS_PER_DAY} fois par jour maximum.",
                fontSize = 12.sp,
                color = TextSoft
            )
        }

        notice?.let {
            GlassCard(Modifier.fillMaxWidth(), padding = 14.dp) {
                Text(it, fontSize = 13.sp, color = GlassGold)
            }
        }

        if (pending != null) {
            GlassCard(Modifier.fillMaxWidth()) {
                if (!waiting) {
                    Text(pendingTitle(), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Regarde une pub pour valider. Prends le temps de te demander si tu en as vraiment " +
                            "besoin. Il te reste $removalsLeft assouplissement(s) aujourd'hui.",
                        fontSize = 13.sp,
                        color = TextSoft
                    )
                    Spacer(Modifier.height(14.dp))
                    GlassButton(
                        text = "Regarder la pub",
                        onClick = {
                            val act = ctx.findActivity()
                            if (act != null && Ads.rewardedReady()) {
                                Ads.showRewarded(act) { earned ->
                                    if (earned) pending?.let { applyRemoval(it) }
                                }
                            } else {
                                Ads.loadRewarded(ctx)
                                waitRequest += 1
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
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
                            Text("Patiente", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Aucune pub disponible : ce sera validé dans un instant. Reste sur cet écran, ou annule.",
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

        // ----- Apps connues : affichées si installées sur le téléphone ou déjà bloquées -----
        BlockCatalog.apps
            .filter { it.id in ids || it.id in installedCatalog }
            .forEachIndexed { i, base ->
                val on = base.id in ids
                val app = base.copy(level = levels[base.id] ?: Level.FULL)
                GlassCard(Modifier.fillMaxWidth().staggerIn(minOf(i + 2, 8)), padding = 14.dp) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        AppIcon(app.packages, app.name, 44.dp)
                        Column(Modifier.weight(1f)) {
                            Text(app.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (on) app.description else "Non bloquée",
                                fontSize = 12.sp,
                                color = TextSoft
                            )
                        }
                        GlassSwitch(on) { checked ->
                            if (checked) addApp(app.id) else requestRemoval("app:${app.id}")
                        }
                    }
                    if (on && app.levels.size > 1) {
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            app.levels.forEach { l ->
                                val sel = l == app.level
                                Text(
                                    app.levelName(l),
                                    fontSize = 12.sp,
                                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (sel) Color.White else TextSoft,
                                    maxLines = 1,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(
                                            if (sel) GlassBlue.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.08f)
                                        )
                                        .pressable { chooseLevel(app.id, l) }
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            }

        // ----- Autres applications (blocage complet) -----
        if (custom.isNotEmpty()) {
            Text("Autres applications", fontSize = 13.sp, color = TextSoft)
        }

        custom.forEach { pkg ->
            val label = remember(pkg) { AppUsageProvider.labelOf(ctx, pkg) }
            GlassCard(Modifier.fillMaxWidth(), padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    AppIcon(setOf(pkg), label, 44.dp)
                    Column(Modifier.weight(1f)) {
                        Text(
                            label,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(BlockCatalog.FULL_TEXT, fontSize = 12.sp, color = TextSoft)
                    }
                    Text(
                        "Retirer",
                        color = TextSoft,
                        fontSize = 13.sp,
                        modifier = Modifier.pressable { requestRemoval("custom:$pkg") }.padding(8.dp)
                    )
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
                    .filter { a ->
                        val cat = BlockCatalog.catalogFor(a.pkg)
                        val already = if (cat != null) cat.id in ids else a.pkg in custom
                        !already && a.label.contains(query, ignoreCase = true)
                    }
                    .take(40)
                when {
                    installed.isEmpty() -> Text("Chargement…", fontSize = 13.sp, color = TextSoft)
                    shown.isEmpty() -> Text("Aucune app trouvée.", fontSize = 13.sp, color = TextSoft)
                    else -> shown.forEachIndexed { i, a ->
                        if (i > 0) Spacer(Modifier.height(4.dp))
                        val cat = BlockCatalog.catalogFor(a.pkg)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .pressable { if (cat != null) addApp(cat.id) else addCustom(a.pkg) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val icon = a.icon
                            if (icon != null) {
                                Image(
                                    bitmap = icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp))
                                )
                            } else {
                                GlassCircle(36.dp) { Text(a.label.take(1).uppercase()) }
                            }
                            Column(Modifier.weight(1f)) {
                                Text(a.label, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (cat?.partialLabel != null) {
                                    Text(
                                        "Blocage complet ou ${cat.partialLabel} seulement",
                                        fontSize = 11.sp,
                                        color = TextSoft
                                    )
                                }
                            }
                            Text("Ajouter", fontSize = 13.sp, color = GlassBlue, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        GlassCard(Modifier.fillMaxWidth()) {
            Text(
                "Les réglages système et le téléphone ne peuvent pas être bloqués. Le blocage des stories " +
                    "Instagram est expérimental : il peut ne pas fonctionner selon ta version de l'app.",
                fontSize = 12.sp,
                color = TextSoft
            )
        }

        if (Ads.ENABLED) BannerAd()
    }
}
