package com.stopscroll.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun StopScrollTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = GlassBlue,
            background = Color(0xFF072F6B),
            surface = Color(0xFF0A4A9E),
            onBackground = Color.White,
            onSurface = Color.White
        ),
        content = content
    )
}

/** Premier lancement, étape 1 : on demande le prénom. */
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf("") }

    val t = rememberInfiniteTransition(label = "float")
    val y = t.animateFloat(
        initialValue = -8f, targetValue = 8f, label = "floatY",
        animationSpec = infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse)
    )

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        GlassCircle(
            diameter = 96.dp,
            modifier = Modifier
                .graphicsLayer { translationY = y.value * density }
                .staggerIn(0),
            intensity = 1.4f
        ) { Text("🚀", fontSize = 40.sp) }

        Text(
            "StopScroll",
            fontSize = 40.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-1).sp,
            modifier = Modifier.staggerIn(1)
        )
        Text(
            "Libère du temps pour ce qui compte : ton projet, ton business, ta vie.",
            color = TextSoft,
            fontSize = 16.sp,
            modifier = Modifier.staggerIn(2)
        )
        Spacer(Modifier.height(8.dp))
        GlassTextField(
            value = name,
            onValueChange = { name = it },
            placeholder = "Ton prénom",
            modifier = Modifier.staggerIn(3)
        )
        GlassButton(
            text = "Continuer",
            onClick = {
                Store.setName(ctx, name)
                onDone()
            },
            enabled = name.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .staggerIn(4)
        )
    }
}

/** Étape 2 : choix du mode. */
@Composable
fun ModeScreen(onDone: () -> Unit) {
    val ctx = LocalContext.current
    var selected by remember { mutableStateOf(Modes.FOCUS) }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
    ) {
        Text(
            "Choisis ton mode",
            fontSize = 34.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp,
            modifier = Modifier.staggerIn(0)
        )
        Text(
            "Tu pourras en changer à tout moment dans les réglages.",
            color = TextSoft,
            fontSize = 15.sp,
            modifier = Modifier.staggerIn(1)
        )
        Spacer(Modifier.height(4.dp))
        ModeOption(
            emoji = "🎯",
            title = "Mode focus",
            description = "Reels et TikTok bloqués. Les messages Instagram restent libres.",
            selected = selected == Modes.FOCUS,
            onClick = { selected = Modes.FOCUS },
            modifier = Modifier.staggerIn(2)
        )
        ModeOption(
            emoji = "🧘",
            title = "Mode conscient",
            description = "Aucune limite. Un rappel après 5 min sur TikTok, puis à 25 min.",
            selected = selected == Modes.CONSCIOUS,
            onClick = { selected = Modes.CONSCIOUS },
            modifier = Modifier.staggerIn(3)
        )
        Spacer(Modifier.height(4.dp))
        GlassButton(
            text = "Commencer",
            onClick = {
                Store.setMode(ctx, selected)
                onDone()
            },
            modifier = Modifier
                .fillMaxWidth()
                .staggerIn(4)
        )
    }
}

/** Carte de choix de mode (utilisée à l'accueil et dans les réglages). */
@Composable
fun ModeOption(
    emoji: String,
    title: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tint by animateColorAsState(if (selected) GlassBlue else Color.White, label = "modeTint")
    val intensity by animateFloatAsState(
        targetValue = if (selected) 1.8f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 400f),
        label = "modeIntensity"
    )
    Row(
        modifier
            .fillMaxWidth()
            .pressable(onClick)
            .glass(RoundedCornerShape(28.dp), tint = tint, intensity = intensity)
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        GlassCircle(52.dp, intensity = 1.2f) { Text(emoji, fontSize = 24.sp) }
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text(description, fontSize = 13.sp, color = TextSoft)
        }
        if (selected) Text("✓", fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}
