package mtgoracle.ui.board

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import mtgoracle.core.model.PlayerState
import mtgoracle.ui.kit.CardChip
import mtgoracle.ui.kit.ClickTarget
import mtgoracle.ui.kit.GridText
import mtgoracle.ui.kit.cells
import mtgoracle.ui.kit.face
import mtgoracle.ui.kit.fit
import mtgoracle.ui.kit.region
import mtgoracle.ui.theme.Palette

/** The effects list's width: a name cut with `…`, the whole of it in the zoom pane on a hover. */
const val EFFECT_COLS = 22

/** The columns a half gives its effects at its right edge, the gap before them included: none while it has none. */
fun effectCols(player: PlayerState): Int = if (player.effects.isEmpty()) 0 else EFFECT_COLS + 1

private val EMBLEM_PREFIX = Regex("^Emblem\\s*[—–-]\\s*")
private val EFFECT_SUFFIX = Regex("'s [Ee]ffect$")

/** An emblem's name without Forge's `Emblem — ` before it: the row already says what they are. */
fun emblemLabel(name: String): String = name.replace(EMBLEM_PREFIX, "")

/**
 * What the list is called and what its lines say: `emblems` and their names alone, or `effects` and each by
 * the card it came from (`Teferi, Time Raveler`, not Forge's `Teferi, Time Raveler's Effect`).
 */
fun effectNames(names: List<String>): Pair<String, List<String>> =
    if (names.all { EMBLEM_PREFIX.containsMatchIn(it) }) "emblem${if (names.size > 1) "s" else ""}" to names.map(::emblemLabel)
    else (if (names.size > 1) "effects" else "effect") to names.map { it.replace(EFFECT_SUFFIX, "") }

/**
 * A player's emblems and effects (The Monarch, The Initiative, a dungeon, a
 * card's lasting effect): the command zone's cards other than commanders, in
 * a narrow list at the right edge of their half, by the midline (the top of
 * yours, the bottom of theirs), one to a line. A row across the half's top
 * read badly with three of them (the user, 2026-10-19). A hover shows one
 * whole in the zoom pane, as any card's.
 */
@Composable
fun EffectList(player: PlayerState, looks: Looks, side: String, rows: Int, far: Boolean, onMat: Boolean = false) {
    val (title, names) = effectNames(player.effects.map { it.name })
    Column(
        Modifier.cells(EFFECT_COLS, rows).region("$side-effects").verticalScroll(rememberScrollState(), reverseScrolling = far),
        verticalArrangement = if (far) Arrangement.Bottom else Arrangement.Top,
    ) {
        // Over a playmat the text is on the background, as the zones' labels are.
        val back = if (onMat) Modifier.background(Palette.background) else Modifier
        GridText(fit("$title ${player.effects.size}", EFFECT_COLS), back, color = Palette.dim)
        player.effects.forEachIndexed { i, e ->
            Column(back) { CardChip(e.face().copy(name = names[i]), looks.emphasis(e), ClickTarget.Card(e.id), looks.onClick, looks.onHover, maxCols = EFFECT_COLS) }
        }
    }
}
