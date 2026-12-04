package fr.agdc.cocooning.feature.cycle

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import fr.agdc.cocooning.core.cycle.domaine.ModePause
import fr.agdc.cocooning.core.cycle.domaine.PauseSuivi
import fr.agdc.cocooning.core.cycle.domaine.ProjetBebe
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.CocoButtonStyle
import fr.agdc.cocooning.designsystem.components.CocoCard
import fr.agdc.cocooning.designsystem.components.CocoLigneInterrupteur
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Titre de la carte selon la pause. */
internal fun titrePause(pause: PauseSuivi): String = when (pause.mode) {
    ModePause.Pause -> "Suivi en pause"
    ModePause.Grossesse -> "Grossesse"
}

/** Emoji de la pause. */
internal fun emojiPause(pause: PauseSuivi): String = when (pause.mode) {
    ModePause.Pause -> "⏸️"
    ModePause.Grossesse -> "🤰"
}

private val formatDepuis = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH)

/** « Depuis le 3 décembre 2026 ». */
internal fun texteDepuis(depuis: LocalDate): String = "Depuis le ${formatDepuis.format(depuis)}"

/** À la place de l'anneau pendant la pause (EF-CYC-14) : emoji, deux ou trois mots, Reprendre. */
@Composable
internal fun CartePause(pause: PauseSuivi, onReprendre: () -> Unit) {
    CocoCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.Space2),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.clearAndSetSemantics {
                    contentDescription = "${titrePause(pause)}. ${texteDepuis(pause.depuis)}. $AIDE_PAUSE"
                },
            ) {
                Text(emojiPause(pause), style = MaterialTheme.typography.displaySmall)
                Text(titrePause(pause), style = MaterialTheme.typography.titleLarge)
                Text(
                    "depuis le ${dateCourte(pause.depuis)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            CocoButton(
                texte = "Reprendre",
                onClick = onReprendre,
                style = CocoButtonStyle.Tonal,
                icone = CocoIcons.Lecture,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * Feuille « Pause » : le mode projet bébé (EF-CYC-15), puis la pause simple ou la grossesse
 * (EF-CYC-14). Les explications sont dans l'aide de l'onglet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FeuillePause(
    projetBebe: Boolean,
    onProjetBebe: (Boolean) -> Unit,
    onChoisir: (ModePause) -> Unit,
    onFermer: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onFermer) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimens.Space5)
                .padding(bottom = Dimens.Space6),
            verticalArrangement = Arrangement.spacedBy(Dimens.Space3),
        ) {
            Text(
                "Mon suivi",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            CocoLigneInterrupteur(
                libelle = "👶 Projet bébé",
                detail = "Fenêtre fertile en avant",
                actif = projetBebe,
                onChange = onProjetBebe,
            )
            Text(
                "Ni prévisions, ni rappels, ni partage :",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            CocoButton(
                texte = "⏸️ Mettre en pause",
                onClick = { onChoisir(ModePause.Pause) },
                style = CocoButtonStyle.Tonal,
                modifier = Modifier.fillMaxWidth(),
            )
            CocoButton(
                texte = "🤰 Grossesse",
                onClick = { onChoisir(ModePause.Grossesse) },
                style = CocoButtonStyle.Tonal,
                modifier = Modifier.fillMaxWidth(),
            )
            CocoButton(texte = "Annuler", onClick = onFermer, style = CocoButtonStyle.Texte, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** Lignes du mode « projet bébé » (EF-CYC-15) : des estimations, jamais une promesse. */
internal fun textesProjetBebe(jours: ProjetBebe.Jours, aujourdhui: LocalDate): List<String> = listOf(
    "Fenêtre fertile estimée ${fourchette(jours.fenetre, aujourdhui)}",
    "Jours les plus favorables ${fourchette(jours.favorables, aujourdhui)}",
)

/** « 3 au 8 déc. » : la fenêtre fertile en court, pour la pastille. */
internal fun fenetreCourte(jours: ProjetBebe.Jours): String =
    "${dateCourte(jours.fenetre.start)} au ${dateCourte(jours.fenetre.endInclusive)}"
