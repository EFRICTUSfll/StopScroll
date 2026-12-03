package com.stopscroll.app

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

/** Choix des applications à bloquer. */
@Composable
fun BlockScreen() {
    val ctx = LocalContext.current
    var ids by remember { mutableStateOf(Store.blockedIds(ctx)) }
    var custom by remember { mutableStateOf(Store.customBlocked(ctx)) }
    var picking by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var installed by remember { mutableStateOf<List<AppUsage>>(emptyList()) }

    LaunchedEffect(picking) {
        if (picking && installed.isEmpty()) {
            installed = withContext(Dispatchers.Default) {
                runCatching { AppUsageProvider.installedApps(ctx) }.getOrDefault(emptyList())
            }
        }
    }

    fun setApp(id: String, on: Boolean) {
        ids = if (on) ids + id else ids - id
        Store.setBlockedIds(ctx, ids)
    }

    fun addCustom(pkg: String) {
        custom = custom + pkg
        Store.setCustomBlocked(ctx, custom)
    }

    fun removeCustom(pkg: String) {
        custom = custom - pkg
        Store.setCustomBlocked(ctx, custom)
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

        BlockCatalog.apps.forEachIndexed { i, app ->
            val on = app.id in ids
            GlassCard(Modifier.fillMaxWidth().staggerIn(minOf(i + 1, 8)), padding = 14.dp) {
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
                    GlassSwitch(on) { setApp(app.id, it) }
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
                        modifier = Modifier.pressable { removeCustom(pkg) }.padding(8.dp)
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
    }
}
