package mtgoracle.data

import mtgoracle.data.sync.ScryfallPace
import mtgoracle.data.sync.Upstream
import kotlin.test.Test
import kotlin.test.assertEquals

/** Scryfall allows 2 searches a second and 10 other API calls; the printings sync searches set by set. */
class ScryfallPaceTest {
    @Test
    fun `a search waits half a second, the rest a tenth`() {
        assertEquals(500L, ScryfallPace.gapMillis(Upstream.scryfallSetSearch("trk")))
        assertEquals(500L, ScryfallPace.gapMillis("https://api.scryfall.com/cards/named?exact=Sol%20Ring"))
        assertEquals(100L, ScryfallPace.gapMillis(Upstream.SCRYFALL_SETS))
        assertEquals(100L, ScryfallPace.gapMillis("https://api.scryfall.com/cards/c18/263"))
    }

    @Test
    fun `a 429 waits what Scryfall asks, else longer each time`() {
        assertEquals(30_000L, ScryfallPace.backoffMillis(1, "30"))
        assertEquals(10_000L, ScryfallPace.backoffMillis(1, null))
        assertEquals(20_000L, ScryfallPace.backoffMillis(2, "soon"))
        assertEquals(10_000L, ScryfallPace.backoffMillis(1, "0"))
    }
}
