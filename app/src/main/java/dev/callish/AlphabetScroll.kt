package dev.callish

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.ui.platform.LocalView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

internal data class Stop(val label: String, val index: Int)

// Preserve Android's localized ordering. Include the two section headings in the row offsets.
internal fun alphabetStops(favoriteRows: Int, others: List<Person>): List<Stop> = buildList {
    if (favoriteRows > 0) add(Stop("★", 0))
    val offset = if (favoriteRows == 0) 0 else favoriteRows + 2
    others.forEachIndexed { i, person ->
        val initial = person.name.firstOrNull { !it.isWhitespace() }
        val label = if (initial != null && initial.isLetter()) initial.uppercase() else "#"
        if (lastOrNull()?.label != label) add(Stop(label, offset + i))
    }
}

@Composable
internal fun BoxScope.AlphabetScroll(state: LazyListState, stops: List<Stop>) {
    if (stops.size < 2 || (!state.canScrollForward && !state.canScrollBackward)) return
    var drag by remember(stops) { mutableStateOf<Float?>(null) }
    var visible by remember { mutableStateOf(false) }
    val busy = state.isScrollInProgress || drag != null
    LaunchedEffect(busy) {
        if (!busy) delay(2000)
        visible = busy
    }
    val opacity by animateFloatAsState(if (visible) 1f else 0f, label = "Scroll handle")
    if (opacity == 0f && !visible) return

    val view = LocalView.current
    val tick = if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_TICK
        else HapticFeedbackConstants.CLOCK_TICK
    val last = stops.lastIndex
    val current by remember(state, stops) {
        derivedStateOf {
            if (!state.canScrollForward) last
            else stops.indexOfLast { it.index <= state.firstVisibleItemIndex }.coerceAtLeast(0)
        }
    }
    BoxWithConstraints(Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(104.dp).alpha(opacity)) {
        val travel = with(LocalDensity.current) { (maxHeight - 56.dp).toPx().coerceAtLeast(1f) }
        val fraction = drag ?: (current.toFloat() / last)
        val active = (fraction * last).roundToInt()
        val position = Modifier.offset { IntOffset(0, (fraction * travel).roundToInt()) }
        if (drag != null) {
            Surface(position.size(56.dp), shape = CircleShape, color = MaterialTheme.colorScheme.primary,
                shadowElevation = 4.dp) {
                Box(contentAlignment = Alignment.Center) {
                    Text(stops[active].label, style = MaterialTheme.typography.headlineMedium)
                }
            }
        }
        val start by rememberUpdatedState(fraction)
        Box(position.align(Alignment.TopEnd).size(32.dp, 56.dp)
            .semantics {
                contentDescription = "Scroll by letter"
                stateDescription = stops[active].label
                progressBarRangeInfo = ProgressBarRangeInfo(active.toFloat(), 0f..last.toFloat(), last - 1)
                setProgress {
                    state.requestScrollToItem(stops[it.roundToInt().coerceIn(0, last)].index)
                    true
                }
            }
            .pointerInput(stops, travel, view) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    val origin = start
                    var previousStop = (origin * last).roundToInt()
                    drag = origin
                    try {
                        verticalDrag(down.id) { change ->
                            // Use deltas so several events can arrive before the handle is redrawn.
                            val next = ((drag ?: origin) + (change.position.y - change.previousPosition.y) / travel).coerceIn(0f, 1f)
                            drag = next
                            val nextStop = (next * last).roundToInt()
                            if (nextStop != previousStop) {
                                // One tick per displayed change, even when a fast drag skips letters.
                                previousStop = nextStop
                                view.performHapticFeedback(tick)
                                state.requestScrollToItem(stops[nextStop].index)
                            }
                            change.consume()
                        }
                    } finally {
                        drag = null
                    }
                }
            }, contentAlignment = Alignment.CenterEnd) {
            Spacer(Modifier.padding(end = 4.dp).width(if (drag == null) 6.dp else 10.dp)
                .height(48.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
        }
    }
}
