package fr.agdc.cocooning.feature.cycle

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import fr.agdc.cocooning.core.cycle.domaine.SignalMedical
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoAide
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.CocoButtonStyle
import fr.agdc.cocooning.designsystem.components.CocoCarteDouce
import fr.agdc.cocooning.designsystem.icons.CocoIcons

/* Signaux à montrer à un médecin (EF-CYC-11) : une suggestion douce, sans diagnostic ni alarme. */

internal const val TITRE_SIGNAUX = "À montrer à un médecin"

internal val AIDE_SIGNAUX = listOf("Ce sont des repères, pas un diagnostic. Tu choisis d'en parler ou non.")

internal fun libelle(signal: SignalMedical): String = when (signal) {
    SignalMedical.CyclesIrreguliers -> "Cycles très irréguliers"
    SignalMedical.ReglesLonguesOuAbondantes -> "Règles longues ou très abondantes"
    SignalMedical.DouleursQuiAugmentent -> "Douleurs de règles qui augmentent"
    SignalMedical.HumeurDifficileFinDeCycle -> "Humeur très difficile avant les règles"
    SignalMedical.RetardDeRegles -> "Règles en retard de plus d'une semaine"
}

internal fun aide(signal: SignalMedical): String = when (signal) {
    SignalMedical.CyclesIrreguliers ->
        "Tes derniers cycles sont très courts, très longs ou très variables. Un médecin ou une sage-femme peut en chercher la raison."
    SignalMedical.ReglesLonguesOuAbondantes ->
        "Plus de 8 jours de règles, ou un flux très abondant ou avec caillots plusieurs fois. Ça mérite un avis médical."
    SignalMedical.DouleursQuiAugmentent ->
        "Une douleur chaque mois, plus forte, peu calmée par un antidouleur, ce n'est pas normal. On peut te soulager."
    SignalMedical.HumeurDifficileFinDeCycle ->
        "Une grosse baisse de moral chaque fin de cycle, qui gêne ton quotidien. Ça se soigne : parles-en à un médecin."
    SignalMedical.RetardDeRegles -> "Un test de grossesse ou un avis médical peut lever le doute."
}

/**
 * Carte des signaux, fond lavande, sans rouge ni icône d'alerte. Une ligne courte par signal, avec
 * son « ? ». « Masquer » la cache jusqu'à ce que la liste change.
 */
@Composable
internal fun CarteSignaux(
    signaux: List<SignalMedical>,
    onMasquer: () -> Unit,
    modifier: Modifier = Modifier,
    onPreparer: () -> Unit = {},
) {
    CocoCarteDouce(
        titre = TITRE_SIGNAUX,
        icone = CocoIcons.Stethoscope,
        modifier = modifier,
        aide = { CocoAide(TITRE_SIGNAUX, AIDE_SIGNAUX) },
    ) {
        signaux.forEach { signal ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = Dimens.MinTouchTarget),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(libelle(signal), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                CocoAide(libelle(signal), listOf(aide(signal)))
            }
        }
        // Export pour le médecin (EF-CYC-13).
        CocoButton(
            texte = "Préparer le rendez-vous",
            onClick = onPreparer,
            style = CocoButtonStyle.Contour,
            icone = CocoIcons.Partager,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Dimens.Space1),
        )
        CocoButton(
            texte = "Masquer",
            onClick = onMasquer,
            style = CocoButtonStyle.Texte,
            modifier = Modifier.padding(top = Dimens.Space1),
        )
    }
}

@CocoPreviews
@Composable
private fun CarteSignauxPreview() {
    CocooningTheme {
        Column(Modifier.padding(Dimens.Space5), verticalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
            CarteSignaux(SignalMedical.entries, onMasquer = {}, modifier = Modifier.fillMaxWidth())
        }
    }
}
