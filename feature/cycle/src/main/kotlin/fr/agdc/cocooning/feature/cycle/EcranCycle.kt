package fr.agdc.cocooning.feature.cycle

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.agdc.cocooning.core.cycle.domaine.Bilan
import fr.agdc.cocooning.core.cycle.domaine.CalculateurCycle
import fr.agdc.cocooning.core.cycle.domaine.CycleSaisi
import fr.agdc.cocooning.core.cycle.domaine.EtatCycle
import fr.agdc.cocooning.core.cycle.domaine.ModePause
import fr.agdc.cocooning.core.cycle.domaine.ProjetBebe
import fr.agdc.cocooning.core.cycle.domaine.ParametresCycle
import fr.agdc.cocooning.core.cycle.domaine.Phase
import fr.agdc.cocooning.core.cycle.export.FichiersExport
import fr.agdc.cocooning.designsystem.components.GrilleTuiles
import fr.agdc.cocooning.designsystem.components.PastilleEmoji
import fr.agdc.cocooning.designsystem.components.RangeePastilles
import fr.agdc.cocooning.designsystem.components.Tuile
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.Aide3114
import fr.agdc.cocooning.designsystem.components.CarteAide3114
import fr.agdc.cocooning.designsystem.components.CocoAide
import fr.agdc.cocooning.designsystem.components.CocoCard
import fr.agdc.cocooning.designsystem.components.CocoIconButton
import fr.agdc.cocooning.designsystem.components.ErrorState
import fr.agdc.cocooning.designsystem.components.CycleRing
import fr.agdc.cocooning.designsystem.components.LegendePhases
import fr.agdc.cocooning.designsystem.components.LoadingState
import fr.agdc.cocooning.designsystem.components.SegmentCycle
import fr.agdc.cocooning.designsystem.components.PhaseCycle
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** Où mènent les actions de l'onglet Cycle. L'application les relie à sa pile de navigation. */
data class ActionsCycle(
    val onCorriger: (cycleId: Long) -> Unit = {},
    val onAjouter: () -> Unit = {},
    val onReglages: () -> Unit = {},
    val onPartage: () -> Unit = {},
    val onQuestionnaire: () -> Unit = {},
    val onCalendrier: () -> Unit = {},
    val onGraphiques: () -> Unit = {},
    /** « 🗂️ Historique » : règles passées à corriger et règles oubliées, vers [HistoriqueCycleCle]. */
    val onHistorique: () -> Unit = {},
    /** « Masquer » sur la carte des signaux à montrer à un médecin (EF-CYC-11). */
    val onMasquerSignaux: () -> Unit = {},
    /** « Pour le médecin » : export PDF ou CSV (EF-CYC-13), vers [ExportCycleCle]. */
    val onExport: () -> Unit = {},
    /** Pause du suivi (EF-CYC-14) ; nul pour reprendre. */
    val onPause: (ModePause?) -> Unit = {},
    /** Mode « projet bébé » (EF-CYC-15). */
    val onProjetBebe: (Boolean) -> Unit = {},
)

/**
 * Onglet Cycle branché à ses ViewModel. Tant que madame n'a pas fait la saisie du premier
 * lancement (EF-CYC-02), l'onglet la propose à la place de l'historique.
 *
 * @param margeBas marge basse fournie par la coquille (le bouton S.O.S n'est que sur l'accueil).
 */
@Composable
fun CycleRoute(
    viewModel: CycleViewModel,
    configuration: @Composable () -> ConfigurationViewModel,
    actions: ActionsCycle,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    // Exports pour le médecin de plus d'une heure : effacés à chaque ouverture de l'onglet (EF-CYC-13).
    val contexte = LocalContext.current
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { FichiersExport.nettoyer(FichiersExport.dossier(contexte)) }
    }
    if (etat is CycleUiState.PremiereSaisie) {
        ConfigurationRoute(viewModel = configuration(), onTermine = {}, modifier = modifier, margeBas = margeBas)
    } else {
        EcranCycle(
            etat = etat,
            actions = actions.copy(onMasquerSignaux = viewModel::masquerSignaux, onPause = viewModel::changerPause, onProjetBebe = viewModel::projetBebe),
            modifier = modifier,
            margeBas = margeBas,
        )
    }
}

/** Onglet Cycle sans état : tout ce qu'il affiche vient de [etat]. */
@Composable
fun EcranCycle(
    etat: CycleUiState,
    actions: ActionsCycle,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    when (etat) {
        CycleUiState.Chargement, CycleUiState.PremiereSaisie -> LoadingState(modifier.padding(Dimens.Space5))
        is CycleUiState.Erreur -> ErrorState(message = etat.message, modifier = modifier.padding(Dimens.Space5))
        is CycleUiState.Pret -> ContenuCycle(etat, actions, modifier, margeBas)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ContenuCycle(etat: CycleUiState.Pret, actions: ActionsCycle, modifier: Modifier, margeBas: PaddingValues) {
    val aujourdhui = etat.aujourdhui
    var aide3114 by rememberSaveable { mutableStateOf(false) }
    var feuillePause by rememberSaveable { mutableStateOf(false) }
    var feuilleSignaux by rememberSaveable { mutableStateOf(false) }
    if (feuillePause) {
        FeuillePause(
            projetBebe = etat.parametres.projetBebe,
            onProjetBebe = actions.onProjetBebe,
            onChoisir = {
                feuillePause = false
                actions.onPause(it)
            },
            onFermer = { feuillePause = false },
        )
    }
    if (feuilleSignaux && etat.signaux.isNotEmpty()) {
        ModalBottomSheet(onDismissRequest = { feuilleSignaux = false }) {
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Dimens.Space5)
                    .padding(bottom = Dimens.Space6),
            ) {
                CarteSignaux(
                    etat.signaux,
                    onMasquer = {
                        feuilleSignaux = false
                        actions.onMasquerSignaux()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    onPreparer = {
                        feuilleSignaux = false
                        actions.onExport()
                    },
                )
            }
        }
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(margeBas)
            .padding(horizontal = Dimens.Space5, vertical = Dimens.Space6),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space4),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        EnTeteCycle(
            titre = "Mon cycle",
            aide = {
                CocoIconButton(icone = CocoIcons.Partager, contentDescription = TITRE_EXPORT, onClick = actions.onExport)
                CocoAide(
                    "Mon cycle",
                    aideCycle(etat.parametres.contraception),
                    lien = Aide3114.LIEN_AIDE,
                    onLien = { aide3114 = true },
                )
            },
        )

        // Accès permanent au 3114 depuis l'aide (section 5.5), fermable.
        if (aide3114) CarteAide3114(onFermer = { aide3114 = false }, modifier = Modifier.fillMaxWidth())

        when (val cycle = etat.etat) {
            EtatCycle.SansDonnees -> CarteSansDonnees()
            is EtatCycle.EnPause -> CartePause(cycle.pause, onReprendre = { actions.onPause(null) })
            is EtatCycle.Suivi -> {
                CycleRing(
                    segments = cycle.segments.map { SegmentCycle(it.phase.versDesign(), it.premierJour, it.dernierJour) },
                    jour = cycle.jour,
                    modifier = Modifier.fillMaxWidth(),
                )
                LegendePhases(actuelle = cycle.phase.versDesign(), modifier = Modifier.fillMaxWidth())
                // Prochaines règles et durées : touchables vers « Mes durées ».
                RangeePastilles {
                    PastilleEmoji("🩸", pastilleRegles(cycle, aujourdhui), lecture = texteEtat(cycle, aujourdhui), onClick = actions.onReglages)
                    PastilleEmoji(
                        "🔁",
                        joursCourts(etat.bilan.dureeCycle),
                        lecture = "Cycle : ${texteMoyenneCycle(etat.bilan.dureeCycle)}. Changer mes durées",
                        onClick = actions.onReglages,
                    )
                    PastilleEmoji(
                        "💧",
                        joursCourts(etat.bilan.dureeRegles),
                        lecture = "Règles : ${texteMoyenneRegles(etat.bilan.dureeRegles)}. Changer mes durées",
                        onClick = actions.onReglages,
                    )
                }
            }
        }

        val ovulation = etat.ovulationSignes?.takeIf { etat.etat is EtatCycle.Suivi }
        val projetBebe = if (etat.parametres.projetBebe) ProjetBebe.jours(etat.etat, aujourdhui) else null
        if (ovulation != null || projetBebe != null || etat.signaux.isNotEmpty()) {
            RangeePastilles {
                ovulation?.let {
                    PastilleEmoji("☀️", "ovulation ~ ${dateCourte(it.date)}", lecture = texteOvulation(it, aujourdhui))
                }
                projetBebe?.let {
                    PastilleEmoji("👶", fenetreCourte(it), lecture = textesProjetBebe(it, aujourdhui).joinToString(". "))
                }
                if (etat.signaux.isNotEmpty()) {
                    PastilleEmoji(
                        "🩺",
                        "${etat.signaux.size} à voir",
                        lecture = "$TITRE_SIGNAUX : ${etat.signaux.joinToString(", ") { libelle(it) }}. Ouvrir",
                        onClick = { feuilleSignaux = true },
                    )
                }
            }
        }

        // Questionnaire du jour (EF-CYC-06) et le reste de l'onglet : une tuile, un ou deux mots.
        val etatJour = when {
            etat.jourNote?.remplie == true -> "Noté"
            etat.jourNote?.passee == true -> "Passé"
            etat.reglagesQuestionnaire.enPause -> "En pause"
            else -> "À remplir"
        }
        val tuiles = buildList {
            add(Tuile(CocoIcons.Coche, "Mon jour", actions.onQuestionnaire, etat = etatJour, lecture = "Point du jour, $etatJour"))
            add(Tuile(CocoIcons.Agenda, "Agenda", actions.onCalendrier, lecture = "Calendrier du cycle"))
            add(Tuile(CocoIcons.Graphique, "Courbes", actions.onGraphiques, lecture = "Graphiques"))
            add(Tuile(CocoIcons.Liste, "Historique", actions.onHistorique, lecture = "Historique : mes règles passées"))
            add(Tuile(CocoIcons.Cadenas, "Partage", actions.onPartage, lecture = "Partage avec ton partenaire"))
            if (etat.etat !is EtatCycle.EnPause) {
                add(Tuile(CocoIcons.Pause, "Pause", { feuillePause = true }, lecture = "Pause et projet bébé"))
            }
        }
        GrilleTuiles(tuiles)
    }
}

/** Aucune règle saisie : un emoji et trois mots. */
@Composable
private fun CarteSansDonnees() {
    CocoCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clearAndSetSemantics { contentDescription = "Aucunes règles saisies" },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("🩸", style = MaterialTheme.typography.displaySmall)
            Text("Pas encore de règles", style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** Phrase de la carte de phase. Toute prévision est dite estimée. */
internal fun texteEtat(cycle: EtatCycle.Suivi, aujourdhui: LocalDate): String = when {
    cycle.reglesEnCours -> "Règles en cours depuis ${jours(cycle.jour)}"
    cycle.joursDeRetard > 0 ->
        "Règles attendues ${fourchette(cycle.prochainesRegles, aujourdhui)}, pas encore indiquées"
    cycle.finOubliee -> "Fin des règles non indiquée. Prochaines estimées ${fourchette(cycle.prochainesRegles, aujourdhui)}"
    else -> "Prochaines règles estimées ${fourchette(cycle.prochainesRegles, aujourdhui)}"
}

internal fun Phase.versDesign(): PhaseCycle = when (this) {
    Phase.Menstruelle -> PhaseCycle.Menstruelle
    Phase.Folliculaire -> PhaseCycle.Folliculaire
    Phase.Ovulatoire -> PhaseCycle.Ovulatoire
    Phase.Luteale -> PhaseCycle.Luteale
}

@CocoPreviews
@Composable
private fun EcranCyclePreview() {
    val aujourdhui = LocalDate.of(2026, 11, 27)
    val historique = listOf(
        CycleSaisi(1, LocalDate.of(2026, 8, 30), LocalDate.of(2026, 9, 3)),
        CycleSaisi(2, LocalDate.of(2026, 9, 28), LocalDate.of(2026, 10, 2)),
        CycleSaisi(3, LocalDate.of(2026, 10, 27), LocalDate.of(2026, 10, 31)),
        CycleSaisi(4, LocalDate.of(2026, 11, 25)),
    )
    val parametres = ParametresCycle()
    CocooningTheme {
        EcranCycle(
            etat = CycleUiState.Pret(
                aujourdhui = aujourdhui,
                etat = CalculateurCycle.etat(historique, parametres, aujourdhui),
                bilan = Bilan.calculer(historique, parametres, aujourdhui),
                parametres = parametres,
            ),
            actions = ActionsCycle(),
        )
    }
}
