package com.stopscroll.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    private var refreshKey by mutableIntStateOf(0)

    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        Notifier.ensureChannels(this)
        // Le mode diagnostic n'existe pas dans la version publiée : on efface ce qui aurait pu rester
        if (!BuildConfig.DEBUG) {
            Store.setDiagEnabled(this, false)
            Store.setDiag(this, "")
        }
        // Consentement publicitaire : aucune pub n'est lancée avant son résultat (voir AdConsent)
        AdConsent.start(this)
        ReportScheduler.schedule(this)
        if (Build.VERSION.SDK_INT >= 33) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent {
            StopScrollTheme {
                Surface(Modifier.fillMaxSize(), color = Color.Transparent, contentColor = Color.White) {
                    val ctx = LocalContext.current
                    var hasName by remember { mutableStateOf(Store.getName(ctx).isNotBlank()) }
                    var hasMode by remember { mutableStateOf(Store.getMode(ctx).isNotBlank()) }
                    var hasGoal by remember { mutableStateOf(Store.hasGoal(ctx)) }
                    val stage = if (!hasName) 0 else if (!hasMode) 1 else if (!hasGoal) 2 else 3
                    GlassBackground {
                        Crossfade(
                            targetState = stage,
                            animationSpec = tween(450),
                            label = "onboarding",
                            modifier = Modifier.fillMaxSize()
                        ) { st ->
                            when (st) {
                                0 -> OnboardingScreen { hasName = true }
                                1 -> ModeScreen { hasMode = true }
                                2 -> GoalScreen { hasGoal = true }
                                else -> MainApp(refreshKey)
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshKey++
    }
}

@Composable
fun MainApp(refreshKey: Int) {
    val ctx = LocalContext.current
    var tab by remember { mutableStateOf(0) }
    // Un changement d'accord (divulgation acceptée ou retirée) force l'accueil à relire son état
    val homeKey = refreshKey + Overlays.version

    Box(Modifier.fillMaxSize()) {
        Crossfade(
            targetState = tab,
            animationSpec = tween(320),
            label = "tabs",
            modifier = Modifier.fillMaxSize()
        ) { t ->
            when (t) {
                0 -> HomeScreen(homeKey)
                1 -> BlockScreen()
                2 -> StatsScreen(homeKey)
                3 -> ProjectsScreen()
                else -> SettingsScreen()
            }
        }
        // Voile de fondu : le contenu s'efface en approchant de la barre (ne capte aucun toucher)
        TabBarVeil(Modifier.align(Alignment.BottomCenter))
        GlassTabBar(
            selected = tab,
            onSelect = { newTab ->
                if (newTab != tab) {
                    // Pub plein écran désactivée par défaut (voir Ads.INTERSTITIAL_ENABLED)
                    ctx.findActivity()?.let { Ads.maybeShowInterstitial(it) }
                    tab = newTab
                }
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        )
        // Divulgations et mentions légales : par-dessus tout le reste
        Overlays.current?.let { OverlayHost(it) }
    }
}

// ---------- Lisibilité de la barre d'onglets ----------
// Toutes les couleurs dérivent du bas du dégradé de fond de l'app (0xFF072F6B, voir GlassBackground).

/** Couche de base sous le verre : atténue fortement le contenu qui passe derrière la barre. */
private val TabBarBase = Color(0xFF072F6B).copy(alpha = 0.72f)

/** Hauteur du voile au-dessus de la zone de la barre (56 dp de barre + 2 x 14 dp de marge = 84 dp, + 24 dp). */
private val TabBarVeilHeight = 108.dp

/** Transparent en haut, couleur du fond en bas (jamais totalement opaque). */
private val TabBarVeilBrush = Brush.verticalGradient(
    0f to Color(0xFF072F6B).copy(alpha = 0f),
    0.45f to Color(0xFF072F6B).copy(alpha = 0.55f),
    1f to Color(0xFF072F6B).copy(alpha = 0.92f)
)

private val TabLabelIdle = Color.White.copy(alpha = 0.9f)

/** Ombre très légère pour détacher les libellés du verre. */
private val TabLabelStyle = TextStyle(
    shadow = Shadow(color = Color(0x66062A5E), offset = Offset(0f, 1.5f), blurRadius = 4f)
)

@Composable
private fun TabBarVeil(modifier: Modifier = Modifier) {
    // Couvre aussi la zone des boutons ou du geste système, pour que le voile aille jusqu'au bas de l'écran
    val inset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Box(
        modifier
            .fillMaxWidth()
            .height(TabBarVeilHeight + inset)
            .background(TabBarVeilBrush)
    )
}

/**
 * Barre d'onglets flottante en verre, avec une pastille qui glisse. Texte seul, sans icônes.
 * Cinq onglets : le libellé de l'écran des statistiques est abrégé (« Stats ») pour tenir sur petit écran.
 */
@Composable
fun GlassTabBar(selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val items = listOf("Accueil", "Blocage", "Stats", "Projets", "Réglages")
    val pos = animateFloatAsState(
        targetValue = selected.toFloat(),
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 400f),
        label = "tabpos"
    )
    // Avec une police système très agrandie, le libellé grandit au plus de 15 % pour tenir dans la pilule
    val fontScale = LocalDensity.current.fontScale
    val labelSize = (12f * minOf(fontScale, 1.15f) / fontScale).sp
    val pill = RoundedCornerShape(50)

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(pill)
            .background(TabBarBase)
            .glass(pill, intensity = 1.2f)
            .padding(5.dp)
    ) {
        val itemW = maxWidth / items.size
        Box(
            Modifier
                .offset { IntOffset((itemW.toPx() * pos.value).roundToInt(), 0) }
                .width(itemW)
                .fillMaxHeight()
                .glass(pill, intensity = 2.0f)
        )
        Row(Modifier.fillMaxSize()) {
            items.forEachIndexed { i, label ->
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .pressable { onSelect(i) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        fontSize = labelSize,
                        fontWeight = if (i == selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (i == selected) Color.White else TabLabelIdle,
                        style = TabLabelStyle,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}
