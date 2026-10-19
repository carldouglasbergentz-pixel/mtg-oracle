package mtgoracle.ui

import mtgoracle.ui.board.ButtonSpot
import mtgoracle.ui.board.layButtons
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The prompt's buttons on whole cells: Concede against End Turn's edge, 2026-10-19. */
class PromptButtonsTest {
    @Test
    fun `at the narrowest column Concede starts the second line, under the first button`() {
        val (spots, concede) = layButtons(listOf("OK", "End Turn"), "Concede", cols = 28)
        assertEquals(listOf(ButtonSpot(0, 0), ButtonSpot(0, 7)), spots)
        assertEquals(ButtonSpot(1, 0), concede)
    }

    @Test
    fun `Concede keeps its place whatever the prompt's buttons`() {
        for (labels in listOf(emptyList(), listOf("OK"), listOf("OK", "Cancel"), listOf("Yes", "No"))) {
            assertEquals(ButtonSpot(1, 0), layButtons(labels, "Concede", cols = 28).second, "$labels")
        }
    }

    @Test
    fun `a button wraps with its gap, and Concede gives way to a second line of the prompt's`() {
        val (spots, concede) = layButtons(listOf("Attack with all", "Cancel attack", "Done"), "Concede", cols = 28)
        assertEquals(listOf(ButtonSpot(0, 0), ButtonSpot(1, 0), ButtonSpot(1, 18)), spots)
        assertNull(concede)
    }

    @Test
    fun `a button that fits no line is left out, never drawn past the edge`() {
        val (spots, _) = layButtons(listOf("A", "B", "C", "D", "E"), null, cols = 12)
        // [ A ] is 5 wide: two to a line of 12 (5 + 1 + 5), and two lines.
        assertEquals(listOf(ButtonSpot(0, 0), ButtonSpot(0, 6), ButtonSpot(1, 0), ButtonSpot(1, 6), null), spots)
    }
}
