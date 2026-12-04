package fr.agdc.cocooning.feature.cycle

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.agdc.cocooning.core.cycle.domaine.ReglagesQuestionnaire
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoAide
import fr.agdc.cocooning.designsystem.components.CocoBoutonHeure
import fr.agdc.cocooning.designsystem.components.CocoLigneInterrupteur
import fr.agdc.cocooning.designsystem.components.LoadingState

@Composable
fun ReglagesQuestionnaireRoute(
    viewModel: ReglagesQuestionnaireViewModel,
    onRetour: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    val reglages by viewModel.reglages.collectAsStateWithLifecycle()
    val erreur by viewModel.erreur.collectAsStateWithLifecycle()
    val modifierReglages = avecPermissionDuRappel(reglages, viewModel::modifier)
    EcranReglagesQuestionnaire(
        reglages = reglages,
        erreur = erreur,
        onModifier = modifierReglages,
        onRetour = onRetour,
        modifier = modifier,
        margeBas = margeBas,
    )
}

/** Modifie les réglages, en demandant les notifications quand le rappel s'allume (Android 13 et plus). */
@Composable
private fun avecPermissionDuRappel(
    reglages: ReglagesQuestionnaire?,
    modifier: ((ReglagesQuestionnaire) -> ReglagesQuestionnaire) -> Unit,
): ((ReglagesQuestionnaire) -> ReglagesQuestionnaire) -> Unit {
    val context = LocalContext.current
    val demande = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    return { changement ->
        modifier(changement)
        val nouveaux = reglages?.let(changement)
        if (nouveaux?.rappel == true && reglages?.rappel == false && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            demande.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

/**
 * Le rappel du questionnaire et son heure, tels que Réglages > Notifications les montre
 * (EF-NTF-04) : le même réglage que dans l'onglet Cycle, jamais une copie.
 */
@Composable
fun RappelPointDuJourRoute(viewModel: ReglagesQuestionnaireViewModel, modifier: Modifier = Modifier) {
    val reglages by viewModel.reglages.collectAsStateWithLifecycle()
    val modifierReglages = avecPermissionDuRappel(reglages, viewModel::modifier)
    reglages?.let { RappelPointDuJour(it, modifierReglages, libelle = "Point du jour", modifier = modifier) }
}

@Composable
fun RappelPointDuJour(
    reglages: ReglagesQuestionnaire,
    onModifier: ((ReglagesQuestionnaire) -> ReglagesQuestionnaire) -> Unit,
    libelle: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
        CocoLigneInterrupteur(libelle = libelle, actif = reglages.rappel, onChange = { v -> onModifier { it.copy(rappel = v) } })
        if (reglages.rappel) {
            CocoBoutonHeure(
                nom = "Heure du rappel",
                minutes = reglages.heureRappel,
                onChoisie = { m -> onModifier { it.copy(heureRappel = m) } },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Rappel, pause et signes d'ovulation du questionnaire. Tout est coupé par défaut. */
@Composable
fun EcranReglagesQuestionnaire(
    reglages: ReglagesQuestionnaire?,
    erreur: String?,
    onModifier: ((ReglagesQuestionnaire) -> ReglagesQuestionnaire) -> Unit,
    onRetour: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(margeBas)
            .padding(horizontal = Dimens.Space5, vertical = Dimens.Space6),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space3),
    ) {
        EnTeteCycle(
            titre = "Point du jour",
            onRetour = onRetour,
            descriptionRetour = "Revenir",
            aide = { CocoAide("Point du jour", AIDE_REGLAGES_QUESTIONNAIRE) },
        )
        if (reglages == null) {
            LoadingState()
            return@Column
        }
        RappelPointDuJour(reglages, onModifier, libelle = "Rappel")
        CocoLigneInterrupteur(libelle = "Pause", actif = reglages.enPause, onChange = { v -> onModifier { it.copy(enPause = v) } })
        CocoLigneInterrupteur(
            libelle = "Signes d'ovulation",
            actif = reglages.signesOvulation,
            onChange = { v -> onModifier { it.copy(signesOvulation = v) } },
        )
        erreur?.let { TexteSousChamp(it, erreur = true) }
    }
}

@CocoPreviews
@Composable
private fun EcranReglagesQuestionnairePreview() {
    CocooningTheme {
        EcranReglagesQuestionnaire(
            reglages = ReglagesQuestionnaire(rappel = true, signesOvulation = true),
            erreur = null,
            onModifier = {},
            onRetour = {},
        )
    }
}
