package mtgoracle.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import mtgoracle.core.model.ChoiceOption
import mtgoracle.core.model.ChoicePrompt
import mtgoracle.core.model.SeatAction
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
import kotlin.test.assertTrue

/**
 * A card Forge shows you (Enlightened Tutor's find) is drawn over the table,
 * large, with what Forge said of it; OK answers the reveal, and a hover puts
 * the card in the zoom pane.
 */
class RevealPanelTest {
    @Test
    fun `a revealed card is drawn over the table until OK`() {
        val sylvan = card(900, "Sylvan Library", cost = "{1}{G}", type = "Enchantment").copy(text = "At the beginning of your draw step, you may draw two additional cards.")
        val reveal = ChoicePrompt(7, "Looking at cards in AI (Rakdos)'s library", listOf(ChoiceOption("Sylvan Library (900)", card = sylvan)), -1, -1)
        val seat = FakeSeat(quietBoard(), reveal)
        val art = ArtImages(FakeArt(File(pngDir, "fake-art")), decoder = { it.run() })
        OffscreenDriver(1600, 900) {
            CompositionLocalProvider(LocalArt provides art) { BoardScreen(seat, "MTG Oracle", CardMode.TEXT) }
        }.use { d ->
            d.settle(5)
            assertNotNull(d.registry[ClickTarget.Control("region:reveal")], "the panel")
            val text = d.text.all()
            assertTrue("shown to you" in text && "Looking at cards in AI (Rakdos)'s library" in text && "Sylvan Library" in text, text)
            // One OK, the panel's: the left column only says where the cards are.
            val ok = assertNotNull(d.registry[ClickTarget.Done])
            assertTrue(d.registry[ClickTarget.Control("region:reveal")]!!.contains(ok.center), "the OK is the panel's")
            assertTrue("shown in the panel" in text, text)
            d.savePng(File(pngDir, "reveal-panel.png"))
            assertTrue(d.hover(ClickTarget.Control("reveal:0")))
            d.settle(3)
            d.savePng(File(pngDir, "reveal-panel-hover.png"))
            assertTrue("draw two additional cards" in d.text.all(), "the hovered card in the zoom pane")
            assertTrue(d.click(ClickTarget.Done))
            assertEquals(listOf(7L to (SeatAction.Choose(emptyList()) as SeatAction)), seat.answers.toList(), "OK answers the reveal")
        }
    }

    @Test
    fun `the panel is dragged by its top edge, and the next reveal opens where it was left`() {
        val sash = card(901, "Lion Sash", cost = "{1}{W}", type = "Artifact Creature")
        fun reveal(id: Long) = ChoicePrompt(id, "Looking at cards in AI's hand", listOf(ChoiceOption("Lion Sash", card = sash)), -1, -1)
        val seat = FakeSeat(quietBoard(), reveal(7))
        var saved = BoardLayout()
        val panel = ClickTarget.Control("region:reveal")
        val art = ArtImages(FakeArt(File(pngDir, "fake-art")), decoder = { it.run() })
        val left = OffscreenDriver(1600, 900) {
            CompositionLocalProvider(LocalArt provides art) { BoardScreen(seat, "MTG Oracle", CardMode.TEXT, onLayoutChange = { saved = it }) }
        }.use { d ->
            d.settle(5)
            val start = d.registry[panel]!!
            assertTrue(d.drag(ClickTarget.Control("region:reveal-handle"), Offset(-200f, 120f)))
            val moved = d.registry[panel]!!
            assertEquals(start.left - 200f, moved.left, 12f, "it went where it was dragged: $start -> $moved")
            assertEquals(start.top + 120f, moved.top, 12f)
            assertNotNull(saved.revealCol, "the place went to the app to keep")
            // The next reveal in the game opens there too.
            assertTrue(d.click(ClickTarget.Done))
            seat.prompt.value = reveal(8)
            d.settle(5)
            assertEquals(moved, d.registry[panel], "the next reveal opens where the last was left")
            moved
        }
        OffscreenDriver(1600, 900) {
            CompositionLocalProvider(LocalArt provides art) { BoardScreen(seat, "MTG Oracle", CardMode.TEXT, layout = saved) }
        }.use { d ->
            d.settle(5)
            assertEquals(left, d.registry[panel], "and a new board too")
        }
    }
}
