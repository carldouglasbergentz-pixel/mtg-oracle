package mtgoracle.ui.board

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import mtgoracle.core.model.PlayerState
import mtgoracle.ui.kit.CardChip
import mtgoracle.ui.kit.ClickTarget
import mtgoracle.ui.kit.GridText
import mtgoracle.ui.kit.cellHeight
import mtgoracle.ui.kit.face
import mtgoracle.ui.kit.region
import mtgoracle.ui.theme.Palette

/** The rows a half gives its effects: one, at the midline edge, while it has any. */
fun effectRows(player: PlayerState): Int = if (player.effects.isEmpty()) 0 else 1

private val EMBLEM_PREFIX = Regex("^Emblem\\s*[—–-]\\s*")

/** An emblem's name without Forge's `Emblem — ` before it: the row already says what they are. */
fun emblemLabel(name: String): String = name.replace(EMBLEM_PREFIX, "")

/** What the row is called and what its chips say: `emblems` and their names alone, or `effects` and each as Forge names it. */
fun effectNames(names: List<String>): Pair<String, List<String>> =
    if (names.all { EMBLEM_PREFIX.containsMatchIn(it) }) "emblem${if (names.size > 1) "s" else ""}" to names.map(::emblemLabel)
    else (if (names.size > 1) "effects" else "effect") to names

/**
 * A player's emblems and effects (The Monarch, The Initiative, a dungeon), at
 * the right end of their battlefield's midline edge, always there while they
 * have any: the command zone's cards other than commanders, which read as
 * exiled cards in the exile list once and as commanders in the command list
 * after. A hover shows the text in the zoom pane, as any card's.
 */
@Composable
fun EffectRow(player: PlayerState, looks: Looks, side: String, onMat: Boolean = false) {
    Row(Modifier.fillMaxWidth().cellHeight(1).region("$side-effects"), horizontalArrangement = Arrangement.End) {
        val (title, names) = effectNames(player.effects.map { it.name })
        // Over a playmat the label is on the background, as the zones' labels are.
        if (onMat) GridText("$title ", background = Palette.background) else GridText("$title ", color = Palette.dim)
        player.effects.forEachIndexed { i, e ->
            CardChip(e.face().copy(name = names[i]), looks.emphasis(e), ClickTarget.Card(e.id), looks.onClick, looks.onHover)
            GridText(" ")
        }
    }
}
