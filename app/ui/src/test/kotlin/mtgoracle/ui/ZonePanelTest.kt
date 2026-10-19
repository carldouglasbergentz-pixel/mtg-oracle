package mtgoracle.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import mtgoracle.ui.board.BoardLayout
import mtgoracle.ui.board.BoardScreen
import mtgoracle.ui.kit.ArtImages
import mtgoracle.ui.kit.CardMode
import mtgoracle.ui.kit.ClickTarget
import mtgoracle.ui.kit.LocalArt
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * A graveyard or exile pops out over the table from its zone column's
 * header: every card in its frame, clickable and hoverable as on the table,
 * dragged by its top edge to a place that is kept, closed by its `×`. It
 * shows what the snapshot holds: a face-down exiled card stays a back.
 */
class ZonePanelTest {
    private val art = ArtImages(FakeArt(File(pngDir, "fake-art")))

    @Test
    fun `the graveyard pops out, card by card, moves where it is dragged, and closes`() {
        val board = sampleBoard()
        val me = board.players.first { it.isSeat }
        val them = board.players.first { !it.isSeat }
        assertTrue(me.graveyard.size >= 2, "the sample has a graveyard: ${me.graveyard}")
        val seat = FakeSeat(board, null)
        var layout: BoardLayout? = null
        OffscreenDriver(1800, 1200) {
            CompositionLocalProvider(LocalArt provides art) { BoardScreen(seat, "MTG Oracle", CardMode.ART, onLayoutChange = { layout = it }) }
        }.use { d ->
            d.settle(5)
            assertNull(d.registry[ClickTarget.Control("region:zone-panel-near-graveyard")])
            assertTrue(d.click(ClickTarget.Control("zone-panel:near-graveyard")), "the header opens it")
            d.settle(3)
            val panel = assertNotNull(d.registry[ClickTarget.Control("region:zone-panel-near-graveyard")], "the panel is up")
            for (card in board.players.flatMap { it.battlefield }) {
                val at = d.registry[ClickTarget.Card(card.id)] ?: continue
                assertTrue(!at.overlaps(panel), "it opens where it covers no card on the table: ${card.name} at $at, the panel $panel")
            }
            for (card in me.graveyard) {
                val at = d.registry.targets.filterIsInstance<ClickTarget.Card>().filter { it.id == card.id }.mapNotNull { d.registry[it] }
                assertTrue(at.any { panel.contains(it.center) }, "${card.name} is in the panel, in its frame: $at in $panel")
            }
            assertTrue("graveyard ${me.graveyard.size}" in d.text.all(), d.text.all())
            d.savePng(File(pngDir, "zone-panel-graveyard.png"))

            assertTrue(d.drag(ClickTarget.Control("region:zone-panel-near-graveyard-handle"), Offset(140f, -160f)))
            d.settle(2)
            val moved = assertNotNull(layout?.panels?.get("near-graveyard"), "the place is kept: $layout")
            val after = assertNotNull(d.registry[ClickTarget.Control("region:zone-panel-near-graveyard")])
            assertTrue(after.left > panel.left && after.top < panel.top, "it went where it was dragged: $panel -> $after ($moved)")

            assertTrue(d.click(ClickTarget.Control("zone-panel-close:near-graveyard")), "the × closes it")
            d.settle(2)
            assertNull(d.registry[ClickTarget.Control("region:zone-panel-near-graveyard")])

            // Theirs too; a face-down exiled card is a back, its name nowhere.
            assertTrue(d.click(ClickTarget.Control("zone-panel:far-exile")))
            d.settle(3)
            val theirs = assertNotNull(d.registry[ClickTarget.Control("region:zone-panel-far-exile")])
            val back = them.exile.single { it.hidden }
            assertTrue(d.registry[ClickTarget.Card(back.id)]?.let { theirs.contains(it.center) } == true, "the face-down card is in it, as its back")
            d.savePng(File(pngDir, "zone-panel-their-exile.png"))
        }
    }

    @Test
    fun `open panels stay open on the next board, and a command panel waits for a game with a command zone`() {
        var saved = BoardLayout()
        val board = sampleBoard()
        OffscreenDriver(1800, 1200) {
            CompositionLocalProvider(LocalArt provides art) { BoardScreen(FakeSeat(board, null), "MTG Oracle", CardMode.ART, onLayoutChange = { saved = it }) }
        }.use { d ->
            d.settle(5)
            assertTrue(d.click(ClickTarget.Control("zone-panel:near-graveyard")))
            assertTrue(d.click(ClickTarget.Control("zone-panel:far-exile")))
            d.settle(3)
        }
        assertEquals(listOf("near-graveyard", "far-exile"), saved.openPanels, "kept for the app to save")
        // A command panel left open from a Commander game, and a game without a command zone.
        val layout = saved.copy(openPanels = saved.openPanels + "near-command")
        OffscreenDriver(1800, 1200) {
            CompositionLocalProvider(LocalArt provides art) { BoardScreen(FakeSeat(board, null), "MTG Oracle", CardMode.ART, layout = layout) }
        }.use { d ->
            d.settle(6)
            val graveyard = assertNotNull(d.registry[ClickTarget.Control("region:zone-panel-near-graveyard")], "open again on a new board")
            assertNotNull(d.registry[ClickTarget.Control("region:zone-panel-far-exile")])
            assertNull(d.registry[ClickTarget.Control("region:zone-panel-near-command")], "no command panel in a game without the zone")
            for (card in board.players.flatMap { it.battlefield }) {
                val at = d.registry[ClickTarget.Card(card.id)] ?: continue
                assertTrue(!at.overlaps(graveyard), "reopened where it covers no card: ${card.name}")
            }
        }
    }

    @Test
    fun `the command zone is a panel of its own, not part of exile, and keeps its line once the commander is cast`() {
        val narset = card(300, "Narset, Enlightened Master", creature = true, cost = "{3}{U}{R}{W}")
        val board = sampleBoard().let { b -> b.copy(players = b.players.map { if (it.isSeat) it.copy(command = listOf(narset)) else it }) }
        val me = board.players.first { it.isSeat }
        val seat = FakeSeat(board, null)
        OffscreenDriver(1800, 1200) {
            CompositionLocalProvider(LocalArt provides art) { BoardScreen(seat, "MTG Oracle", CardMode.ART) }
        }.use { d ->
            d.settle(5)
            val text = d.text.all()
            assertTrue("command 1" in text && "exile ${me.exile.size} ▸" in text, "its own line, exile counted alone:\n$text")
            assertTrue(d.click(ClickTarget.Control("zone-panel:near-command")), "its header opens it")
            d.settle(3)
            val panel = assertNotNull(d.registry[ClickTarget.Control("region:zone-panel-near-command")])
            assertTrue(d.registry.targets.filterIsInstance<ClickTarget.Card>().filter { it.id == narset.id }.mapNotNull { d.registry[it] }.any { panel.contains(it.center) })
            assertTrue(d.click(ClickTarget.Control("zone-panel:near-exile")))
            d.settle(3)
            val exile = assertNotNull(d.registry[ClickTarget.Control("region:zone-panel-near-exile")])
            assertTrue(!exile.overlaps(panel), "the two panels open apart: $exile, $panel")
            assertTrue(d.registry.targets.filterIsInstance<ClickTarget.Card>().filter { it.id == narset.id }.mapNotNull { d.registry[it] }.none { exile.contains(it.center) }, "the commander is not in exile")
            d.savePng(File(pngDir, "zone-panel-command.png"))
            val header = d.registry[ClickTarget.Control("region:zone-header-near-exile")]
            seat.board.value = board.copy(players = board.players.map { if (it.isSeat) it.copy(command = emptyList()) else it })
            d.settle(4)
            assertTrue("command 0" in d.text.all(), "the line stays, empty")
            assertEquals(header, d.registry[ClickTarget.Control("region:zone-header-near-exile")], "and nothing in the column moved")
        }
    }
}
