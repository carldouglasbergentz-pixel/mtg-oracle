package mtgoracle.app

import mtgoracle.core.model.BoardState
import mtgoracle.core.model.ChoicePrompt
import mtgoracle.core.model.InputKind
import mtgoracle.core.model.InputPrompt
import mtgoracle.core.model.Prompt
import mtgoracle.core.model.SeatAction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * An emblem in a real game reaches the board as one: Elspeth's ultimate puts
 * it in the command zone, and the snapshot carries it in the player's
 * `effects` (Forge's own flag, `CardView.isEmblem`), not with the commanders.
 */
class EmblemGameTest {
    private fun priority(p: Prompt) = p is InputPrompt && p.kind == InputKind.PRIORITY
    private fun BoardState.me() = seat!!

    @Test
    fun `Elspeth's ultimate gives an emblem, and the board has it as one`() {
        val setup = listOf(
            "turn=3", "activeplayer=human", "activephase=MAIN1", "removesummoningsickness=true", "humanlife=20", "ailife=20",
            "humanhand=", "humanbattlefield=Elspeth, Knight-Errant|Counters:LOYALTY=8;Plains", "humangraveyard=",
            "humanlibrary=" + List(20) { "Plains" }.joinToString(";"),
            "aihand=", "aibattlefield=", "ailibrary=" + List(20) { "Swamp" }.joinToString(";"),
        )
        Scenario("emblem-elspeth", setup) { p, b, _ ->
            val elspeth = b.me().battlefield.firstOrNull { it.name == "Elspeth, Knight-Errant" }
            when {
                priority(p) && b.stack.isEmpty() && b.activePlayerId == b.me().id && elspeth != null && b.me().effects.isEmpty() -> SeatAction.ClickCard(elspeth.id)
                p is ChoicePrompt && p.options.any { it.label.startsWith("-8") } -> SeatAction.Choose(listOf(p.options.indexOfFirst { it.label.startsWith("-8") }))
                priority(p) -> SeatAction.Ok
                else -> null
            }
        }.use { s ->
            s.playUntil { s.board.me().effects.isNotEmpty() }
            val emblem = s.board.me().effects.single()
            assertTrue("Elspeth" in emblem.name && "indestructible" in emblem.text.lowercase(), "the emblem, named and with its text: $emblem")
            assertEquals(emptyList(), s.board.me().command.map { it.name }, "not in the command list with the commanders")
            assertEquals(emblem, s.board.card(emblem.id), "found by id, for the zoom pane")
        }
    }

    @Test
    fun `becoming the monarch puts The Monarch among the effects, never with the commanders`() {
        val setup = listOf(
            "turn=3", "activeplayer=human", "activephase=MAIN1", "removesummoningsickness=true", "humanlife=20", "ailife=20",
            "humanhand=Azure Fleet Admiral", "humanbattlefield=Island;Island;Island;Island",
            "humanlibrary=" + List(20) { "Island" }.joinToString(";"),
            "aihand=", "aibattlefield=", "ailibrary=" + List(20) { "Swamp" }.joinToString(";"),
        )
        Scenario("monarch", setup) { p, b, _ ->
            val admiral = b.me().hand.firstOrNull { it.name == "Azure Fleet Admiral" }
            when {
                priority(p) && b.stack.isEmpty() && admiral != null -> SeatAction.ClickCard(admiral.id)
                p is InputPrompt && p.kind == InputKind.PAY_MANA -> SeatAction.Ok
                priority(p) -> SeatAction.Ok
                else -> null
            }
        }.use { s ->
            s.playUntil { s.board.me().effects.any { it.name == "The Monarch" } }
            assertEquals(emptyList(), s.board.me().command.map { it.name }, "the command list holds commanders only")
            val text = s.screenText()
            assertTrue("The Monarch" in text && "command" !in text, "on the board as an effect, with no command line:\n$text")
            s.png("monarch-effect")
        }
    }
}
