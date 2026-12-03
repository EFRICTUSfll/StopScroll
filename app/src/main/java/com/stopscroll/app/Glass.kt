package com.stopscroll.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.ceil
import kotlin.math.roundToInt

// ---------- Palette (inspirée de la photo : océan, lavande, soleil, menthe) ----------
internal val GlassBlue = Color(0xFF2A86FF)
internal val GlassMint = Color(0xFF3DDC97)
internal val GlassGold = Color(0xFFFFD24D)
internal val GlassLav = Color(0xFFB7A6F2)
internal val TextSoft = Color(0xB3FFFFFF)

// ---------- Fond animé : des taches de couleur qui dérivent lentement ----------
@Composable
fun GlassBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val t = rememberInfiniteTransition(label = "bg")
    val a = t.animateFloat(
        initialValue = 0f, targetValue = 1f, label = "a",
        animationSpec = infiniteRepeatable(tween(18000, easing = LinearEasing), RepeatMode.Reverse)
    )
    val b = t.animateFloat(
        initialValue = 0f, targetValue = 1f, label = "b",
        animationSpec = infiniteRepeatable(tween(23000, easing = LinearEasing), RepeatMode.Reverse)
    )
    val c = t.animateFloat(
        initialValue = 0f, targetValue = 1f, label = "c",
        animationSpec = infiniteRepeatable(tween(29000, easing = LinearEasing), RepeatMode.Reverse)
    )

    Box(
        modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0E6BC8), Color(0xFF0A4A9E), Color(0xFF072F6B))
                )
            )
    ) {
        // Les valeurs animées sont lues uniquement au dessin : pas de recomposition en continu
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            fun blob(color: Color, cx: Float, cy: Float, r: Float) {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(color, Color.Transparent),
                        center = Offset(cx, cy),
                        radius = r
                    ),
                    radius = r,
                    center = Offset(cx, cy)
                )
            }
            blob(Color(0xCC49B7FF), w * (0.15f + 0.5f * a.value), h * (0.12f + 0.2f * b.value), w * 0.85f)
            blob(Color(0xB3B8A5F5), w * (0.9f - 0.6f * b.value), h * (0.45f + 0.15f * c.value), w * 0.8f)
            blob(Color(0x99FFD34D), w * (0.2f + 0.4f * c.value), h * (0.92f - 0.2f * a.value), w * 0.65f)
            blob(Color(0x8034D6A0), w * (0.85f - 0.3f * a.value), h * (0.78f + 0.1f * b.value), w * 0.55f)
        }
        content()
    }
}

// ---------- Le verre : transparence, reflet, liseré lumineux ----------
fun Modifier.glass(
    shape: Shape = RoundedCornerShape(30.dp),
    tint: Color = Color.White,
    intensity: Float = 1f
): Modifier = this
    .clip(shape)
    .background(
        Brush.linearGradient(
            listOf(
                tint.copy(alpha = (0.30f * intensity).coerceAtMost(0.95f)),
                tint.copy(alpha = (0.10f * intensity).coerceAtMost(0.80f))
            )
        )
    )
    .drawBehind {
        if (size.width > 0f && size.height > 0f) {
            // reflet spéculaire en haut à gauche
            drawRect(
                Brush.radialGradient(
                    listOf(Color.White.copy(alpha = (0.32f * intensity).coerceAtMost(0.6f)), Color.Transparent),
                    center = Offset(size.width * 0.2f, 0f),
                    radius = size.width * 0.9f
                )
            )
            // lueur de réfraction en bas
            drawRect(
                Brush.verticalGradient(
                    listOf(Color.Transparent, Color.White.copy(alpha = 0.10f)),
                    startY = size.height * 0.55f,
                    endY = size.height
                )
            )
        }
    }
    .border(
        1.2.dp,
        Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = 0.85f),
                Color.White.copy(alpha = 0.10f),
                Color.White.copy(alpha = 0.45f)
            )
        ),
        shape
    )

// ---------- Animation au toucher : petit rebond élastique ----------
fun Modifier.pressable(onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale = animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = spring(dampingRatio = 0.4f, stiffness = 600f),
        label = "press"
    )
    this
        .graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        }
        .clickable(interactionSource = source, indication = null, onClick = onClick)
}

// ---------- Entrée en cascade (une seule fois à l'ouverture de l'écran) ----------
@Composable
fun Modifier.staggerIn(index: Int): Modifier {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(index * 70L)
        anim.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow))
    }
    return this.graphicsLayer {
        alpha = anim.value.coerceIn(0f, 1f)
        translationY = (1f - anim.value) * 56f
        val s = 0.94f + 0.06f * anim.value
        scaleX = s
        scaleY = s
    }
}

// ---------- Composants ----------
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(30.dp),
    padding: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier.glass(shape).padding(padding), content = content)
}

@Composable
fun GlassCircle(
    diameter: Dp,
    modifier: Modifier = Modifier,
    tint: Color = Color.White,
    intensity: Float = 1f,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier.size(diameter).glass(CircleShape, tint, intensity),
        contentAlignment = Alignment.Center,
        content = content
    )
}

@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    enabled: Boolean = true
) {
    Box(
        modifier
            .alpha(if (enabled) 1f else 0.45f)
            .pressable { if (enabled) onClick() }
            .glass(
                RoundedCornerShape(50),
                tint = if (primary) GlassBlue else Color.White,
                intensity = if (primary) 1.9f else 1f
            )
            .padding(horizontal = 22.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Color.White)
    }
}

@Composable
fun GlassTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default
) {
    Box(
        modifier
            .fillMaxWidth()
            .glass(RoundedCornerShape(22.dp), intensity = 0.8f)
            .padding(horizontal = 18.dp, vertical = 16.dp)
    ) {
        if (value.isEmpty()) {
            Text(placeholder, color = Color.White.copy(alpha = 0.5f), fontSize = 17.sp)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = Color.White, fontSize = 17.sp),
            cursorBrush = SolidColor(Color.White),
            keyboardOptions = keyboardOptions,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun GlassCheck(checked: Boolean, onChange: (Boolean) -> Unit) {
    val fill = animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 420f),
        label = "check"
    )
    val tint by animateColorAsState(if (checked) GlassMint else Color.White, label = "checkTint")
    Box(
        Modifier
            .size(32.dp)
            .pressable { onChange(!checked) }
            .glass(CircleShape, tint = tint, intensity = if (checked) 2.2f else 1f),
        contentAlignment = Alignment.Center
    ) {
        Text(
            "✓",
            fontWeight = FontWeight.Bold,
            modifier = Modifier.graphicsLayer {
                scaleX = fill.value
                scaleY = fill.value
                alpha = fill.value.coerceIn(0f, 1f)
            }
        )
    }
}

@Composable
fun GlassSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    val pos = animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
        label = "switch"
    )
    val tint by animateColorAsState(if (checked) GlassMint else Color.White, label = "switchTint")
    Box(
        Modifier
            .width(58.dp)
            .height(34.dp)
            .pressable { onChange(!checked) }
            .glass(RoundedCornerShape(50), tint = tint, intensity = if (checked) 1.8f else 1f)
            .padding(3.dp)
    ) {
        Box(
            Modifier
                .offset { IntOffset((pos.value * 24.dp.toPx()).roundToInt(), 0) }
                .size(28.dp)
                .glass(CircleShape, intensity = 2.6f)
        )
    }
}

@Composable
fun StatusPill(ok: Boolean) {
    val t = rememberInfiniteTransition(label = "pulse")
    val a = t.animateFloat(
        initialValue = 0.35f, targetValue = 1f, label = "pulseA",
        animationSpec = infiniteRepeatable(tween(1200, easing = FastOutSlowInEasing), RepeatMode.Reverse)
    )
    Row(
        Modifier
            .glass(RoundedCornerShape(50))
            .padding(horizontal = 13.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(9.dp)
                .graphicsLayer { alpha = a.value }
                .background(if (ok) GlassMint else GlassGold, CircleShape)
        )
        Spacer(Modifier.width(7.dp))
        Text(if (ok) "Protégé" else "À configurer", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Jauge verticale façon curseur du centre de contrôle iOS. */
@Composable
fun GlassGauge(progress: Float, icon: String, modifier: Modifier = Modifier) {
    val p = animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessVeryLow),
        label = "gauge"
    )
    Box(
        modifier
            .glass(RoundedCornerShape(33.dp), intensity = 1f)
            .drawBehind {
                val fillH = size.height * p.value
                if (fillH > 0f) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.96f), Color.White.copy(alpha = 0.78f))
                        ),
                        topLeft = Offset(0f, size.height - fillH),
                        size = Size(size.width, fillH)
                    )
                }
            },
        contentAlignment = Alignment.BottomCenter
    ) {
        Text(icon, fontSize = 24.sp, modifier = Modifier.padding(bottom = 16.dp))
    }
}

/** Nombre qui monte jusqu'à sa valeur. */
@Composable
fun CountUpText(
    target: Float,
    format: (Float) -> String,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight = FontWeight.Light,
    color: Color = Color.White
) {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(target) { anim.animateTo(target, tween(1100, easing = FastOutSlowInEasing)) }
    Text(
        format(anim.value),
        fontSize = fontSize,
        fontWeight = fontWeight,
        color = color,
        letterSpacing = (-1).sp,
        modifier = modifier
    )
}

/** Anneau de compte à rebours. */
@Composable
fun CountdownRing(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    diameter: Dp = 84.dp,
    totalSeconds: Int = 5
) {
    val secs = ceil((1f - progress()) * totalSeconds).toInt().coerceIn(0, totalSeconds)
    Box(modifier.size(diameter), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 7.dp.toPx()
            val inset = stroke / 2f
            drawCircle(
                color = Color.White.copy(alpha = 0.22f),
                radius = (size.minDimension - stroke) / 2f,
                style = Stroke(stroke)
            )
            drawArc(
                color = Color.White,
                startAngle = -90f,
                sweepAngle = 360f * progress(),
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = Size(size.width - stroke, size.height - stroke),
                style = Stroke(stroke, cap = StrokeCap.Round)
            )
        }
        Text("$secs", fontSize = 28.sp, fontWeight = FontWeight.Light)
    }
}

/** Coche « Validé » qui apparaît avec un rebond. */
@Composable
fun ValidatedBadge(diameter: Dp = 72.dp) {
    val s = remember { Animatable(0f) }
    LaunchedEffect(Unit) { s.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 260f)) }
    Box(
        Modifier
            .size(diameter)
            .graphicsLayer {
                scaleX = s.value
                scaleY = s.value
            }
            .glass(CircleShape, tint = GlassMint, intensity = 2.4f),
        contentAlignment = Alignment.Center
    ) {
        Text("✓", fontSize = 34.sp, fontWeight = FontWeight.Bold)
    }
}

/** Ligne d'étape de configuration. */
@Composable
fun GlassStep(
    number: Int,
    title: String,
    subtitle: String,
    done: Boolean,
    buttonText: String,
    onClick: () -> Unit
) {
    val tint by animateColorAsState(if (done) GlassMint else Color.White, label = "stepTint")
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        GlassCircle(36.dp, tint = tint, intensity = if (done) 2.2f else 1f) {
            Text(if (done) "✓" else number.toString(), fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Text(subtitle, color = TextSoft, fontSize = 13.sp)
        }
        if (!done) GlassButton(buttonText, onClick)
    }
}

/** Petit point qui pulse : indique les données « en direct ». */
@Composable
fun LiveDot() {
    val t = rememberInfiniteTransition(label = "live")
    val a = t.animateFloat(
        initialValue = 0.25f, targetValue = 1f, label = "liveA",
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse)
    )
    Box(
        Modifier
            .size(8.dp)
            .graphicsLayer { alpha = a.value }
            .background(GlassMint, CircleShape)
    )
}
