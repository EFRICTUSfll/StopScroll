package com.stopscroll.app

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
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

/** Premier lancement : on demande le prénom. */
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
            text = "Commencer",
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
