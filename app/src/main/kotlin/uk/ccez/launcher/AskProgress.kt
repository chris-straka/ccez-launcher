package uk.ccez.launcher

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos

/** One light tap as the request starts, one confirmation when the answer
 * finishes. Streaming tokens, replaying history and cancellations stay quiet. */
@Composable internal fun AskFeedback(turns: List<AskTurn>) {
    val last = turns.lastOrNull() ?: return
    val waiting = !last.user && !last.done
    val haptics = LocalHapticFeedback.current
    val view = LocalView.current
    var started by remember(turns.size) { mutableStateOf(false) }
    LaunchedEffect(turns.size, waiting) {
        if (view.hasWindowFocus()) {
            if (waiting) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            else if (started && last.failed.isEmpty() && last.text.isNotBlank()) {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            }
        }
        started = waiting
    }
}

// Read the phase only when drawing. No text layout, scrolling or haptics per frame.
@Composable private fun wavePhase(): State<Float> = rememberInfiniteTransition(label = "Ask").animateFloat(
    initialValue = 0f, targetValue = (2 * PI).toFloat(),
    animationSpec = infiniteRepeatable(tween(1120, easing = LinearEasing)), label = "Wave",
)

@Composable internal fun AskWaiting() {
    val phase = wavePhase()
    Canvas(Modifier.size(56.dp, 22.dp).testTag("ask-waiting")
        .semantics { contentDescription = "Waiting for answer" }) {
        repeat(5) { i ->
            val lift = (0.5f + 0.5f * cos(phase.value - i * 0.78f))
            val pulse = lift * lift
            val x = (4 + 11 * i).dp.toPx()
            val radius = 6.dp.toPx() * pulse
            drawLine(Palette.accent.copy(alpha = .4f + .6f * lift),
                Offset(x, center.y - radius), Offset(x, center.y + radius),
                strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}

@Composable internal fun Modifier.streamingEnd(layout: () -> TextLayoutResult?): Modifier {
    val phase = wavePhase()
    return drawWithContent {
        drawContent()
        val result = layout() ?: return@drawWithContent
        val cursor = result.getCursorRect(result.layoutInput.text.length)
        val inset = 4.dp.toPx()
        val x = cursor.left.coerceIn(0f, size.width)
        drawLine(Palette.accent.copy(alpha = .7f + .3f * cos(phase.value)),
            Offset(x, cursor.top + inset), Offset(x, cursor.bottom - inset),
            strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
    }
}
