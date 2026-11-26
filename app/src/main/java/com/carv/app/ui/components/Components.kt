package com.carv.app.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.carv.app.ui.theme.*

/** Spring press feedback; keeps animation on the render thread (graphicsLayer) for 120 Hz smoothness. */
fun Modifier.pressable(onClick: () -> Unit): Modifier = composed {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(
        if (pressed) 0.96f else 1f, spring(dampingRatio = 0.55f, stiffness = 500f), label = "press",
    )
    this.graphicsLayer { scaleX = s; scaleY = s }
        .clickable(interactionSource = src, indication = null, onClick = onClick)
}

/** Glass surface: translucent gradient + hairline border. Cheap (no blur) to protect frame rate. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    corner: Int = 24,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val dark = MaterialTheme.colorScheme.background.luminanceDark()
    val base = if (dark) Color.White else Color.Black
    val shape = RoundedCornerShape(corner.dp)
    val m = modifier
        .clip(shape)
        .background(Brush.verticalGradient(listOf(base.copy(alpha = if (dark) 0.10f else 0.06f), base.copy(alpha = if (dark) 0.04f else 0.02f))))
        .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outline), shape)
        .let { if (onClick != null) it.pressable(onClick) else it }
    Box(m, content = content)
}

private fun Color.luminanceDark() = (red * 0.299f + green * 0.587f + blue * 0.114f) < 0.5f

@Composable
fun StatusDot(color: Color, pulse: Boolean, size: Int = 10) {
    val t = rememberInfiniteTransition(label = "pulse")
    val a by t.animateFloat(1f, if (pulse) 0.25f else 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "a")
    val sc by t.animateFloat(1f, if (pulse) 1.4f else 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "s")
    Box(Modifier.size((size * 2).dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(size.dp).graphicsLayer { scaleX = sc; scaleY = sc; alpha = a * 0.4f }.background(color, CircleShape))
        Box(Modifier.size(size.dp).background(color, CircleShape))
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier.padding(vertical = 8.dp))
}

@Composable
fun AccentGradient() = Brush.linearGradient(listOf(Accent, Accent2))
