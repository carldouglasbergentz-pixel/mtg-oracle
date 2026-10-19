package mtgoracle.ui.board

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import mtgoracle.ui.kit.PaneDrag
import mtgoracle.ui.kit.PaneEdge
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.flow.MutableStateFlow
import mtgoracle.core.model.BoardRef
import mtgoracle.core.model.BoardState
import mtgoracle.core.model.ChoicePrompt
import mtgoracle.core.model.DistributePrompt
import mtgoracle.core.model.GameSeat
import mtgoracle.core.model.InputKind
import mtgoracle.core.model.InputPrompt
import mtgoracle.core.model.OrderPrompt
import mtgoracle.core.model.PhaseStops
import mtgoracle.core.model.SideboardPrompt
import mtgoracle.core.model.Prompt
import mtgoracle.ui.kit.Border
import mtgoracle.ui.kit.BoxPane
import mtgoracle.ui.kit.CardFace
import mtgoracle.ui.kit.CardMode
import mtgoracle.ui.kit.ClickRegistry
import mtgoracle.ui.kit.ClickTarget
import mtgoracle.ui.kit.FrameSize
import mtgoracle.ui.kit.FrameTier
import mtgoracle.ui.kit.GridText
import mtgoracle.ui.kit.HIDDEN_FACE
import mtgoracle.ui.kit.LocalClickRegistry
import mtgoracle.ui.kit.StatusLine
import mtgoracle.ui.kit.ZoomPane
import mtgoracle.ui.kit.cellHeight
import mtgoracle.ui.kit.cellWidth
import mtgoracle.ui.kit.face
import mtgoracle.ui.kit.fit
import mtgoracle.ui.kit.region
import mtgoracle.ui.theme.Cells
import mtgoracle.ui.theme.LocalCells
import mtgoracle.ui.theme.Palette
import kotlin.math.roundToInt

const val SIDE_COLS = 46
/** Cells a pane edge moves per Ctrl+←/→. */
const val PANE_STEP = 2

/** How long a new prompt ignores clicks and keys: long enough for a click meant for the last one, short of a deliberate answer. */
const val INPUT_GUARD_MILLIS = 250L

/**
 * The game board for one seat (docs/app-design.md "The game board").
 *
 * A table seen from your chair (Table.kt): the opponent's half across the
 * midline, yours below it with your hand at your edge, each with its zone
 * column on the left; the prompt under it all. On the right: the zoom pane
 * and the log. Key hints at the bottom. While anything is on the stack, the
 * stack box floats over the table (StackBox.kt), and the midline names its
 * top item and any combat. Every click and key becomes a [UiEvent] for [reduce];
 * answers go to the seat.
 */
@Composable
fun BoardScreen(
    seat: GameSeat?,
    title: String,
    mode: CardMode,
    extraHints: List<Pair<String, String>> = emptyList(),
    notice: String? = null,
    onExtraKey: (Key) -> Boolean = { false },
    /** The viewer's arrangement (stack box position, folded or not); changes go to [onLayoutChange] to persist. */
    layout: BoardLayout = BoardLayout(),
    onLayoutChange: (BoardLayout) -> Unit = {},
    /** The match this game belongs to, and what its panels do; null for a board with no match around it. */
    match: MatchStatus? = null,
    matchControls: MatchControls? = null,
    /** A prompt takes no click or key this soon after it shows ([INPUT_GUARD_MILLIS] in the window). */
    inputGuardMillis: Long = 0,
    /** A first game's tips ([FIRST_GAME_TIPS]), one at a time over the table; [onTipsDone] when they are read or put away. */
    tips: List<String> = emptyList(),
    onTipsDone: () -> Unit = {},
    /** The playmats: yours under the near half, the opponent's under the far one (watching: player two's, player one's). */
    myMat: Playmat? = null,
    theirMat: Playmat? = null,
) {
    val none = remember { MutableStateFlow<BoardState?>(null) }
    val noPrompt = remember { MutableStateFlow<Prompt?>(null) }
    val noStops = remember { MutableStateFlow(PhaseStops.DEFAULT) }
    val noYield = remember { MutableStateFlow<String?>(null) }
    val board by (seat?.board ?: none).collectAsState()
    val prompt by (seat?.prompt ?: noPrompt).collectAsState()
    val stops by (seat?.stops ?: noStops).collectAsState()
    val yieldStatus by (seat?.yieldStatus ?: noYield).collectAsState()
    val warning by (seat?.warning ?: noYield).collectAsState()
    val noHands = remember { MutableStateFlow(false) }
    val showAllHands by (seat?.showAllHands ?: noHands).collectAsState()
    var interaction by remember { mutableStateOf(Interaction()) }
    var zoom by remember { mutableStateOf<CardFace?>(null) }
    var lastCardClicked by remember { mutableStateOf<ClickTarget.Card?>(null) }
    var arrangement by remember { mutableStateOf(layout) }
    // The window's width in cells as last laid out: read by the keys, so not state (it is written while composing).
    val lastTotal = remember { intArrayOf(Int.MAX_VALUE) }
    val focus = remember { FocusRequester() }
    // The stack box needs to know where the cards are even in the real window, where nobody else asks.
    val registry = LocalClickRegistry.current ?: remember { ClickRegistry() }

    fun arrange(next: BoardLayout) { arrangement = next; onLayoutChange(next) }
    fun openStack() { if (arrangement.stackCollapsed) arrange(arrangement.copy(stackCollapsed = false)) }
    fun foldStack() { arrange(arrangement.copy(stackCollapsed = true)) }
    // When the prompt on screen first showed. A click meant for the one before (a second OK, a double-click)
    // landed on the reveal that followed it: Cloud's Lion Sash was shown and closed in the same half second.
    val shownAt = remember(prompt?.id) { System.nanoTime() }
    fun send(event: UiEvent) {
        val current = prompt
        if (current != null && System.nanoTime() - shownAt < inputGuardMillis * 1_000_000) return
        val out = reduce(interaction, current, event, manaAtRisk(current, board))
        interaction = out.state
        if (current != null) out.action?.let { seat?.answer(current.id, it) }
        out.command?.let { seat?.command(it) }
    }
    var menuOpen by remember { mutableStateOf(false) }
    // The graveyard, exile and command panels popped out over the table (ZonePanel), opened by their zone column's
    // header; which are open is the viewer's arrangement, kept from one board to the next.
    val panelKeys = listOf(false, true).flatMap { far -> PileZone.entries.map { ZonePanelKey(far, it) } }
    // Read when called, not when composed: a click handler may outlive the composition that made it.
    fun openPanels() = arrangement.openPanels.mapNotNull { id -> panelKeys.firstOrNull { it.id == id } }
    fun setOpen(keys: List<ZonePanelKey>) = arrange(arrangement.copy(openPanels = keys.map { it.id }))
    // A folded stop ladder opened over the table (LadderBox): whose turn it is for, or null when closed.
    var openLadder by remember { mutableStateOf<Boolean?>(null) }
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    val showResult = match != null && match.betweenGames && prompt !is SideboardPrompt
    val onClick: (ClickTarget) -> Unit = { target ->
        when {
            target is ClickTarget.Stop -> seat?.setStops(stops.toggled(target.seatsTurn, target.step))
            target == ladderToggle(true) || target == ladderToggle(false) -> (target == ladderToggle(true)).let { mine -> openLadder = if (openLadder == mine) null else mine }
            target == LADDER_CLOSE -> openLadder = null
            target == ClickTarget.Control("stack-bar") -> openStack()
            // The last opened is drawn on top.
            panelKeys.any { it.toggle == target } -> panelKeys.first { it.toggle == target }.let { k -> setOpen(openPanels().let { open -> if (k in open) open - k else open + k }) }
            panelKeys.any { it.close == target } -> setOpen(openPanels() - panelKeys.first { it.close == target })
            target == MatchTargets.OPEN_MENU -> menuOpen = matchControls != null
            target == MatchTargets.CANCEL -> menuOpen = false
            target == MatchTargets.CONCEDE_GAME -> { menuOpen = false; matchControls?.onConcedeGame?.invoke() }
            target == MatchTargets.LEAVE -> { menuOpen = false; matchControls?.onLeaveMatch?.invoke() }
            target == MatchTargets.CONTINUE -> matchControls?.onContinue?.invoke()
            target == MatchTargets.LOBBY -> matchControls?.onBackToLobby?.invoke()
            else -> {
                // The card clicked last: a question it raises (a planeswalker's abilities) floats beside it.
                if (target is ClickTarget.Card) lastCardClicked = target
                send(UiEvent.Click(target))
            }
        }
    }
    /** The keys of the match panels, before the board's own: true when one was used. */
    fun matchKey(key: Key, ctrl: Boolean): Boolean {
        if (matchControls == null) return false
        val gamesLeft = (match?.gamesInMatch ?: 1) > 1
        return when {
            menuOpen -> {
                when {
                    key == Key.Escape -> menuOpen = false
                    gamesLeft && key == Key.One -> onClick(MatchTargets.CONCEDE_GAME)
                    key == (if (gamesLeft) Key.Two else Key.One) -> onClick(MatchTargets.LEAVE)
                }
                true // the menu has the keyboard while it is open
            }
            ctrl && key == Key.Q -> { menuOpen = !showResult; true }
            showResult && (key == Key.Enter || key == Key.NumPadEnter) -> { onClick(if (match!!.over) MatchTargets.LOBBY else MatchTargets.CONTINUE); true }
            showResult && key == Key.Escape && match!!.over -> { onClick(MatchTargets.LOBBY); true }
            // Esc with nothing to cancel opens the menu; with a prompt that cancels, it cancels.
            key == Key.Escape && !showResult && interaction.pendingPass == null && prompt.let { it == null || (it is InputPrompt && !it.cancelEnabled) } -> { menuOpen = true; true }
            else -> false
        }
    }
    val onHover: (ClickTarget?) -> Unit = { target -> faceFor(target, board, prompt)?.let { zoom = it } }

    CompositionLocalProvider(LocalClickRegistry provides registry) {
        BoxWithConstraints(
            Modifier.fillMaxSize().background(Palette.surface)
                .onGloballyPositioned { val at = it.positionInWindow(); if (at != rootOrigin) rootOrigin = at }
                .pointerInput(Unit) {
                    // A press anywhere but on the open ladder box or a ladder's line closes the box; the press goes on to what it is on.
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.type != PointerEventType.Press || openLadder == null) continue
                            val at = event.changes.first().position + rootOrigin
                            val keep = listOf(ClickTarget.Control("region:ladder-box"), ladderToggle(true), ladderToggle(false)).mapNotNull { registry[it] }
                            if (keep.none { it.contains(at) }) openLadder = null
                        }
                    }
                }
                .focusRequester(focus).focusable()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    if (event.key == Key.Escape && openLadder != null) { openLadder = null; return@onPreviewKeyEvent true }
                    if (matchKey(event.key, event.isCtrlPressed)) return@onPreviewKeyEvent true
                    // A searchable choice ("choose a card name") takes what is typed before the board's letter keys do.
                    // A key with no character (Shift, the arrows, F2) reports 0xFFFF; Delete is 127.
                    val typed = event.utf16CodePoint.takeIf { it in 32 until 0xFFFF && it != 127 }?.toChar()?.takeIf { !it.isISOControl() && Character.isDefined(it) }
                    if (typed != null && !event.isCtrlPressed && (prompt as? ChoicePrompt)?.searchable == true) {
                        interaction = typeInto(interaction, prompt, typed); return@onPreviewKeyEvent true
                    }
                    if (onExtraKey(event.key)) return@onPreviewKeyEvent true
                    if (event.key == Key.H && seat?.canShowAllHands == true) { seat.setShowAllHands(!showAllHands); return@onPreviewKeyEvent true }
                    if (event.key == Key.S) { if (arrangement.stackCollapsed) openStack() else foldStack(); return@onPreviewKeyEvent true }
                    if (event.key == Key.R && !event.isCtrlPressed) { arrange(arrangement.copy(rotateTapped = !arrangement.rotateTapped)); return@onPreviewKeyEvent true }
                    if (event.key == Key.L && !event.isCtrlPressed) { arrange(arrangement.copy(logSteps = !arrangement.logSteps)); return@onPreviewKeyEvent true }
                    // Ctrl+←/→ moves the right column's edge, with Shift the zone columns' edge: the border goes the arrow's way.
                    if (event.isCtrlPressed && (event.key == Key.DirectionLeft || event.key == Key.DirectionRight)) {
                        val step = if (event.key == Key.DirectionRight) PANE_STEP else -PANE_STEP
                        // Clamped as kept, as a drag is: unclamped, the kept width ran past the bound, and the other arrow seemed dead as long.
                        arrange((if (event.isShiftPressed) arrangement.copy(zoneCols = arrangement.zoneCols + step) else arrangement.copy(sideCols = arrangement.sideCols - step)).clampedTo(lastTotal[0]))
                        return@onPreviewKeyEvent true
                    }
                    val key = event.key.toUiKey() ?: return@onPreviewKeyEvent false
                    send(UiEvent.Key(key)); true
                },
        ) {
            val cells = LocalCells.current
            val totalCols = cells.cols(constraints.maxWidth.toFloat())
            lastTotal[0] = totalCols
            val totalRows = cells.rows(constraints.maxHeight.toFloat())
            // While an edge is dragged its pane follows the mouse; the width is kept when the drag ends.
            // The board recomposes when a drag crosses a cell, not on every pixel of it.
            var zoneDragPx by remember { mutableStateOf(0f) }
            var sideDragPx by remember { mutableStateOf(0f) }
            val zoneDragCols by remember(cells.width) { derivedStateOf { (zoneDragPx / cells.width).roundToInt() } }
            val sideDragCols by remember(cells.width) { derivedStateOf { (sideDragPx / cells.width).roundToInt() } }
            val panes = arrangement.copy(
                zoneCols = arrangement.zoneCols + zoneDragCols,
                sideCols = arrangement.sideCols - sideDragCols,
            ).clampedTo(totalCols)
            val zoneDrag = PaneDrag({ zoneDragPx += it }) { zoneDragPx = 0f; arrange(arrangement.copy(zoneCols = panes.zoneCols, sideCols = panes.sideCols)) }
            val sideDrag = PaneDrag({ sideDragPx += it }) { sideDragPx = 0f; arrange(arrangement.copy(zoneCols = panes.zoneCols, sideCols = panes.sideCols)) }
            val sideCols = panes.sideCols
            val leftCols = totalCols - sideCols
            val b = board
            val looks = Looks(prompt, highlightedRefs(prompt), mode, onClick, onHover,
                fresh = b?.freshCardIds.orEmpty(), targeted = b?.stackTargets.orEmpty(), rotate = arrangement.rotateTapped)
            var midline by remember { mutableStateOf(Rect.Zero) }
            var header by remember { mutableStateOf(Rect.Zero) }
            var table by remember { mutableStateOf(Rect.Zero) }
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    // Fixed regions: the header, each half, the midline rule, hand and prompt panes of set
                    // heights. Nothing inside any of them can resize a sibling.
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        // The news at the top, where its changes don't flicker in the middle of the table.
                        Header(title, b, leftCols, Modifier.region("header").onGloballyPositioned { val r = it.boundsInWindow(); if (r != header) header = r })
                        val sideboarding = prompt as? SideboardPrompt
                        val sides = b?.sides
                        val onTable = b != null && sides != null && sideboarding == null
                        val fieldCols = leftCols - panes.zoneCols
                        // The prompt, in the left column between the two players' zones, as MTGO puts it.
                        val promptBox: @Composable () -> Unit = {
                            BoxPane(listOfNotNull("prompt", promptTitle(prompt)).joinToString(" · "),
                                Modifier.fillMaxWidth().cellHeight(PROMPT_ROWS).region("prompt"),
                                border = if (prompt != null) Border.DOUBLE else Border.SINGLE,
                                borderColor = if (prompt != null) Palette.accent else Palette.dim) {
                                // A question the choice box answers is only said here, with where to answer it.
                                PromptBody(prompt, board, interaction, panes.zoneCols - 2, onClick, onHover, answers = prompt?.answeredElsewhere() != true,
                                    trailing = if (matchControls != null && !showResult) "Concede" to MatchTargets.OPEN_MENU else null)
                            }
                        }
                        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                            val rows = cells.rows(constraints.maxHeight.toFloat())
                            // The frame sizes of both halves and the hand (planTable): even halves, each with the largest
                            // frames that show its own cards, and the hand no larger than your half's.
                            val plan = if (!onTable) null else {
                                val (far, near) = sides!!
                                val attach = { p: mtgoracle.core.model.PlayerState -> p.battlefield.any { it.attachedToId != null } }
                                // At most the large frames on the table, as MTGO keeps its cards moderate: the table is the larger part of the view.
                                val tiers = if (mode == CardMode.ART) FrameTier.entries.filter { it.ordinal >= TABLE_LARGEST.ordinal } else listOf(FrameTier.TEXT)
                                // The layout before the size (layoutScore): a size that keeps the layout less well than a smaller
                                // one is no fit. The rows kept, else the lands' line kept, else whatever fits; the cards shrink first.
                                fun zonesAt(p: mtgoracle.core.model.PlayerState, t: FrameTier) = zoneContents(Lanes(p.battlefield, looks, ownTurn = p.id == b?.activePlayerId), t)
                                // A half's cards are laid beside its effects' list (Battlefield).
                                fun colsOf(p: mtgoracle.core.model.PlayerState) = fieldCols - effectCols(p)
                                val best = sides!!.toList().associate { p -> p.id to tiers.minOf { layoutScore(zonesAt(p, it), colsOf(p)) } }
                                fun wants(p: mtgoracle.core.model.PlayerState, t: FrameTier, handLane: Boolean): Int {
                                    val zones = zonesAt(p, t)
                                    if (layoutScore(zones, colsOf(p)) > best.getValue(p.id)) return Int.MAX_VALUE / 2
                                    return bandsNeeded(zones, colsOf(p)) * bandRows(t, attach(p)) + if (handLane) FrameSize.rows(t) else 0
                                }
                                // The rows with the creatures at [c] and the rest at [t]: as many creature bands as at [t], each a row of its own.
                                fun wantsCreatures(p: mtgoracle.core.model.PlayerState, c: FrameTier, t: FrameTier, handLane: Boolean): Int {
                                    val creatures = zonesAt(p, c).filter { it.kind !in BACK_ROW }
                                    if (c == t || creatures.all { it.widths.isEmpty() }) return wants(p, t, handLane)
                                    val creatureBands = bandsNeeded(creatures, colsOf(p))
                                    if (creatureBands > bandsNeeded(zonesAt(p, t).filter { it.kind !in BACK_ROW }, colsOf(p))) return Int.MAX_VALUE / 2
                                    val back = zonesAt(p, t).filter { it.kind in BACK_ROW }
                                    val backBands = if (back.all { it.widths.isEmpty() }) 0 else bandsNeeded(back, colsOf(p))
                                    return creatureBands * bandRows(c, attach(p)) + backBands * bandRows(t, attach(p)) + if (handLane) FrameSize.rows(t) else 0
                                }
                                // The hand at most the normal frames: the rows a larger hand took go to the table.
                                planTable(rows - MIDLINE_ROWS, tiers, handRows = { if (it.ordinal < HAND_LARGEST.ordinal) Int.MAX_VALUE / 8 else FrameSize.rows(it) + 2 },
                                    farWants = { wants(far, it, handLane = showAllHands) }, nearWants = { wants(near, it, handLane = false) },
                                    halfFloor = ZONE_COLUMN_MIN_ROWS,
                                    farCreatures = { c, t -> wantsCreatures(far, c, t, handLane = showAllHands) }, nearCreatures = { c, t -> wantsCreatures(near, c, t, handLane = false) })
                            }
                            Row(Modifier.fillMaxSize()) {
                                // MTGO's left column: the opponent's zones level with their half, the prompt, your zones down to the bottom.
                                Box(Modifier.cellWidth(panes.zoneCols).fillMaxHeight()) {
                                    Column(Modifier.fillMaxSize()) {
                                        if (onTable && plan != null) {
                                            val (far, near) = sides!!
                                            val farZones = plan.farRows.coerceAtMost(rows - PROMPT_ROWS - ZONE_COLUMN_MIN_ROWS).coerceAtLeast(ZONE_COLUMN_MIN_ROWS)
                                            val seatStops = if (b!!.seat != null) stops else null
                                            // Your hand's count is the hand pane's title while it shows the hand.
                                            val nearHandLine = !(b.seat != null || showAllHands)
                                            // Both ladders fold together: one whole beside one folded read as two different things.
                                            val ladderRoom = ladderFits(farZones - 2, handLine = true) && ladderFits(rows - PROMPT_ROWS - farZones - 2, nearHandLine)
                                            PlayerZones(far, b, far = true, stops = seatStops, looks = looks, cols = panes.zoneCols, modifier = Modifier.fillMaxWidth().cellHeight(farZones),
                                                ladderRoom = ladderRoom)
                                            promptBox()
                                            PlayerZones(near, b, far = false, stops = seatStops, looks = looks, cols = panes.zoneCols, modifier = Modifier.fillMaxWidth().weight(1f),
                                                handLine = nearHandLine, ladderRoom = ladderRoom)
                                        } else promptBox()
                                    }
                                    // Its right border is the handle.
                                    PaneEdge(zoneDrag, "zones-edge", Modifier.align(Alignment.CenterEnd))
                                }
                                Column(Modifier.weight(1f).fillMaxHeight()) {
                                    if (b == null || sides == null) {
                                        BoxPane("board", Modifier.weight(1f).fillMaxWidth()) { GridText(fit(if (b == null) "Starting Forge…" else "Waiting for both players…", fieldCols - 2), color = Palette.dim) }
                                    } else if (sideboarding != null) {
                                        // Between games the table is the deck: sideboarding takes its place.
                                        val state = if (interaction.promptId == sideboarding.id) interaction else Interaction.start(sideboarding)
                                        SideboardView(sideboarding, state.deck, onClick, Modifier.weight(1f).fillMaxWidth())
                                    } else if (plan != null) {
                                        // Across the table: the opponent (or, watching, player one) above the midline, you below.
                                        val (far, near) = sides
                                        val attach = { p: mtgoracle.core.model.PlayerState -> p.battlefield.any { it.attachedToId != null } }
                                        val farLooks = looks.sized(plan.farTier, attach(far), plan.creatureTier)
                                        val nearLooks = looks.sized(plan.nearTier, attach(near), plan.creatureTier)
                                        Column(Modifier.fillMaxWidth().cellHeight(plan.farRows + MIDLINE_ROWS + plan.nearRows).onGloballyPositioned { val r = it.boundsInWindow(); if (r != table) table = r }) {
                                            PlayerField(far, far = true, showHand = showAllHands, looks = farLooks, modifier = Modifier.fillMaxWidth().cellHeight(plan.farRows), mat = theirMat,
                                                ownTurn = far.id == b.activePlayerId)
                                            MidRule(fieldCols, Modifier.region("midline").onGloballyPositioned { val r = it.boundsInWindow(); if (r != midline) midline = r })
                                            PlayerField(near, far = false, showHand = false, looks = nearLooks, modifier = Modifier.fillMaxWidth().cellHeight(plan.nearRows), mat = myMat,
                                                ownTurn = near.id == b.activePlayerId)
                                        }
                                        val showNearHand = b.seat != null || showAllHands
                                        BoxPane(if (showNearHand) "hand ${near.handCount}" else "hand ${near.handCount} · hidden, H shows",
                                            Modifier.fillMaxWidth().weight(1f).region("hand")) {
                                            if (showNearHand) HandLane(near, looks.sized(plan.handTier, false))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Box(Modifier.cellWidth(sideCols).fillMaxHeight()) {
                        Column(Modifier.fillMaxSize()) {
                            ZoomPane(zoom, sideCols, imageRows = 20, textMode = mode == CardMode.TEXT, modifier = Modifier.fillMaxWidth().region("zoom"))
                            LogPane(board?.log.orEmpty(), sideCols, onHover, Modifier.fillMaxWidth().weight(1f).region("log"), steps = arrangement.logSteps)
                        }
                        // Its left border is the handle.
                        PaneEdge(sideDrag, "side-edge", Modifier.align(Alignment.CenterStart))
                    }
                }
                val watchHint = if (seat?.canShowAllHands == true) listOf("H" to if (showAllHands) "hide hands" else "show hands") else emptyList()
                val stackHint = listOf("S" to if (arrangement.stackCollapsed) "open stack" else "fold stack", "R" to if (arrangement.rotateTapped) "tapped: turned" else "tapped: upright",
                    "L" to if (arrangement.logSteps) "log: events only" else "log: every step")
                val matchHint = if (matchControls != null) listOf("Ctrl+Q" to "concede") else emptyList()
                StatusLine(hints(prompt) + stackHint + matchHint + watchHint + extraHints, notice ?: yieldStatus, totalCols, Modifier.region("status"), warning = warning)
            }
            val sides = b?.sides
            // Up the whole game, empty or not: a box that came and went with the stack was a box that popped up.
            if (b != null && sides != null && midline != Rect.Zero && prompt !is SideboardPrompt) {
                StackLayer(b, sides.first.id, prompt, mode, cells, arrangement, ::arrange, midline, header, table, leftCols, totalCols, totalRows, onClick, onHover,
                    barEnd = leftCols - headerEndCols(title))
            }
            // A command panel kept open from a Commander game waits, unseen, for a game with a command zone.
            val commandGame = remember { booleanArrayOf(false) }
            if (b?.players?.any { it.command.isNotEmpty() } == true) commandGame[0] = true
            if (b != null && sides != null && table != Rect.Zero && prompt !is SideboardPrompt) {
                for (key in openPanels().filter { it.zone != PileZone.COMMAND || commandGame[0] }) {
                    ZonePanelLayer(key, if (key.far) sides.first else sides.second, looks, cells, registry, arrangement, ::arrange, midline, table, panes.zoneCols, leftCols, totalCols, totalRows)
                }
            }
            // A folded stop ladder, opened beside its zone column at its line's height, where it covers no card if it can.
            val ladderFor = openLadder
            if (ladderFor != null && b?.seat != null && table != Rect.Zero && !showResult && !menuOpen && prompt !is SideboardPrompt) {
                val (c, r) = remember(ladderFor, settledAfter(ladderFor)) {
                    val line = registry[ladderToggle(ladderFor)]
                    val want = panes.zoneCols + 1 to (line?.let { cells.rows(it.top) } ?: cells.rows(table.top))
                    placeFloating(LADDER_BOX_COLS, LADDER_BOX_ROWS, cells, listOf(want), tableCols(panes.zoneCols, leftCols, LADDER_BOX_COLS),
                        tableRows(table, cells, LADDER_BOX_ROWS, totalRows), listOf(stackBoxRects(registry) + tableCards(registry, table)))
                }
                LadderBox(ladderFor, stops, b, onClick, Modifier.offset { IntOffset((c * cells.width).roundToInt(), (r * cells.height).roundToInt()) })
            }
            // A first game's tips, at the top of the table, out of the cards' way as far as it can be.
            if (tips.isNotEmpty() && !showResult && !menuOpen) {
                BoardTips(tips, onTipsDone, Modifier.align(Alignment.TopCenter).offset { IntOffset(0, (3 * cells.height).roundToInt()) })
            }
            // A panel over the table, where it covers no card if it can: at whole cells, so nothing is left peeking
            // a pixel past its edge; the middle of the window while there is no table.
            @Composable
            fun overTablePlace(key: Any?, cols: Int, rows: Int): Pair<Int, Int> = remember(key, cols, rows, settledAfter(key)) {
                val middle = panes.zoneCols + (leftCols - panes.zoneCols - cols) / 2 to cells.rows(table.top) + (cells.rows(table.height) - rows) / 2
                placeFloating(cols, rows, cells, listOf(middle), tableCols(panes.zoneCols, leftCols, cols), tableRows(table, cells, rows, totalRows),
                    listOf(stackBoxRects(registry) + tableCards(registry, table)))
            }
            @Composable
            fun overTable(key: Any?, cols: Int, rows: Int): Modifier {
                if (table == Rect.Zero) return Modifier.align(Alignment.Center)
                val (c, r) = overTablePlace(key, cols, rows)
                return Modifier.offset { IntOffset((c * cells.width).roundToInt(), (r * cells.height).roundToInt()) }
            }
            // Cards shown to you, drawn over the table until you have seen them: where the viewer last left the panel,
            // else where it covers no card. A panel that opened somewhere new each time had to be looked for.
            prompt?.takeIf { it.revealPanel() && !showResult && !menuOpen }?.let { p ->
                p as ChoicePrompt
                val cols = revealPanelCols(p)
                val rows = revealPanelRows(p)
                var drag by remember { mutableStateOf(Offset.Zero) }
                val opening = if (table == Rect.Zero) null else overTablePlace(p.id, cols, rows)
                val saved = arrangement.revealCol?.let { c -> arrangement.revealRow?.let { r -> c to r } }
                val place = (saved ?: opening)?.let { (c, r) -> clampCells(c, cols, totalCols) to clampCells(r, rows, totalRows) }
                RevealPanel(p, onClick, onHover = { face -> zoom = face },
                    onDrag = { drag += it },
                    onDragEnd = {
                        place?.let { (c, r) ->
                            val col = clampCells(((c * cells.width + drag.x) / cells.width).roundToInt(), cols, totalCols)
                            val row = clampCells(((r * cells.height + drag.y) / cells.height).roundToInt(), rows, totalRows)
                            arrange(arrangement.copy(revealCol = col, revealRow = row))
                        }
                        drag = Offset.Zero
                    },
                    modifier = if (place == null) Modifier.align(Alignment.Center)
                        else Modifier.offset { IntOffset((place.first * cells.width + drag.x).roundToInt(), (place.second * cells.height + drag.y).roundToInt()) })
            }
            // A pick, a division, a number, an order or a yes-or-no: in a box over the table, by what it is about.
            prompt?.takeIf { it.boxed() && b != null && table != Rect.Zero && !showResult && !menuOpen }?.let { p ->
                ChoiceLayer(p, b, interaction, mode, cells, registry, lastCardClicked, table, panes.zoneCols, leftCols, totalCols, totalRows,
                    onClick, onHover, onCardHover = { face -> zoom = face })
            }
            // Over everything: the result between games, and the way out of the game.
            if (showResult) ResultPanel(match!!, onClick, overTable(match.games.size, RESULT_PANEL_COLS, resultPanelRows(match)))
            if (menuOpen && matchControls != null) ConcedeMenu(match, onClick, overTable("menu", CONCEDE_MENU_COLS, concedeMenuRows(match)))
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}

/**
 * The stack box, floating, where the viewer put it (or at the table's right
 * end on the midline), and nowhere else: it stepped aside from the prompt's
 * cards once, and a box that moved by itself was one nobody could find (the
 * user, 2026-10-19). What it covers is clicked through it, outside its items.
 * Dragged by its top edge; the new place is the viewer's, persisted, and kept
 * inside the window when it shrinks. It grows down from its top as the stack fills.
 */
@Composable
private fun StackLayer(
    b: BoardState, farId: Int, prompt: Prompt?, mode: CardMode, cells: Cells,
    arrangement: BoardLayout, arrange: (BoardLayout) -> Unit, midline: Rect, header: Rect, table: Rect,
    leftCols: Int, totalCols: Int, totalRows: Int,
    onClick: (ClickTarget) -> Unit, onHover: (ClickTarget?) -> Unit,
    /** Where the folded bar ends on the header's line: before its end title. */
    barEnd: Int,
) {
    var drag by remember { mutableStateOf(Offset.Zero) }

    val rows = stackBoxRows(b.stack, mode, maxRows = maxOf(5, cells.rows(table.height)))
    val midRow = cells.rows(midline.top)
    // By default at the table's right end: lanes fill from the left, so that is where cards are fewest,
    // and the midline's trail, which reads from the left, stays in view. Its corner is fixed, so it grows down and to the
    // right, and it is kept in the window at its full width: filling, it never moves.
    val col = clampCells(arrangement.stackCol ?: (leftCols - STACK_BOX_COLS - 1), STACK_BOX_COLS, totalCols)
    val row = clampCells(arrangement.stackRow ?: (midRow + MIDLINE_ROWS / 2 - EMPTY_STACK_ROWS / 2), rows, totalRows)
    if (arrangement.stackCollapsed) {
        // On the header's rule line, just before its end title: no card is ever drawn there, and the title stays.
        val barCols = stackBarText(b.stack.size).length
        StackBar(b.stack.size, onClick, Modifier.offset { IntOffset(((barEnd - barCols - 1) * cells.width).roundToInt(), header.top.roundToInt()) })
        return
    }
    StackBox(
        b, farId, mode, picks = highlightedRefs(prompt), rows = rows, onClick = onClick, onHover = onHover,
        onDrag = { drag += it },
        onDragEnd = {
            val c = clampCells(((col * cells.width + drag.x) / cells.width).roundToInt(), STACK_BOX_COLS, totalCols)
            val r = clampCells(((row * cells.height + drag.y) / cells.height).roundToInt(), rows, totalRows)
            drag = Offset.Zero
            arrange(arrangement.copy(stackCol = c, stackRow = r))
        },
        modifier = Modifier.offset { IntOffset((col * cells.width + drag.x).roundToInt(), (row * cells.height + drag.y).roundToInt()) },
    )
}

/**
 * A graveyard or exile panel, floating. Where the viewer put it, or beside
 * its zone column at its player's edge of the table; dragged by its top
 * edge, the new place the viewer's, persisted, and kept inside the window.
 */
@Composable
private fun ZonePanelLayer(
    key: ZonePanelKey, player: mtgoracle.core.model.PlayerState, looks: Looks, cells: Cells, registry: ClickRegistry, arrangement: BoardLayout, arrange: (BoardLayout) -> Unit,
    midline: Rect, table: Rect, zoneCols: Int, leftCols: Int, totalCols: Int, totalRows: Int,
) {
    var drag by remember(key) { mutableStateOf(Offset.Zero) }
    val count = panelCards(player, key.zone).size
    val cols = zonePanelCols(looks.mode)
    // At most the player's half of the table, then it scrolls.
    val half = if (key.far) midline.top - table.top else table.bottom - midline.bottom
    val rows = zonePanelRows(count, looks.mode, maxRows = maxOf(5, cells.rows(half)))
    // Not placed by the viewer: where it covers no card, tried along the table's sides (the graveyard from the left,
    // exile from the right, so two open panels part), the player's edge before the midline. Settled when it opens.
    // Worked out again a frame after it opens: one kept open from the last game opens before the cards have places.
    val opening = remember(key, settledAfter(key)) {
        val edge = if (key.far) cells.rows(table.top) else cells.rows(table.bottom) - rows
        val mid = if (key.far) cells.rows(midline.top) - rows else cells.rows(midline.bottom)
        val sides = listOf(zoneCols + 1, leftCols - cols - 1).let { if (key.zone == PileZone.GRAVEYARD) it else it.reversed() }
        val tries = listOf(edge, mid).flatMap { r -> sides.map { c -> c to r } }
        // The stack box is up all game now: a panel opened over it hid the one or the other.
        val cards = registry.targets.filterIsInstance<ClickTarget.Card>().mapNotNull { registry[it] } + stackBoxRects(registry) +
            registry.targets.filterIsInstance<ClickTarget.Control>().filter { it.name.startsWith("region:zone-panel-") && !it.name.endsWith("-handle") }.mapNotNull { registry[it] }
        fun at(c: Int, r: Int) = Rect(c * cells.width, r * cells.height, (c + cols) * cells.width, (r + rows) * cells.height)
        tries.firstOrNull { (c, r) -> cards.none { it.overlaps(at(c, r)) } } ?: tries.first()
    }
    val (wantCol, wantRow) = arrangement.panels[key.id] ?: opening
    val col = clampCells(wantCol, cols, totalCols)
    val row = clampCells(wantRow, rows, totalRows)
    ZonePanel(
        key, player, looks, rows,
        onDrag = { drag += it },
        onDragEnd = {
            val c = clampCells(((col * cells.width + drag.x) / cells.width).roundToInt(), cols, totalCols)
            val r = clampCells(((row * cells.height + drag.y) / cells.height).roundToInt(), rows, totalRows)
            drag = Offset.Zero
            arrange(arrangement.copy(panels = arrangement.panels + (key.id to (c to r))))
        },
        modifier = Modifier.offset { IntOffset((col * cells.width + drag.x).roundToInt(), (row * cells.height + drag.y).roundToInt()) },
    )
}

/**
 * The choice box, floating: beside the card clicked last when it is on the
 * table (a planeswalker's abilities next to it), else in the middle of the
 * table; dragged by its top edge for as long as the question is asked.
 */
@Composable
private fun ChoiceLayer(
    prompt: Prompt, board: BoardState?, interaction: Interaction, mode: CardMode, cells: Cells, registry: ClickRegistry, lastCardClicked: ClickTarget.Card?,
    table: Rect, zoneCols: Int, leftCols: Int, totalCols: Int, totalRows: Int,
    onClick: (ClickTarget) -> Unit, onHover: (ClickTarget?) -> Unit, onCardHover: (CardFace) -> Unit,
) {
    val cols = choiceBoxCols(prompt, mode)
    val rows = choiceBoxRows(prompt, mode, maxRows = maxOf(12, cells.rows(table.height)))
    // Where it opens is settled when the question comes: the card it is about may move while it is asked. Wanted in
    // turn: right of that card, left of it, above, below, mid-table; else the free place nearest the first of those.
    // Free of every card on the table and of the stack box where there is room, else of the card it is about and the
    // ones the question wants clicked (its options' cards), as the stack box steps aside.
    val opening = remember(prompt.id, settledAfter(prompt.id)) {
        val beside = lastCardClicked?.let { registry[it] }?.takeIf { table.overlaps(it) }
        val legal = legalRects(prompt, registry) + listOfNotNull(beside)
        val middle = zoneCols + (leftCols - zoneCols - cols) / 2
        val preferred = buildList {
            if (beside != null) {
                val level = cells.rows(beside.center.y) - rows / 2
                val across = cells.cols(beside.center.x) - cols / 2
                add(cells.cols(beside.right) + 1 to level)
                add(cells.cols(beside.left) - cols - 1 to level)
                add(across to cells.rows(beside.top) - rows)
                add(across to cells.rows(beside.bottom) + 1)
            }
            add(middle to cells.rows(table.top) + (cells.rows(table.height) - rows) / 2)
        }.map { (c, r) -> clampCells(c, cols, minOf(totalCols, leftCols)) to clampCells(r, rows, totalRows) }
        placeFloating(cols, rows, cells, preferred, tableCols(zoneCols, leftCols, cols), tableRows(table, cells, rows, totalRows),
            listOf(legal + stackBoxRects(registry) + tableCards(registry, table), legal + stackBoxRects(registry), legal))
    }
    var moved by remember(prompt.id) { mutableStateOf(Offset.Zero) }
    var drag by remember(prompt.id) { mutableStateOf(Offset.Zero) }
    val (col, row) = opening
    ChoiceBox(
        prompt, board, interaction, mode, rows, onClick, onHover, onCardHover,
        onDrag = { drag += it },
        onDragEnd = { moved += drag; drag = Offset.Zero },
        modifier = Modifier.offset { IntOffset((col * cells.width + moved.x + drag.x).roundToInt(), (row * cells.height + moved.y + drag.y).roundToInt()) },
    )
}

/**
 * 0, then 1 a frame after [key] changed: a place worked out again once the
 * frame has laid out what it should avoid. A box up from the start (a test's
 * first prompt) was placed before the stack box it sat on had a place.
 */
@Composable
private fun settledAfter(key: Any?): Int {
    var settled by remember(key) { mutableIntStateOf(0) }
    LaunchedEffect(key) { withFrameNanos { }; settled = 1 }
    return settled
}

/** The columns a floating box of [cols] can start at over the table, a cell in from either side. */
private fun tableCols(zoneCols: Int, leftCols: Int, cols: Int): IntRange = (zoneCols + 1)..(leftCols - cols - 1)

/** The rows a floating box of [rows] can start at over [table], inside the window. */
private fun tableRows(table: Rect, cells: Cells, rows: Int, totalRows: Int): IntRange =
    cells.rows(table.top)..minOf(cells.rows(table.bottom) - rows, totalRows - rows)

/** Where the cards and players the current prompt wants clicked are drawn. */
private fun legalRects(prompt: Prompt?, registry: ClickRegistry): List<Rect> {
    val cards: Set<Int> = when (prompt) {
        is InputPrompt -> prompt.selectableCardIds + prompt.actionableCardIds
        else -> highlightedRefs(prompt).filterIsInstance<BoardRef.Card>().map { it.id }.toSet()
    }
    val players = if ((prompt as? InputPrompt)?.kind == InputKind.TARGET) registry.targets.filterIsInstance<ClickTarget.Player>() else
        highlightedRefs(prompt).filterIsInstance<BoardRef.Player>().map { ClickTarget.Player(it.id) }
    return cards.mapNotNull { registry[ClickTarget.Card(it)] } + players.mapNotNull { registry[it] }
}

/** The status line's keys: the board's own, then the prompt's in its buttons' words (promptKeys). */
private fun hints(prompt: Prompt?): List<Pair<String, String>> =
    listOf("F2" to "pass", "F4" to "end turn", "F6" to "skip turn", "F3" to "cancel yields") + promptKeys(prompt)

/** The prompt box's title after `prompt`: what kind of question it is, in words; null where the question says it. */
private fun promptTitle(prompt: Prompt?): String? = when (prompt) {
    is InputPrompt -> when (prompt.kind) {
        InputKind.PRIORITY -> "your priority"
        InputKind.PAY_MANA -> "pay"
        InputKind.TARGET -> "targets"
        InputKind.ATTACK -> "attackers"
        InputKind.BLOCK -> "blockers"
        InputKind.MULLIGAN -> "mulligan"
        InputKind.SELECT_CARDS -> "choose cards"
        InputKind.CONFIRM, InputKind.OTHER -> null
    }
    is SideboardPrompt -> "sideboarding"
    else -> null
}

/** Board objects the current dialog's options stand for: they get the selectable look. */
private fun highlightedRefs(prompt: Prompt?): Set<BoardRef> = when (prompt) {
    is ChoicePrompt -> prompt.options.mapNotNull { it.ref }.toSet()
    is OrderPrompt -> prompt.items.mapNotNull { it.ref }.toSet()
    is DistributePrompt -> prompt.targets.mapNotNull { it.ref }.toSet()
    is InputPrompt -> prompt.selectableCardIds.map { BoardRef.Card(it) }.toSet()
    else -> emptySet()
}

private fun faceFor(target: ClickTarget?, board: BoardState?, prompt: Prompt?): CardFace? = when (target) {
    is ClickTarget.Card -> (board?.card(target.id) ?: (prompt as? InputPrompt)?.selectableElsewhere?.firstOrNull { it.id == target.id })?.face()
        ?: HIDDEN_FACE.takeIf { target.id < 0 } // a back: hovering it shows only that it is hidden
    // A card the log names: as it is on the table when this seat sees it there, else as printed.
    is ClickTarget.LogCard -> board?.log?.firstOrNull { it.seq == target.seq }?.cards?.getOrNull(target.index)?.let { c ->
        c.id?.let(board::card)?.face() ?: c.card?.face()
    }
    // The item itself, in full: what the box's lines may cut short, the zoom pane shows.
    is ClickTarget.StackItem -> board?.stack?.firstOrNull { it.id == target.id }?.let { item ->
        item.face().copy(text = "${item.controllerName}: ${item.text}" + if (item.targetNames.isEmpty()) "" else "\n→ ${item.targetNames.joinToString(", ")}")
    }
    else -> null
}

