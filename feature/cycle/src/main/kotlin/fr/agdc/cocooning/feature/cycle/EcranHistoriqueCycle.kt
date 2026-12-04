package fr.agdc.cocooning.feature.cycle

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.agdc.cocooning.core.cycle.domaine.Bilan
import fr.agdc.cocooning.core.cycle.domaine.CalculateurCycle
import fr.agdc.cocooning.core.cycle.domaine.CycleSaisi
import fr.agdc.cocooning.core.cycle.domaine.ParametresCycle
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoAide
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.CocoButtonStyle
import fr.agdc.cocooning.designsystem.components.CocoCard
import fr.agdc.cocooning.designsystem.components.ErrorState
import fr.agdc.cocooning.designsystem.components.LoadingState
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import java.time.LocalDate

internal val AIDE_HISTORIQUE = listOf(
    "Touche des règles passées pour corriger leurs dates ou les supprimer.",
    "« Règles oubliées » ajoute des règles que tu n'avais pas notées : tes prévisions se recalculent.",
)

/** « 🗂️ Historique » de l'onglet Cycle, branché au même ViewModel que l'onglet. */
@Composable
fun HistoriqueCycleRoute(
    viewModel: CycleViewModel,
    onCorriger: (cycleId: Long) -> Unit,
    onAjouter: () -> Unit,
    onRetour: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    EcranHistoriqueCycle(etat, onCorriger, onAjouter, onRetour, modifier, margeBas)
}

@Composable
fun EcranHistoriqueCycle(
    etat: CycleUiState,
    onCorriger: (cycleId: Long) -> Unit,
    onAjouter: () -> Unit,
    onRetour: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(margeBas)
            .padding(horizontal = Dimens.Space5, vertical = Dimens.Space6),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space3),
    ) {
        EnTeteCycle(
            titre = "🗂️ Historique",
            onRetour = onRetour,
            descriptionRetour = "Revenir au cycle",
            aide = { CocoAide("Historique", AIDE_HISTORIQUE) },
        )
        when (etat) {
            CycleUiState.Chargement, CycleUiState.PremiereSaisie -> LoadingState()
            is CycleUiState.Erreur -> ErrorState(message = etat.message)
            is CycleUiState.Pret -> {
                CocoButton(
                    texte = "Règles oubliées",
                    onClick = onAjouter,
                    style = CocoButtonStyle.Contour,
                    icone = CocoIcons.Plus,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (etat.bilan.cycles.isEmpty()) {
                    Text("Rien pour l'instant", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
                etat.bilan.cycles.forEach { passe ->
                    CocoCard(
                        titre = "🩸 ${titreCycle(passe, etat.aujourdhui)}",
                        onClick = { onCorriger(passe.cycle.id) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        detailsCycle(passe).forEach { ligne ->
                            Text(ligne, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@CocoPreviews
@Composable
private fun EcranHistoriqueCyclePreview() {
    val aujourdhui = LocalDate.of(2026, 11, 27)
    val historique = listOf(
        CycleSaisi(1, LocalDate.of(2026, 9, 28), LocalDate.of(2026, 10, 2)),
        CycleSaisi(2, LocalDate.of(2026, 10, 27), LocalDate.of(2026, 10, 31)),
        CycleSaisi(3, LocalDate.of(2026, 11, 25)),
    )
    val parametres = ParametresCycle()
    CocooningTheme {
        EcranHistoriqueCycle(
            etat = CycleUiState.Pret(
                aujourdhui = aujourdhui,
                etat = CalculateurCycle.etat(historique, parametres, aujourdhui),
                bilan = Bilan.calculer(historique, parametres, aujourdhui),
                parametres = parametres,
            ),
            onCorriger = {},
            onAjouter = {},
            onRetour = {},
        )
    }
}
