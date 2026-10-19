package mtgoracle.ui.board

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import mtgoracle.ui.kit.ClickTarget
import mtgoracle.ui.kit.GridText
import mtgoracle.ui.kit.cells
import mtgoracle.ui.kit.clickTarget
import mtgoracle.ui.kit.region
import mtgoracle.ui.theme.LocalCells
import mtgoracle.ui.theme.Palette

/** Cells one notch of the mouse wheel moves a lane sideways. */
private const val WHEEL_COLS = 12

/**
 * How many of [slots] lie out of view left and right of a lane scrolled [offset] cells, [cols] wide:
 * left, a card whose left edge (its name) is cut; right, one whose visible strip doesn't fit (layBand's rule).
 */
fun hiddenBeside(slots: List<SlotPlace>, offset: Int, cols: Int): Pair<Int, Int> =
    slots.count { it.x < offset } to slots.count { it.x + minOf(it.visible, MIN_VISIBLE_COLS) > offset + cols }

/**
 * A lane of [contentCols] in a window [cols] wide: the hand, or a band of the
 * table that overlapped its cards as far as allowed and still didn't fit.
 * With [scrolls] the mouse wheel moves it sideways (a plain wheel did nothing,
 * and a hand of 42 after Tamiyo's ultimate could not be looked through: the
 * user, 2026-10-19), and `◂ +N` / `+N ▸` say how many cards lie out of view,
 * counted as it moves, and page it when clicked. [name] names its regions.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ScrollLane(
    name: String, scrolls: Boolean, slots: List<SlotPlace>, contentCols: Int, cols: Int, rows: Int,
    modifier: Modifier = Modifier, state: ScrollState = rememberScrollState(), content: @Composable () -> Unit,
) {
    val cells = LocalCells.current
    val scope = rememberCoroutineScope()
    fun page(by: Int) = scope.launch { state.animateScrollTo((state.value + by * cells.width).toInt().coerceIn(0, state.maxValue)) }
    Box(modifier) {
        val lane = if (!scrolls) Modifier.fillMaxSize() else Modifier.fillMaxSize().horizontalScroll(state).region("$name-scroll")
            // Sideways input (a trackpad, Shift+wheel) is the scroll's own; the plain wheel's vertical turn moves it too.
            .onPointerEvent(PointerEventType.Scroll) { event ->
                val change = event.changes.firstOrNull() ?: return@onPointerEvent
                val turn = change.scrollDelta.y
                if (change.isConsumed || turn == 0f) return@onPointerEvent
                change.consume()
                scope.launch { state.scrollBy(turn * WHEEL_COLS * cells.width) }
            }
        Box(lane) { Box(Modifier.cells(contentCols, rows)) { content() } }
        if (!scrolls) return@Box
        val (left, right) = hiddenBeside(slots, (state.value / cells.width).toInt(), cols)
        val pageCols = maxOf(1, cols * 3 / 4)
        if (left > 0) GridText(" ◂ +$left ", Modifier.align(Alignment.TopStart).zIndex(5000f)
            .clickTarget(ClickTarget.Control("$name-left"), { page(-pageCols) }, mark = false), color = Palette.accent, background = Palette.background, bold = true)
        if (right > 0) GridText(" +$right ▸", Modifier.align(Alignment.TopEnd).zIndex(5000f)
            .clickTarget(ClickTarget.Control("$name-right"), { page(pageCols) }, mark = false), color = Palette.accent, background = Palette.background, bold = true)
    }
}
