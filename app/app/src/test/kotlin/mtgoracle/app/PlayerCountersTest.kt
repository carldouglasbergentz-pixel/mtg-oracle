package mtgoracle.app

import mtgoracle.core.model.InputKind
import mtgoracle.core.model.InputPrompt
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A player's energy (and the other counters a player can have) reach the board from Forge, and are shown (2026-10-19). */
class PlayerCountersTest {
    private val start = listOf(
        "turn=3", "activeplayer=human", "activephase=MAIN1", "humanlife=20", "ailife=20",
        "humancounters=ENERGY=3,EXPERIENCE=1", "aicounters=POISON=2",
        "humanhand=", "humanbattlefield=Island", "humanlibrary=" + List(20) { "Island" }.joinToString(";"),
        "aihand=", "aibattlefield=Swamp", "ailibrary=" + List(20) { "Swamp" }.joinToString(";"),
    )

    @Test
    fun `energy and experience are on the board and in the zone column, poison stays beside life`() {
        Scenario("player-counters", start, policy = { _, _, _ -> null }).use { s ->
            s.playUntil { (s.match.seat.prompt.value as? InputPrompt)?.kind == InputKind.PRIORITY }
            assertEquals(mapOf("energy" to 3, "experience" to 1), s.board.seat!!.counters)
            val ai = s.board.players.first { !it.isSeat }
            assertEquals(2, ai.poison)
            assertTrue(ai.counters.isEmpty(), "poison is not counted twice: ${ai.counters}")
            val text = s.screenText()
            assertContains(text, "energy 3 · experience 1")
            assertContains(text, "poison 2")
            s.png("player-counters")
        }
    }
}
