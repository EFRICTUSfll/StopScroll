package com.stopscroll.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.format.DateTimeFormatter

/** Affiche l'écran plein écran demandé, par-dessus l'app (et la barre d'onglets). */
@Composable
fun OverlayHost(overlay: Overlay) {
    BackHandler { Overlays.close() }
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0B5CB5), Color(0xFF072F6B))))
    ) {
        when (overlay) {
            Overlay.DISCLOSURE_A11Y, Overlay.DISCLOSURE_USAGE -> DisclosureScreen(overlay)
            Overlay.PUBLISHER -> PublisherScreen()
            Overlay.LICENSES -> LicensesScreen()
            Overlay.NOTICES -> NoticesScreen()
        }
    }
}

@Composable
private fun OverlayScaffold(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            "Retour",
            color = TextSoft,
            fontSize = 14.sp,
            modifier = Modifier.pressable { Overlays.close() }.padding(vertical = 6.dp)
        )
        Text(title, fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
        content()
    }
}

@Composable
private fun InfoBlock(title: String, body: String) {
    GlassCard(Modifier.fillMaxWidth(), padding = 16.dp) {
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(body, fontSize = 14.sp, color = TextSoft)
    }
}

/** Divulgation affichée AVANT d'envoyer l'utilisateur dans les réglages Android. */
@Composable
private fun DisclosureScreen(kind: Overlay) {
    val ctx = LocalContext.current
    val a11y = kind == Overlay.DISCLOSURE_A11Y

    OverlayScaffold(if (a11y) "Service d'accessibilité" else "Statistiques d'usage") {
        if (a11y) {
            Text(
                "Avant d'activer le service, voici précisément ce qu'il fait.",
                color = TextSoft,
                fontSize = 15.sp
            )
            InfoBlock(
                "Ce que StopScroll lit",
                "Quand tu ouvres l'une des apps que tu as choisi de bloquer, StopScroll lit la structure de " +
                    "l'écran : le nom et l'état des onglets et des boutons de navigation. Cela sert uniquement à " +
                    "repérer la section visée (Reels, Shorts, Spotlight, ou une section que tu as nommée). " +
                    "Pour toutes les autres apps, StopScroll ne regarde que le nom de l'app, puis ignore l'événement."
            )
            InfoBlock(
                "Pourquoi",
                "Détecter la section que tu as choisi de bloquer, puis te ramener en arrière : retour, écran " +
                    "d'accueil du téléphone ou, dans Instagram, un appui sur l'onglet du fil."
            )
            InfoBlock(
                "Ce que StopScroll ne fait pas",
                "Il ne lit pas tes messages, tes mots de passe ni ce que tu écris. Il n'enregistre pas le " +
                    "contenu des écrans. Il n'envoie rien hors de ton téléphone."
            )
        } else {
            Text(
                "Avant d'ouvrir les réglages Android, voici ce que StopScroll lit.",
                color = TextSoft,
                fontSize = 15.sp
            )
            InfoBlock(
                "Ce que StopScroll lit",
                "Pour chaque app, le temps passé au premier plan et le nombre de déverrouillages de la " +
                    "journée, fournis par Android."
            )
            InfoBlock(
                "Pourquoi",
                "Afficher ton temps d'écran, ton objectif, tes statistiques et ton bilan du soir."
            )
            InfoBlock(
                "Ce que StopScroll ne fait pas",
                "Il ne lit pas ce que tu fais dans les apps. Ces informations restent sur ton téléphone et " +
                    "ne sont envoyées nulle part."
            )
        }
        InfoBlock(
            "Tu gardes la main",
            if (a11y) {
                "Tu peux refuser : StopScroll reste utilisable pour suivre ton temps d'écran, sans blocage. " +
                    "Tu peux retirer ton accord à tout moment dans Réglages, ou en désactivant le service dans " +
                    "les réglages d'accessibilité d'Android."
            } else {
                "Tu peux refuser : l'app reste ouverte, mais sans statistiques ni bilan. Tu peux retirer ton " +
                    "accord à tout moment dans Réglages."
            }
        )
        Text(
            "Politique de confidentialité",
            color = GlassBlue,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .pressable { openUrl(ctx, BuildConfig.PRIVACY_URL) }
                .padding(vertical = 6.dp)
        )
        GlassButton(
            text = "Accepter et continuer",
            onClick = {
                if (a11y) {
                    Consent.acceptAccessibility(ctx)
                    Overlays.close()
                    Overlays.bump()
                    if (!UsageStatsHelper.systemAccessibilityEnabled(ctx)) UsageStatsHelper.launchAccessibilitySettings(ctx)
                } else {
                    Consent.acceptUsage(ctx)
                    Overlays.close()
                    Overlays.bump()
                    if (!UsageStatsHelper.systemHasUsagePermission(ctx)) UsageStatsHelper.launchUsageSettings(ctx)
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
        GlassButton(
            text = "Refuser",
            onClick = {
                if (a11y) Consent.refuseAccessibility(ctx) else Consent.refuseUsage(ctx)
                Overlays.close()
            },
            primary = false,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun PublisherScreen() {
    val missing = "Non renseigné (à compléter avant la publication)"
    OverlayScaffold("Éditeur") {
        InfoBlock("Nom", BuildConfig.PUBLISHER_NAME.ifBlank { missing })
        InfoBlock("Adresse", BuildConfig.PUBLISHER_ADDRESS.ifBlank { missing })
        InfoBlock("Contact", BuildConfig.SUPPORT_EMAIL.ifBlank { missing })
        InfoBlock("Version", BuildConfig.VERSION_NAME)
    }
}

@Composable
private fun LicensesScreen() {
    OverlayScaffold("Licences") {
        InfoBlock(
            "Composants libres",
            "Jetpack Compose, AndroidX, Kotlin et kotlinx.coroutines sont distribués sous licence Apache 2.0."
        )
        InfoBlock(
            "Services Google",
            "Google Mobile Ads SDK et User Messaging Platform sont fournis par Google et soumis à leurs " +
                "propres conditions d'utilisation."
        )
    }
}

@Composable
private fun NoticesScreen() {
    OverlayScaffold("Mentions") {
        InfoBlock(
            "Marques",
            "Instagram, TikTok, Snapchat, YouTube, Facebook, X, Reddit et Pinterest sont des marques de " +
                "leurs propriétaires. StopScroll n'est affilié à aucun d'eux. Les icônes affichées sont celles " +
                "des apps installées sur ton téléphone."
        )
        InfoBlock(
            "Limites",
            "StopScroll n'est pas un dispositif médical et ne remplace aucun avis professionnel. La détection " +
                "des sections bloquées dépend des mises à jour des apps ciblées : elle peut cesser de fonctionner " +
                "après une mise à jour d'une de ces apps."
        )
        InfoBlock(
            "Publicités",
            "StopScroll affiche des publicités fournies par Google AdMob. Tu peux gérer tes choix dans " +
                "Réglages, section Confidentialité et légal."
        )
    }
}

private fun openUrl(ctx: Context, url: String) {
    if (url.isBlank()) return
    runCatching {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

private fun fmtDate(ms: Long): String =
    java.time.Instant.ofEpochMilli(ms)
        .atZone(java.time.ZoneId.systemDefault())
        .toLocalDate()
        .format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))

@Composable
private fun ConsentLine(label: String, at: Long, onWithdraw: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(
                if (at > 0L) "Accepté le ${fmtDate(at)}" else "Non accepté",
                fontSize = 12.sp,
                color = TextSoft
            )
        }
        if (at > 0L) {
            Text(
                "Retirer",
                fontSize = 13.sp,
                color = GlassBlue,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.pressable(onWithdraw).padding(8.dp)
            )
        }
    }
}

/** Section « Confidentialité et légal » des réglages. */
@Composable
fun PrivacySection(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    var tick by remember { mutableStateOf(0) }
    var confirmWipe by remember { mutableStateOf(false) }
    var optionsRequired by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { optionsRequired = AdConsent.privacyOptionsRequired(ctx) }
    val a11yAt = remember(tick) { Consent.accessibilityAt(ctx) }
    val usageAt = remember(tick) { Consent.usageAt(ctx) }

    GlassCard(modifier.fillMaxWidth()) {
        Text("Confidentialité et légal", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(
            "Ton temps d'écran, tes apps bloquées et tes projets restent sur ton téléphone.",
            fontSize = 12.sp,
            color = TextSoft
        )
        Spacer(Modifier.height(12.dp))
        ConsentLine("Service d'accessibilité", a11yAt) {
            Consent.withdrawAccessibility(ctx)
            tick++
            Overlays.bump()
        }
        Spacer(Modifier.height(6.dp))
        ConsentLine("Statistiques d'usage", usageAt) {
            Consent.withdrawUsage(ctx)
            tick++
            Overlays.bump()
        }
        Spacer(Modifier.height(14.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassButton("Politique de confidentialité", { openUrl(ctx, BuildConfig.PRIVACY_URL) }, Modifier.fillMaxWidth(), primary = false)
            GlassButton("Conditions d'utilisation", { openUrl(ctx, BuildConfig.TERMS_URL) }, Modifier.fillMaxWidth(), primary = false)
            GlassButton("Informations sur l'éditeur", { Overlays.show(Overlay.PUBLISHER) }, Modifier.fillMaxWidth(), primary = false)
            GlassButton("Licences", { Overlays.show(Overlay.LICENSES) }, Modifier.fillMaxWidth(), primary = false)
            GlassButton("Marques et limites", { Overlays.show(Overlay.NOTICES) }, Modifier.fillMaxWidth(), primary = false)
            if (BuildConfig.SUPPORT_EMAIL.isNotBlank()) {
                GlassButton(
                    "Contacter le support",
                    {
                        runCatching {
                            ctx.startActivity(
                                Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + BuildConfig.SUPPORT_EMAIL))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    },
                    Modifier.fillMaxWidth(),
                    primary = false
                )
            }
            GlassButton(
                "Gérer mes choix de confidentialité",
                { ctx.findActivity()?.let { AdConsent.showPrivacyOptions(it) } },
                Modifier.fillMaxWidth(),
                primary = false,
                enabled = optionsRequired
            )
            if (!optionsRequired) {
                Text(
                    "Ces choix (publicités) ne sont proposés que si la réglementation de ta région l'exige.",
                    fontSize = 12.sp,
                    color = TextSoft
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        if (!confirmWipe) {
            GlassButton(
                "Effacer toutes mes données",
                { confirmWipe = true },
                Modifier.fillMaxWidth(),
                primary = false
            )
        } else {
            Text("Effacer toutes mes données ?", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(
                "Prénom, objectif, apps bloquées, projets, statistiques et accords seront supprimés de ce " +
                    "téléphone. L'app redémarrera comme à la première ouverture. Cette action est définitive.",
                fontSize = 12.sp,
                color = TextSoft
            )
            Spacer(Modifier.height(10.dp))
            GlassButton(
                "Effacer définitivement",
                {
                    DataWipe.clearAll(ctx)
                    confirmWipe = false
                    ctx.findActivity()?.recreate()
                },
                Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            GlassButton("Annuler", { confirmWipe = false }, Modifier.fillMaxWidth(), primary = false)
        }
    }
}
