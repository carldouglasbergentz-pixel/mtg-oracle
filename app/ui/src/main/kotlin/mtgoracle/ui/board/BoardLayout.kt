package mtgoracle.ui.board

/**
 * The viewer's own arrangement of the board — where they dragged the stack
 * box, whether they folded it — which the app persists. The board's
 * geometry itself is fixed; nothing here moves a card.
 */
data class BoardLayout(
    /** Top-left of the stack box in cells from the window's corner; null: anchored at the midline. */
    val stackCol: Int? = null,
    val stackRow: Int? = null,
    /** Folded to a one-line `stack: N` bar (S). */
    val stackCollapsed: Boolean = false,
    /** Each player's zone column, in cells (drag its edge, Ctrl+Shift+←/→). */
    val zoneCols: Int = ZONE_COLS,
    /** The right column — zoom, stack list, log — in cells (drag its edge, Ctrl+←/→). */
    val sideCols: Int = SIDE_COLS,
    /** Tapped cards turned a quarter, as on a real table (R); off, they only shift a cell and take the tapped tone. */
    val rotateTapped: Boolean = true,
    /** The log pane shows each step of a turn (L); off, only what happened: most of a game's lines are steps. */
    val logSteps: Boolean = true,
    /** Where each graveyard and exile panel was dragged, in cells from the window's corner, by ZonePanelKey.id; absent: beside its zone column. */
    val panels: Map<String, Pair<Int, Int>> = emptyMap(),
    /**
     * The zone panels left open, by ZonePanelKey.id, the last opened last (drawn on top): opened again on the next
     * board, where they had to be reopened every game (the user, 2026-10-19).
     */
    val openPanels: List<String> = emptyList(),
    /** Top-left of the "shown to you" panel where it was dragged, in cells; null: mid-table, where it covers no card. */
    val revealCol: Int? = null,
    val revealRow: Int? = null,
)

/** [pos] kept inside a window of [total] cells for something [size] cells long. */
fun clampCells(pos: Int, size: Int, total: Int): Int = pos.coerceIn(0, maxOf(0, total - size))

/** The narrowest each pane may be: the stop ladder's two columns; the zoom pane's card; the table itself. */
const val MIN_ZONE_COLS = ZONE_COLS
const val MAX_ZONE_COLS = 60
const val MIN_SIDE_COLS = 32
const val MIN_FIELD_COLS = 60

/**
 * The pane widths a window of [totalCols] can hold: each within its own
 * bounds, and the table keeps [MIN_FIELD_COLS] — the side column gives way
 * first, since the table is what you play on. Applied on every layout, so a
 * shrinking window re-clamps without anyone asking.
 */
fun BoardLayout.clampedTo(totalCols: Int): BoardLayout {
    val zone = zoneCols.coerceIn(MIN_ZONE_COLS, MAX_ZONE_COLS)
    val side = sideCols.coerceIn(MIN_SIDE_COLS, maxOf(MIN_SIDE_COLS, totalCols - zone - MIN_FIELD_COLS))
    val zoneFit = zone.coerceAtMost(maxOf(MIN_ZONE_COLS, totalCols - side - MIN_FIELD_COLS))
    return copy(zoneCols = zoneFit, sideCols = side)
}
