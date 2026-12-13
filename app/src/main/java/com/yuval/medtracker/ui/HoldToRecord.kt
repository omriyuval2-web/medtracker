package com.yuval.medtracker.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yuval.medtracker.R
import com.yuval.medtracker.ui.theme.LocalIsDark
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** How long the big time button must be held to record. */
const val HOLD_TO_RECORD_MS = 1000

/**
 * The big time button on Record: shows [at] and, under it, [label] ("Hold to record now").
 * Holding it for [HOLD_TO_RECORD_MS] sweeps a clock hand round clockwise, filling the button with
 * Today's "recorded" blue. Letting go early winds it back.
 *
 * [onPress] runs when the finger goes down; returning false (e.g. the form isn't complete) starts
 * nothing. When the hold completes, [onHeld] decides: true = recorded (the button pulses, shows
 * "Recorded", and [onDone] runs shortly after); false = not yet (e.g. a "Record anyway?" question
 * opened), and the button winds back.
 *
 * [frozenProgress] / [frozenDone] / [frozenScale] draw one still frame (mock-ups only).
 */
@Composable
fun HoldToRecordButton(
    at: Long,
    label: String,
    modifier: Modifier = Modifier,
    onPress: () -> Boolean = { true },
    onHeld: () -> Boolean = { true },
    onDone: () -> Unit = {},
    frozenProgress: Float? = null,
    frozenDone: Boolean = false,
    frozenScale: Float? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val press by androidx.compose.runtime.rememberUpdatedState(onPress)
    val held by androidx.compose.runtime.rememberUpdatedState(onHeld)
    val finished by androidx.compose.runtime.rememberUpdatedState(onDone)
    val progress = remember { Animatable(0f) }
    val pulse = remember { Animatable(1f) }
    var done by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf<Job?>(null) }

    fun bump(size: Float) = scope.launch {
        pulse.snapTo(1f)
        pulse.animateTo(1f, keyframes { durationMillis = 260; size at 90; 1f at 260 })
    }

    val p = frozenProgress ?: progress.value
    val isDone = frozenDone || done
    val scale = frozenScale ?: pulse.value

    val c = MaterialTheme.colorScheme
    val dark = LocalIsDark.current
    val recorded = if (dark) lerp(c.primaryContainer, c.primary, 0.2f) else c.primaryContainer
    val idle = lerp(c.surface, recorded, if (dark) 0.35f else 0.3f)
    val hand = c.primary
    val shape = MaterialTheme.shapes.large

    val date = localDate(at)
    val today = LocalDate.now()
    val dayText = when (date) {
        today, today.minusDays(1) -> stringResource(R.string.record_clock_day, context.fmtDayHeader(date), fmtShortDay(date))
        else -> context.fmtDayHeader(date)
    }

    Box(
        modifier
            .fillMaxWidth()
            .scale(scale)
            .clip(shape)
            .background(if (isDone) recorded else idle)
            .drawBehind {
                if (!isDone && p > 0f) {
                    // The swept part, clockwise from 12 o'clock, then the clock hand on its edge.
                    val r = hypot(size.width, size.height) / 2f
                    val center = Offset(size.width / 2f, size.height / 2f)
                    drawArc(
                        color = recorded,
                        startAngle = -90f,
                        sweepAngle = 360f * p,
                        useCenter = true,
                        topLeft = Offset(center.x - r, center.y - r),
                        size = Size(2 * r, 2 * r),
                    )
                    val a = Math.toRadians((-90.0 + 360.0 * p))
                    drawLine(
                        color = hand,
                        start = center,
                        end = Offset(center.x + r * cos(a).toFloat(), center.y + r * sin(a).toFloat()),
                        strokeWidth = 3.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
            .border(2.dp, hand.copy(alpha = 0.45f), shape)
            .then(
                if (frozenProgress != null || frozenDone) Modifier
                else Modifier.pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown()
                        if (done || !press()) return@awaitEachGesture
                        bump(1.04f)
                        job?.cancel()
                        job = scope.launch {
                            val left = ((1f - progress.value) * HOLD_TO_RECORD_MS).toInt().coerceAtLeast(1)
                            progress.animateTo(1f, tween(left, easing = LinearEasing))
                            if (held()) {
                                done = true
                                bump(1.07f)
                                delay(650)
                                finished()
                            } else {
                                progress.animateTo(0f, tween(250))
                            }
                        }
                        val up = waitForUpOrCancellation()
                        if (!done && progress.value < 1f) {
                            job?.cancel()
                            scope.launch { progress.animateTo(0f, tween(250)) }
                        }
                        up?.consume()
                    }
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(vertical = 16.dp, horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(fmtClock(at), style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold, color = c.onPrimaryContainer)
            Text(dayText, style = MaterialTheme.typography.titleMedium, color = c.onPrimaryContainer, textAlign = TextAlign.Center)
            if (isDone) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Check, null, tint = c.primary, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.record_saved), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = c.onPrimaryContainer)
                }
            } else {
                Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = c.onPrimaryContainer)
            }
        }
    }
}
