package mtgoracle.ui.board

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import mtgoracle.core.model.BoardRef
import mtgoracle.core.model.BoardState
import mtgoracle.core.model.StackEntry
import mtgoracle.core.model.StackKind
import mtgoracle.ui.kit.Border
import mtgoracle.ui.kit.RuleLine
import mtgoracle.ui.kit.CardFace
import mtgoracle.ui.kit.CardFrame
import mtgoracle.ui.kit.CardMode
import mtgoracle.ui.kit.ClickTarget
import mtgoracle.ui.kit.Emphasis
import mtgoracle.ui.kit.FrameSize
import mtgoracle.ui.kit.GridText
import mtgoracle.ui.kit.boxBorder
import mtgoracle.ui.kit.chromeShape
import mtgoracle.ui.kit.cells
import mtgoracle.ui.kit.clickTarget
import mtgoracle.ui.kit.face
import mtgoracle.ui.kit.fit
import mtgoracle.ui.kit.region
import mtgoracle.ui.kit.wrap
import mtgoracle.ui.kit.cutText
import mtgoracle.ui.theme.LocalCells
import mtgoracle.ui.theme.Palette

/** The floating stack box's width, in cells. */
const val STACK_BOX_COLS = 56

/** The most rows one item's text takes before it is cut with `…` (the zoom pane has it whole). */
private const val ITEM_TEXT_ROWS = 6

/** The columns beside an item's frame. */
private fun textCols(mode: CardMode) = STACK_BOX_COLS - 2 - FrameSize.cols(mode) - 1

/** Rows one item takes: its frame, or its head, text and targets when they need more. */
fun stackItemRows(item: StackEntry, mode: CardMode): Int =
    maxOf(FrameSize.rows(mode), 2 + minOf(ITEM_TEXT_ROWS, wrap(item.text, textCols(mode)).size))

/** Rows the box takes with nothing on the stack: its border and the line that says so. */
const val EMPTY_STACK_ROWS = 3

/**
 * Columns the box takes with nothing on the stack: `stack` and `drag` on its top edge, a rule between. Up all game, the full width
 * stood empty over the table between spells (the user, 2026-10-19). It grows right from the same corner.
 */
const val EMPTY_STACK_COLS = 20

/** Rows the expanded box takes for [items], at most [maxRows]: each item's rows, a line between, the border. */
fun stackBoxRows(items: List<StackEntry>, mode: CardMode, maxRows: Int): Int =
    minOf(maxRows, 2 + items.sumOf { stackItemRows(it, mode) } + maxOf(0, items.size - 1)).coerceAtLeast(EMPTY_STACK_ROWS)

/** The folded bar's text; its width is the bar's width. */
fun stackBarText(items: Int) = " stack: $items · S opens "

/** What the source of a stack item shows: the card as it is now (a sacrificed fetch included), upright. */
fun StackEntry.face(): CardFace = source?.copy(tapped = false)?.face() ?: CardFace(sourceName, "", "", "", text, imageKey)

/**
 * The stack, drawn over the table: newest on top, each item its source's
 * card frame beside who put it there (▲ across the table, ▼ you), what kind
 * of object it is, its text and its targets. Solid, bordered, and draggable
 * by its top edge; clicking an item picks it when a prompt wants a stack
 * object. It takes no layout space — see BoardScreen for where it floats.
 * Empty, it is one line that says so. Only its handle and its items take the
 * pointer: a click anywhere else reaches the card beneath.
 */
@Composable
fun StackBox(
    board: BoardState,
    farId: Int,
    mode: CardMode,
    picks: Set<BoardRef>,
    rows: Int,
    onClick: (ClickTarget) -> Unit,
    onHover: (ClickTarget?) -> Unit,
    onDrag: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cells = LocalCells.current
    val density = LocalDensity.current
    val boxCols = if (board.stack.isEmpty()) EMPTY_STACK_COLS else STACK_BOX_COLS
    val inner = boxCols - 2
    val frameCols = FrameSize.cols(mode)
    val textCols = textCols(mode)
    Box(
        modifier.cells(boxCols, rows).chromeShape().background(Palette.background)
            .boxBorder(if (board.stack.isEmpty()) "stack" else "stack · ${board.stack.size} · top first", right = if (board.stack.isEmpty()) "drag" else "drag · S folds",
                border = Border.DOUBLE, color = if (board.stack.isEmpty()) Palette.dim else Palette.accent)
            .region("stack-box"),
    ) {
        // The top edge is the handle. The gesture outlives the recompositions it causes, so it reads the latest callbacks.
        val drag by rememberUpdatedState(onDrag)
        val dragEnd by rememberUpdatedState(onDragEnd)
        Box(Modifier.cells(boxCols, 1).region("stack-box-handle").pointerInput(Unit) {
            detectDragGestures(onDragEnd = { dragEnd() }, onDragCancel = { dragEnd() }) { change, amount -> change.consume(); drag(amount) }
        })
        Box(Modifier.padding(with(density) { cells.width.toDp() }, with(density) { cells.height.toDp() }).cells(inner, rows - 2)) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (board.stack.isEmpty()) GridText("empty", color = Palette.dim)
                board.stack.forEachIndexed { i, item ->
                    if (i > 0) RuleLine(inner)
                    val theirs = item.controllerId == farId
                    val pick = BoardRef.StackItem(item.id) in picks
                    var over by remember { mutableStateOf(false) }
                    val itemRows = stackItemRows(item, mode)
                    Row(Modifier.cells(inner, itemRows).clickTarget(ClickTarget.StackItem(item.id), onClick, onHover, onHoverChange = { over = it })) {
                        // In text mode the frame's own lines would be the text again, beside itself: the frame names the card only.
                        CardFrame(item.face().let { if (mode == CardMode.TEXT) it.copy(text = "") else it }, mode, if (pick) Emphasis.SELECTABLE else Emphasis.NONE, hovered = over)
                        Spacer(Modifier.width(with(density) { cells.width.toDp() }))
                        Column(Modifier.cells(textCols, itemRows)) {
                            val who = board.players.firstOrNull { it.id == item.controllerId }?.name?.substringBefore(" (") ?: item.controllerName
                            // The title says the top comes first; the item doesn't say it again.
                            val head = "${if (theirs) "▲" else "▼"} $who · ${kindLabel(item.kind)}"
                            GridText(fit(head, textCols), color = if (theirs) Palette.accent else Palette.foreground, bold = true)
                            val room = itemRows - 2
                            cutText(item.text, textCols, room).forEach { GridText(it) }
                            repeat(maxOf(0, room - wrap(item.text, textCols).size)) { GridText("") }
                            val targets = if (item.targetNames.isEmpty()) "" else "→ " + item.targetNames.joinToString(", ")
                            GridText(fit(targets, textCols), color = Palette.accent, bold = true)
                        }
                    }
                }
            }
        }
    }
}

/** The folded stack: one line on the header's rule, where no card lies. Click (or S) to open it. */
@Composable
fun StackBar(items: Int, onClick: (ClickTarget) -> Unit, modifier: Modifier = Modifier) {
    GridText(stackBarText(items), modifier.clickTarget(ClickTarget.Control("stack-bar"), onClick).region("stack-bar"),
        color = Palette.background, background = Palette.accent, bold = true)
}

private fun kindLabel(kind: StackKind) = when (kind) {
    StackKind.SPELL -> "spell"
    StackKind.ACTIVATED -> "activated ability"
    StackKind.TRIGGERED -> "triggered ability"
}
