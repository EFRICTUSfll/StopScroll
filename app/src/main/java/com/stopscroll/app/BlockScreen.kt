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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Attente imposée (secondes) si aucune pub n'est disponible pour retirer une app. */
private const val REMOVE_WAIT_SECONDS = 30

/**
 * Choix des applications à bloquer.
 *
 * Règles :
 *  - ajouter une app : illimité, sans pub ;
 *  - remettre une app retirée : à tout moment, sans pub ;
 *  - retirer une app : une pub à regarder, et 2 retraits maximum par jour.
 */
@Composable
fun BlockScreen() {
    val ctx = LocalContext.current
    var ids by remember { mutableStateOf(Store.blockedIds(ctx)) }
    var custom by remember { mutableStateOf(Store.customBlocked(ctx)) }
    var picking by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var installed by remember { mutableStateOf<List<AppUsage>>(emptyList()) }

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

    fun addCustom(pkg: String) {
        custom = custom + pkg
        Store.setCustomBlocked(ctx, custom)
        notice = null
    }

    // ---- Retraits : pub + limite par jour ----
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

    // Sans pub disponible : compte à rebours de 30 s, puis le retrait est validé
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
                "Choisis ce que tu veux bloquer. Les messages restent toujours accessibles.",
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

        // ----- Confirmation d'un retrait (pub) -----
        if (pending != null) {
            GlassCard(Modifier.fillMaxWidth()) {
                if (!waiting) {
                    Text("Débloquer ${pendingLabel()} ?", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Regarde une pub pour retirer cette app du blocage. Respire, et demande-toi " +
                            "si tu en as vraiment besoin. Il te reste $removalsLeft retrait(s) aujourd'hui.",
                        fontSize = 13.sp,
                        color = TextSoft
                    )
                    Spacer(Modifier.height(14.dp))
                    GlassButton(
                        text = "📺  Regarder la pub pour débloquer",
                        onClick = {
                            val act = ctx.findActivity()
                            if (act != null && Ads.rewardedReady()) {
                                Ads.showRewarded(act) { earned ->
                                    if (earned) pending?.let { applyRemoval(it) }
                                }
                            } else {
                                Ads.loadRewarded(ctx)   // pour la prochaine fois
                                waitRequest += 1        // sinon : 30 s d'attente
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

        BlockCatalog.apps.forEachIndexed { i, app ->
            val on = app.id in ids
            GlassCard(Modifier.fillMaxWidth().staggerIn(minOf(i + 2, 8)), padding = 14.dp) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    GlassCircle(
                        48.dp,
                        tint = if (on) GlassBlue else Color.White,
                        intensity = if (on) 2.0f else 1f
                    ) { Text(app.emoji, fontSize = 22.sp) }
                    Column(Modifier.weight(1f)) {
                        Text(app.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Text(app.description, fontSize = 12.sp, color = TextSoft)
                    }
                    GlassSwitch(on) { checked ->
                        if (checked) addApp(app.id) else requestRemoval("app:${app.id}")
                    }
                }
            }
        }

        // ----- Autres applications -----
        Text("Autres applications", fontSize = 13.sp, color = TextSoft, modifier = Modifier.staggerIn(8))

        custom.forEach { pkg ->
            val icon = remember(pkg) { AppUsageProvider.iconOf(ctx, pkg) }
            GlassCard(Modifier.fillMaxWidth(), padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (icon != null) {
                        Image(
                            bitmap = icon,
                            contentDescription = null,
                            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                        )
                    } else {
                        GlassCircle(44.dp) { Text("🚫") }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            AppUsageProvider.labelOf(ctx, pkg),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(BlockCatalog.FULL_TEXT, fontSize = 12.sp, color = TextSoft)
                    }
                    Text(
                        "✕",
                        color = TextSoft,
                        fontSize = 18.sp,
                        modifier = Modifier.pressable { requestRemoval("custom:$pkg") }.padding(8.dp)
                    )
                }
            }
        }

        GlassButton(
            text = if (picking) "Fermer la liste" else "➕  Ajouter une application",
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
                    .filter { it.pkg !in custom && it.label.contains(query, ignoreCase = true) }
                    .take(40)
                when {
                    installed.isEmpty() -> Text("Chargement…", fontSize = 13.sp, color = TextSoft)
                    shown.isEmpty() -> Text("Aucune app trouvée.", fontSize = 13.sp, color = TextSoft)
                    else -> shown.forEachIndexed { i, app ->
                        if (i > 0) Spacer(Modifier.height(4.dp))
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .pressable { addCustom(app.pkg) }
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
                                GlassCircle(36.dp) { Text("📱") }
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
                "Les apps ajoutées ici sont bloquées entièrement. Les réglages système et le " +
                    "téléphone ne peuvent pas être bloqués.",
                fontSize = 12.sp,
                color = TextSoft
            )
        }

        // ----- Pub (bannière) -----
        if (Ads.ENABLED) BannerAd()
    }
}
