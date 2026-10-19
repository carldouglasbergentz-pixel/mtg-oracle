package mtgoracle.ui

import androidx.compose.runtime.CompositionLocalProvider
import mtgoracle.core.model.BoardState
import mtgoracle.ui.board.BoardScreen
import mtgoracle.ui.board.effectNames
import mtgoracle.ui.board.emblemLabel
import mtgoracle.ui.kit.ArtImages
import mtgoracle.ui.kit.CardMode
import mtgoracle.ui.kit.ClickTarget
import mtgoracle.ui.kit.LocalArt
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Emblems have a place of their own: a row at the right end of each half's
 * midline edge (the top of yours, the bottom of the opponent's), never in the
 * exile list and never over a card.
 */
class EmblemsTest {
    private val art = ArtImages(FakeArt(File(pngDir, "fake-art")))

    private fun board(): BoardState = quietBoard().let { b ->
        val elspeth = card(80, "Emblem — Elspeth, Knight-Errant", type = "Emblem").copy(text = "Artifacts, creatures, enchantments, and lands you control are indestructible.")
        val liliana = card(81, "Emblem — Liliana of the Dark Realms", type = "Emblem").copy(text = "Swamps you control have \"{T}: Add {B}{B}{B}{B}.\"")
        b.copy(players = b.players.map { p -> if (p.isSeat) p.copy(effects = listOf(elspeth)) else p.copy(effects = listOf(liliana)) })
    }

    @Test
    fun `the label drops Forge's Emblem prefix`() {
        assertEquals("Elspeth, Knight-Errant", emblemLabel("Emblem — Elspeth, Knight-Errant"))
        assertEquals("Elspeth, Knight-Errant", emblemLabel("Emblem - Elspeth, Knight-Errant"))
        assertEquals("The Ring", emblemLabel("The Ring"))
    }

    @Test
    fun `the row says emblems while it holds only emblems, and effects with The Monarch among them`() {
        assertEquals("emblem" to listOf("Elspeth, Knight-Errant"), effectNames(listOf("Emblem — Elspeth, Knight-Errant")))
        assertEquals("effects" to listOf("The Monarch", "Emblem — Elspeth, Knight-Errant"), effectNames(listOf("The Monarch", "Emblem — Elspeth, Knight-Errant")))
        assertEquals("effect" to listOf("The Initiative"), effectNames(listOf("The Initiative")))
    }

    @Test
    fun `effects are a narrow list down the right edge of the half, by the midline, beside the cards`() {
        // As at the user's table: three of Forge's effects, a long name among them.
        val effects = listOf("Teferi, Time Raveler's Effect", "Narset, Enlightened Master's Effect", "Forth Eorlingas!'s Effect")
            .mapIndexed { i, n -> card(90 + i, n, type = "Effect").copy(text = "Effect text $i.") }
        val board = quietBoard().let { b -> b.copy(players = b.players.map { p -> if (p.isSeat) p.copy(effects = effects) else p }) }
        OffscreenDriver(1800, 1200) { CompositionLocalProvider(LocalArt provides art) { BoardScreen(FakeSeat(board, null), "MTG Oracle", CardMode.ART) } }.use { d ->
            d.settle(5)
            d.savePng(File(pngDir, "effects-list.png"))
            val near = d.registry[ClickTarget.Control("region:near-field")]!!
            val at = effects.map { d.registry[ClickTarget.Card(it.id)]!! }
            assertEquals(3, at.map { it.top }.toSet().size, "one to a line: $at")
            assertTrue(at.all { it.right > near.right - near.width * 0.2f && it.top - near.top < near.height * 0.2f }, "at the top right of my half: $at in $near")
            val cards = board.players.flatMap { it.battlefield }.mapNotNull { d.registry[ClickTarget.Card(it.id)] }
            assertTrue(at.none { e -> cards.any { it.overlaps(e) } }, "over no card")
            val text = d.text.all()
            assertTrue("effects 3" in text && "Teferi, Time Raveler" in text && "'s Effect" !in text, text)
            assertTrue(Regex("""Narset, Enlighte\S*…""").containsMatchIn(text), "a long name cut with …:\n$text")
            assertTrue(d.hover(ClickTarget.Card(91)))
            d.settle(3)
            assertTrue("Effect text 1." in d.text.all(), "the whole of it in the zoom pane")
        }
    }

    @Test
    fun `The Monarch sits in the effects row, not in the command list`() {
        val monarch = card(82, "The Monarch", type = "Effect").copy(text = "At the beginning of your end step, draw a card.")
        val board = quietBoard().let { b -> b.copy(players = b.players.map { p -> if (p.isSeat) p.copy(effects = listOf(monarch)) else p }) }
        OffscreenDriver(1800, 1200) { CompositionLocalProvider(LocalArt provides art) { BoardScreen(FakeSeat(board, null), "MTG Oracle", CardMode.ART) } }.use { d ->
            d.settle(5)
            val row = d.registry[ClickTarget.Control("region:near-effects")]!!
            assertTrue(row.contains(d.registry[ClickTarget.Card(82)]!!.center), "The Monarch is in my effects row")
            val text = d.text.all()
            assertTrue("effect " in text && "command" !in text, "named an effect, and no command line for it:\n$text")
        }
    }

    @Test
    fun `each half's emblems sit at its midline edge, on the right, over no card`() {
        val seat = FakeSeat(board(), null)
        OffscreenDriver(1800, 1200) { CompositionLocalProvider(LocalArt provides art) { BoardScreen(seat, "MTG Oracle", CardMode.ART) } }.use { d ->
            d.settle(5)
            d.savePng(File(pngDir, "emblems.png"))
            val near = d.registry[ClickTarget.Control("region:near-field")]!!
            val far = d.registry[ClickTarget.Control("region:far-field")]!!
            val mine = d.registry[ClickTarget.Card(80)]!!
            val theirs = d.registry[ClickTarget.Card(81)]!!
            assertTrue(mine.top - near.top < near.height * 0.1f && mine.right > near.center.x, "mine at the top right of my half: $mine in $near")
            assertTrue(far.bottom - theirs.bottom < far.height * 0.1f && theirs.right > far.center.x, "theirs at the bottom right of theirs: $theirs in $far")
            val cards = board().players.flatMap { it.battlefield }.mapNotNull { d.registry[ClickTarget.Card(it.id)] }
            for (e in listOf(mine, theirs)) assertTrue(cards.none { it.overlaps(e) }, "$e covers no card")
            assertTrue("Ancestral Recall" in d.text.all() && "exile 1" in d.text.all() && "command" !in d.text.all(), "the exile list holds no emblem")
            d.hover(ClickTarget.Card(80))
            d.settle(3)
            assertTrue("indestructible" in d.text.all(), "a hover shows the emblem's text")
        }
    }
}
