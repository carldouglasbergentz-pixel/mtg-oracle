package mtgoracle.forge

import kotlin.test.Test
import kotlin.test.assertEquals

/** A card's effect in the command zone is named for its source, without the id Forge adds (2026-10-19). */
class EffectNameTest {
    @Test
    fun `the id goes, the rest of Forge's name stays`() {
        assertEquals("Teferi, Time Raveler's Effect", effectName("Teferi, Time Raveler (36)'s Effect"))
        assertEquals("Forth Eorlingas!'s Effect", effectName("Forth Eorlingas! (15)'s Effect"))
        assertEquals("The Monarch", effectName("The Monarch"))
        assertEquals("Ajani (Steadfast)'s effect", effectName("Ajani (Steadfast) (4)'s effect"), "the id right before 's effect, not a name's own brackets")
    }
}
