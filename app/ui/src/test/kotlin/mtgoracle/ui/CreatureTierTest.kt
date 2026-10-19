package mtgoracle.ui

import androidx.compose.runtime.CompositionLocalProvider
import mtgoracle.ui.board.BoardScreen
import mtgoracle.ui.kit.ArtImages
import mtgoracle.ui.kit.CardMode
import mtgoracle.ui.kit.ClickTarget
import mtgoracle.ui.kit.LocalArt
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Nine lands, Scroll Rack and six planeswalkers took the whole table down a
 * size, and a lone Narset stood small in an empty half (the user's picture,
 * 2026-10-19): the creatures take larger frames where the rows are there.
 */
class CreatureTierTest {
    private val art = ArtImages(FakeArt(File(pngDir, "fake-art")))

    @Test
    fun `a lone creature beside a wide back row is drawn larger than the lands, and both halves' creatures alike`() {
        var id = 700
        val lands = listOf("Island", "Tundra", "Meticulous Archive", "Elegant Parlor", "Seachrome Coast", "Emeria, Shattered Skyclave",
            "Sacred Foundry", "Hallowed Fountain", "Reflecting Pool").map { card(id++, it, land = true) }
        val rack = card(id++, "Scroll Rack", cost = "{2}", type = "Artifact")
        val walkers = listOf("The Wandering Emperor", "Elminster", "Jace, the Mind Sculptor", "Teferi, Time Raveler", "The Theorist", "Teferi, Hero of Dominaria")
            .map { card(id++, it, cost = "{2}{W}{U}", type = "Legendary Planeswalker") }
        val narset = card(id++, "Narset, Enlightened Master", creature = true, cost = "{3}{U}{R}{W}")
        val theirLands = (0 until 6).map { card(id++, "Plains", land = true).copy(tapped = it % 2 == 0) }
        val token = card(id++, "Human Token", creature = true)
        val board = sampleBoard().copy(stack = emptyList()).let { b ->
            b.copy(players = b.players.map { p ->
                if (p.isSeat) p.copy(battlefield = lands + rack + walkers + narset) else p.copy(battlefield = theirLands + token)
            })
        }
        val seat = FakeSeat(board, null)
        OffscreenDriver(2045, 1347) { CompositionLocalProvider(LocalArt provides art) { BoardScreen(seat, "MTG Oracle", CardMode.ART) } }.use { d ->
            d.settle(6)
            d.savePng(File(pngDir, "creature-tier.png"))
            val creature = d.registry[ClickTarget.Card(narset.id)]!!
            val land = d.registry[ClickTarget.Card(lands.last().id)]!!
            val walker = d.registry[ClickTarget.Card(walkers.first().id)]!!
            assertTrue(creature.height > land.height, "Narset larger than the lands: $creature vs $land")
            assertEquals(land.height, walker.height, 1f, "the back row keeps one size")
            assertEquals(creature.height, d.registry[ClickTarget.Card(token.id)]!!.height, 1f, "a creature is the same size on either side")
        }
    }
}
