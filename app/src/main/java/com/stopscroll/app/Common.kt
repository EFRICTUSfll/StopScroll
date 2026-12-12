package com.stopscroll.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * Délai minimal (secondes) avant de pouvoir regarder la pub qui débloque quelque chose.
 * La pub ne raccourcit jamais l'attente : même une pub de 5 secondes passe après ce délai.
 */
const val MIN_FRICTION_SECONDS = 10

/** Icône réelle de l'app installée, ou une initiale si elle est introuvable. */
@Composable
fun AppIcon(packages: Collection<String>, name: String, size: Dp) {
    val ctx = LocalContext.current
    val icon = remember(name) { packages.firstNotNullOfOrNull { AppUsageProvider.iconOf(ctx, it) } }
    if (icon != null) {
        Image(
            bitmap = icon,
            contentDescription = null,
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(size * 0.27f))
        )
    } else {
        GlassCircle(size) {
            Text(name.take(1).uppercase(), fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        }
    }
}

/** Choix entre plusieurs options, en une ligne. */
@Composable
fun SegmentedChoice(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier
            .fillMaxWidth()
            .glass(RoundedCornerShape(50), intensity = 0.8f)
            .padding(4.dp)
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier
                    .weight(1f)
                    .pressable { onSelect(i) }
                    .then(
                        if (on) Modifier.glass(RoundedCornerShape(50), tint = GlassBlue, intensity = 1.8f)
                        else Modifier
                    )
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    fontSize = 13.sp,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (on) Color.White else TextSoft
                )
            }
        }
    }
}

/** Bouton qui ne devient actif qu'après quelques secondes de réflexion. */
@Composable
fun ReflectButton(
    text: String,
    seconds: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var left by remember { mutableStateOf(seconds) }
    LaunchedEffect(Unit) {
        while (left > 0) {
            delay(1000)
            left -= 1
        }
    }
    GlassButton(
        text = if (left > 0) "$text ($left s)" else text,
        onClick = onClick,
        enabled = left == 0,
        modifier = modifier
    )
}
