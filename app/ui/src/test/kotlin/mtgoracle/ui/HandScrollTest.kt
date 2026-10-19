package mtgoracle.ui

import androidx.compose.runtime.CompositionLocalProvider
import mtgoracle.ui.board.BoardScreen
import mtgoracle.ui.board.SlotPlace
import mtgoracle.ui.board.ZoneKind
import mtgoracle.ui.board.hiddenBeside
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

/** A hand too wide even overlapped scrolls by the wheel and by its `+N ▸` (Tamiyo's ultimate drew 42, 2026-10-19). */
class HandScrollTest {
    private val art = ArtImages(FakeArt(File(pngDir, "fake-art")))

    @Test
    fun `a hand of 42 scrolls with the wheel and pages with its markers, counting what is out of view`() {
        val hand = (0 until 42).map { card(500 + it, "Card $it", cost = "{U}") }
        val board = sampleBoard().let { b -> b.copy(players = b.players.map { if (it.isSeat) it.copy(hand = hand, handCount = hand.size) else it }) }
        val seat = FakeSeat(board, null)
        OffscreenDriver(1600, 1000) { CompositionLocalProvider(LocalArt provides art) { BoardScreen(seat, "MTG Oracle", CardMode.ART) } }.use { d ->
            d.settle(5)
            val lane = ClickTarget.Control("region:hand-1-scroll")
            val right = ClickTarget.Control("hand-1-right")
            val left = ClickTarget.Control("hand-1-left")
            assertNotNull(d.registry[lane], "the hand scrolls")
            assertNull(d.registry[left], "nothing out of view on the left at the start")
            val hiddenAtStart = Regex("""\+(\d+) ▸""").find(d.text.all())!!.groupValues[1].toInt()
            assertTrue(hiddenAtStart > 0)
            val lastCard = ClickTarget.Card(541)
            val middle = ClickTarget.Card(515)
            val before = d.registry[middle]!!
            assertTrue(before.width > 0f, "in view at the start: $before")
            assertTrue(d.wheel(lane, 3f), "the plain wheel")
            val after = d.registry[middle]!!
            assertTrue(after.left < before.left, "the hand moved left under the wheel: $before -> $after")
            assertNotNull(d.registry[left], "now cards are out of view on the left, and it says so")
            d.savePng(File(pngDir, "hand-scrolled.png"))
            // The marker pages to the end.
            repeat(10) { if (d.registry[right] != null) { d.click(right); d.settle(20) } }
            assertNull(d.registry[right], "paged to the end, nothing left on the right")
            val end = d.registry[lastCard]!!
            assertTrue(end.width > 0f && end.right <= d.registry[ClickTarget.Control("region:hand-1-scroll")]!!.right + 1f, "the last card in view: $end")
            assertTrue(d.click(lastCard), "and it can be played")
        }
    }

    @Test
    fun `what is out of view on either side, as the lane moves`() {
        val slots = (0 until 10).map { SlotPlace(ZoneKind.CREATURES, it, 0, it * 7, if (it == 9) 21 else 7) }
        assertEquals(0 to 2, hiddenBeside(slots, offset = 0, cols = 60))
        assertEquals(2 to 0, hiddenBeside(slots, offset = 14, cols = 60))
        assertEquals(3 to 0, hiddenBeside(slots, offset = 15, cols = 60), "a card whose name is cut counts as out of view")
    }
}
