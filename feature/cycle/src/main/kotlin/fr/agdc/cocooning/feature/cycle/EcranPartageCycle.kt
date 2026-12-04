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
import fr.agdc.cocooning.core.profil.ConseilsCycle
import fr.agdc.cocooning.core.profil.PhasePartagee
import fr.agdc.cocooning.core.profil.ReglagesPartageCycle
import fr.agdc.cocooning.core.profil.ResumeCycle
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoAide
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.CocoButtonStyle
import fr.agdc.cocooning.designsystem.components.CocoCard
import fr.agdc.cocooning.designsystem.components.LoadingState
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import java.time.LocalDate

/** Ce que les réglages du partage font, relié au ViewModel par [PartageCycleRoute]. */
data class ActionsPartageCycle(
    val onPhase: (Boolean) -> Unit = {},
    val onOvulation: (Boolean) -> Unit = {},
    val onRegles: (Boolean) -> Unit = {},
    val onFertilite: (Boolean) -> Unit = {},
    val onReglesAgenda: (Boolean) -> Unit = {},
    val onConseil: (PhasePartagee, Boolean) -> Unit = { _, _ -> },
    val onToutCouper: () -> Unit = {},
    val onRetour: () -> Unit = {},
)

@Composable
fun PartageCycleRoute(viewModel: PartageCycleViewModel, onRetour: () -> Unit, modifier: Modifier = Modifier, margeBas: PaddingValues = PaddingValues()) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    val ui = etat
    if (ui == null) {
        LoadingState(modifier.padding(Dimens.Space5))
    } else {
        EcranPartageCycle(
            etat = ui,
            actions = ActionsPartageCycle(
                onPhase = viewModel::partagerPhase,
                onOvulation = viewModel::partagerOvulation,
                onRegles = viewModel::partagerRegles,
                onFertilite = viewModel::partagerFertilite,
                onReglesAgenda = viewModel::partagerReglesAgenda,
                onConseil = viewModel::conseil,
                onToutCouper = viewModel::toutCouper,
                onRetour = onRetour,
            ),
            modifier = modifier,
            margeBas = margeBas,
        )
    }
}

/**
 * Réglages du partage chez madame (EF-CYC-12) : donnée par donnée, chaque conseil relu et coupable
 * (section 5.3), et l'aperçu exact de ce que voit son partenaire. Tout est coupé par défaut.
 */
@Composable
fun EcranPartageCycle(
    etat: PartageCycleUi,
    actions: ActionsPartageCycle,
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
            titre = "Partage avec ${etat.partenaire ?: "lui"}",
            onRetour = actions.onRetour,
            descriptionRetour = "Revenir à mon cycle",
            aide = {
                CocoAide(
                    "Partage du cycle",
                    listOf(
                        "Tu choisis ce qu'il voit. Ton historique et tes durées ne quittent jamais ton téléphone.",
                        "Les conseils arrivent avec la notification de changement de phase. Coupé, il lit seulement le nom de la phase.",
                        "Si tes règles tardent, il lit seulement « d'un jour à l'autre », jamais un nombre de jours.",
                        "Règles prévues dans son agenda : les jours prévus s'inscrivent dans le calendrier de son téléphone. Coupé, ils en disparaissent.",
                        "Le résumé passe par la messagerie chiffrée de bout en bout : le serveur Cocooning ne peut pas le lire.",
                    ),
                )
            },
        )

        ReglagesPartageCycleContenu(etat = etat, actions = actions)

    }
}

/**
 * Le cœur des réglages du partage (interrupteurs, aperçu, conseils, « Tout couper »), sans en-tête
 * ni défilement : réutilisé tel quel par l'assistant de configuration.
 */
@Composable
fun ReglagesPartageCycleContenu(etat: PartageCycleUi, actions: ActionsPartageCycle, modifier: Modifier = Modifier) {
    val lui = etat.partenaire ?: "ton partenaire"
    val reglages = etat.reglages
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
    TitreSection("Ce que je partage")
    LigneInterrupteur(
        libelle = "Ma phase du jour",
        detail = "Avec un conseil pour lui",
        actif = reglages.phase,
        onChange = actions.onPhase,
    )
    LigneInterrupteur(
        libelle = "Ma période d'ovulation",
        detail = "Coupée : fin de phase folliculaire pour lui",
        actif = reglages.ovulation,
        onChange = actions.onOvulation,
        enabled = reglages.phase,
    )
    LigneInterrupteur(
        libelle = "Mes prochaines règles",
        detail = "Une fourchette de dates",
        actif = reglages.regles,
        onChange = actions.onRegles,
    )
    // Accord à part (EF-CAL-06) : les jours prévus écrits dans son agenda, sous le libellé « Cycle ».
    LigneInterrupteur(
        libelle = "Règles prévues dans son agenda",
        detail = "Notées « Cycle » chez lui",
        actif = reglages.reglesAgenda,
        onChange = actions.onReglesAgenda,
    )
    // Projet bébé (EF-CYC-15) : proposé seulement quand madame l'a activé.
    if (etat.projetBebe) {
        LigneInterrupteur(
            libelle = "Ma fenêtre fertile",
            detail = "Projet bébé : jours favorables",
            actif = reglages.fertilite,
            onChange = actions.onFertilite,
        )
    }

    TitreSection("Ce que $lui voit")
    CarteResume(prenom = etat.prenom, resume = etat.apercu, aujourdhui = etat.aujourdhui)
    if (etat.partenaire == null) {
        TexteSousChamp("Envoyé dès qu'il aura rejoint ton espace")
    }

    if (reglages.phase) {
        TitreSection("Les conseils qu'il reçoit")
        PhasePartagee.entries
            .filter { it != PhasePartagee.Ovulatoire || reglages.ovulation }
            .forEach { phase ->
                LigneInterrupteur(
                    libelle = ConseilsCycle.nom(phase).replaceFirstChar(Char::uppercase),
                    detail = ConseilsCycle.conseil(phase, etat.prenom),
                    actif = phase !in reglages.conseilsCoupes,
                    onChange = { actions.onConseil(phase, it) },
                )
            }
    }

    if (reglages.actif) {
        CocoButton(
            texte = "Tout couper",
            onClick = actions.onToutCouper,
            style = CocoButtonStyle.Contour,
            icone = CocoIcons.Cadenas,
            modifier = Modifier.fillMaxWidth(),
        )
        TexteSousChamp("Efface aussi ce qu'il a déjà reçu")
    }
    }
}

@CocoPreviews
@Composable
private fun PartageCyclePreview() {
    val aujourdhui = LocalDate.of(2026, 11, 29)
    CocooningTheme {
        EcranPartageCycle(
            etat = PartageCycleUi(
                aujourdhui = aujourdhui,
                reglages = ReglagesPartageCycle(phase = true, regles = true),
                partenaire = "Hugo",
                apercu = ResumeCycle(
                    phase = PhasePartagee.Folliculaire,
                    conseil = true,
                    reglesDu = aujourdhui.plusDays(18).toEpochDay(),
                    reglesAu = aujourdhui.plusDays(21).toEpochDay(),
                ),
                prenom = "Myla",
            ),
            actions = ActionsPartageCycle(),
        )
    }
}
