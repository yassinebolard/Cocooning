package fr.agdc.cocooning.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocoShapes
import fr.agdc.cocooning.designsystem.CocoonColors
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.icons.CocoIcons

/**
 * Les quatre phases : chacune a une couleur, une icône, un emoji et un nom. La couleur n'est
 * jamais seule : l'emoji (ou l'icône) et le nom l'accompagnent toujours.
 *
 * @param emoji affiché en texte, avec la police système (interface allégée).
 * @param nomCourt un mot, pour la légende et le centre de l'anneau.
 */
enum class PhaseCycle(val nom: String, val icone: ImageVector, val emoji: String, val nomCourt: String) {
    Menstruelle("Phase menstruelle", CocoIcons.Goutte, "🩸", "Règles"),
    Folliculaire("Phase folliculaire", CocoIcons.Feuille, "🌱", "Folliculaire"),
    Ovulatoire("Phase ovulatoire", CocoIcons.Soleil, "☀️", "Ovulation"),
    Luteale("Phase lutéale", CocoIcons.Lune, "🌙", "Lutéale"),
    ;

    fun couleur(c: CocoonColors): Color = when (this) {
        Menstruelle -> c.phaseMenstruelle
        Folliculaire -> c.phaseFolliculaire
        Ovulatoire -> c.phaseOvulatoire
        Luteale -> c.phaseLuteale
    }
}

/**
 * Puce d'une phase du cycle : pastille ronde avec l'icône, nom de la phase, plage de jours.
 * Texte `sur-phase` (au moins 8:1). La phase du jour reçoit une bordure `texte` de 2 dp et
 * la mention « phase du jour » pour TalkBack. Non interactive : pas de cible tactile.
 *
 * @param plageJours par exemple « J17 à J28 ».
 */
@Composable
fun PhaseChip(
    phase: PhaseCycle,
    plageJours: String,
    modifier: Modifier = Modifier,
    actuelle: Boolean = false,
) {
    val cocoon = CocooningTheme.cocoon
    val lecture = buildString {
        append(phase.nom).append(", ").append(plageJours)
        if (actuelle) append(", phase du jour")
    }
    Surface(
        color = phase.couleur(cocoon),
        contentColor = cocoon.onPhase,
        shape = CocoShapes.Pilule,
        border = if (actuelle) BorderStroke(2.dp, MaterialTheme.colorScheme.onSurface) else null,
        modifier = modifier.clearAndSetSemantics { contentDescription = lecture },
    ) {
        Row(
            modifier = Modifier.padding(start = 6.dp, end = Dimens.Space4, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.Space2),
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .background(cocoon.surface, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    phase.icone,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(Dimens.IconSizeSmall),
                )
            }
            Column(modifier = Modifier.weight(1f, fill = false)) {
                Text(phase.nom, style = MaterialTheme.typography.labelMedium)
                Text(plageJours, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/**
 * Légende de l'anneau du cycle : une petite puce par phase, « emoji + nom court » sur la couleur
 * de la phase. La phase du jour a une bordure et la mention « phase du jour » pour TalkBack.
 * Les puces passent à la ligne quand le texte grandit.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LegendePhases(
    modifier: Modifier = Modifier,
    actuelle: PhaseCycle? = null,
) {
    val cocoon = CocooningTheme.cocoon
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(Dimens.Space2, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space2),
    ) {
        PhaseCycle.entries.forEach { phase ->
            val duJour = phase == actuelle
            Surface(
                color = phase.couleur(cocoon),
                contentColor = cocoon.onPhase,
                shape = CocoShapes.Pilule,
                border = if (duJour) BorderStroke(2.dp, MaterialTheme.colorScheme.onSurface) else null,
                modifier = Modifier.clearAndSetSemantics {
                    contentDescription = if (duJour) "${phase.nom}, phase du jour" else phase.nom
                },
            ) {
                Text(
                    "${phase.emoji} ${phase.nomCourt}",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = Dimens.Space3, vertical = 6.dp),
                )
            }
        }
    }
}

@CocoPreviews
@Composable
private fun PhaseChipPreview() {
    CocooningTheme {
        Column(
            modifier = Modifier.padding(Dimens.Space5),
            verticalArrangement = Arrangement.spacedBy(Dimens.Space2),
        ) {
            PhaseChip(PhaseCycle.Menstruelle, "J1 à J5")
            PhaseChip(PhaseCycle.Folliculaire, "J6 à J13")
            PhaseChip(PhaseCycle.Ovulatoire, "J14 à J16")
            PhaseChip(PhaseCycle.Luteale, "J17 à J28", actuelle = true)
        }
    }
}
