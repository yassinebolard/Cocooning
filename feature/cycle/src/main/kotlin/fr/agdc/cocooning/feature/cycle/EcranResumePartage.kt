package fr.agdc.cocooning.feature.cycle

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.agdc.cocooning.core.profil.AlertesCycle
import fr.agdc.cocooning.core.profil.ConseilsCycle
import fr.agdc.cocooning.core.profil.PhasePartagee
import fr.agdc.cocooning.core.profil.ResumeCycle
import fr.agdc.cocooning.designsystem.components.PastilleEmoji
import fr.agdc.cocooning.designsystem.components.RangeePastilles
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoCard
import fr.agdc.cocooning.designsystem.components.CocoFilterChip
import fr.agdc.cocooning.designsystem.components.CocoLigneInterrupteur
import fr.agdc.cocooning.designsystem.components.LoadingState
import fr.agdc.cocooning.designsystem.components.CocoAide
import fr.agdc.cocooning.designsystem.components.CycleRingPhase
import fr.agdc.cocooning.designsystem.components.PhaseCycle
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import java.time.LocalDate

/**
 * Onglet Cycle d'un homme (EF-ONB-07) : le résumé que chaque partenaire lui partage (EF-CYC-12),
 * jamais de saisie, et ses propres réglages de notification (EF-NTF-01 et 03).
 */
@Composable
fun ResumePartageRoute(viewModel: ResumesRecusViewModel, modifier: Modifier = Modifier, margeBas: PaddingValues = PaddingValues()) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    val ui = etat
    if (ui == null) {
        LoadingState(modifier.padding(Dimens.Space5))
    } else {
        EcranResumesRecus(
            etat = ui,
            onPrevenirPhase = viewModel::prevenirPhase,
            onDelai = viewModel::delaiAvantRegles,
            modifier = modifier,
            margeBas = margeBas,
        )
    }
}

@Composable
fun EcranResumesRecus(
    etat: ResumesRecusUi,
    onPrevenirPhase: (Boolean) -> Unit,
    onDelai: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    // Une seule partenaire, le cas courant : son prénom en titre, la carte sans le répéter.
    val seule = etat.resumes.singleOrNull()
    val titre = seule?.prenom ?: "Cycle"
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(margeBas)
            .padding(horizontal = Dimens.Space5, vertical = Dimens.Space6),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space4),
    ) {
        EnTeteCycle(
            titre = titre,
            aide = { CocoAide(titre, aideResumes(etat.resumes.map { it.prenom })) },
        )
        etat.resumes.forEach { CarteResume(it.prenom, it.resume, etat.aujourdhui, afficherPrenom = seule == null) }

        CocoCard(titre = "Notifications", icone = CocoIcons.Cloche, modifier = Modifier.fillMaxWidth()) {
            ReglagesAlertesCycleContenu(
                alertes = etat.alertes,
                onPrevenirPhase = onPrevenirPhase,
                onDelai = onDelai,
                avecNote = false,
            )
        }
    }
}

/** Ce qui est derrière le « ? » de la vue partenaire. */
internal fun aideResumes(prenoms: List<String>): List<String> {
    val choix = prenoms.singleOrNull()?.let { "$it choisit ce que tu vois, donnée par donnée." }
        ?: "Chaque personne choisit ce qu'elle te partage, donnée par donnée."
    return listOf(
        choix,
        NOTE_ALERTES_CYCLE,
        "Les dates sont des estimations.",
    )
}

internal const val NOTE_ALERTES_CYCLE =
    "Les notifications ne portent que sur ce qui t'est partagé. Sur l'écran verrouillé, elles restent discrètes."

/**
 * Ce que le partenaire veut recevoir du cycle partagé (EF-NTF-01 et 03), sans titre ni
 * défilement : réutilisé par l'assistant de configuration et Réglages > Notifications.
 *
 * @param avecNote la phrase sur la discrétion, sous les choix ; sinon elle est dans l'aide de l'écran.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReglagesAlertesCycleContenu(
    alertes: AlertesCycle,
    onPrevenirPhase: (Boolean) -> Unit,
    onDelai: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    avecNote: Boolean = true,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
        LigneInterrupteur(
            libelle = "🔔 Changement de phase",
            actif = alertes.changementPhase,
            onChange = onPrevenirPhase,
        )
        Text(
            "🩸 Avant les règles",
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.semantics { heading() },
        )
        val delai = alertes.joursAvantRegles
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Dimens.Space2),
            verticalArrangement = Arrangement.spacedBy(Dimens.Space1),
        ) {
            CocoFilterChip(libelle = "Non", choisi = delai == null, onClick = { onDelai(null) })
            AlertesCycle.DELAIS.forEach { jours ->
                CocoFilterChip(
                    libelle = if (jours == 1) "La veille" else "$jours jours avant",
                    choisi = delai == jours,
                    onClick = { onDelai(jours) },
                )
            }
        }
        if (avecNote) TexteSousChamp(NOTE_ALERTES_CYCLE)
    }
}

/** Conseil de phase en une ligne : emoji et quelques mots. La phrase entière reste pour TalkBack. */
internal fun conseilCourt(phase: PhasePartagee): Pair<String, String> = when (phase) {
    PhasePartagee.Menstruelle -> "🫖" to "Bouillotte, thé, dîner"
    PhasePartagee.Folliculaire -> "⚡" to "Énergie en hausse : une sortie ?"
    PhasePartagee.Ovulatoire -> "☀️" to "Ovulation estimée"
    PhasePartagee.Luteale -> "🤗" to "Écoute et petites attentions"
}

/**
 * Ce que le partenaire voit d'une partenaire : anneau de la phase (sans jour, il n'est pas
 * partagé), conseil en une ligne, pastilles. La même carte sert d'aperçu chez celle qui partage.
 *
 * @param afficherPrenom le prénom en tête de carte, quand il n'est pas déjà le titre de l'écran.
 */
@Composable
internal fun CarteResume(
    prenom: String,
    resume: ResumeCycle?,
    aujourdhui: LocalDate,
    modifier: Modifier = Modifier,
    afficherPrenom: Boolean = true,
) {
    val phase = resume?.phase
    CocoCard(titre = if (afficherPrenom) prenom else null, modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.Space3),
        ) {
            when {
                // Jamais partagé ou partage coupé : le même texte neutre, sans dire qu'elle a coupé.
                resume == null -> EtatCourt("🔒", "Rien de partagé", "$prenom n'a rien partagé de son cycle pour l'instant.")
                resume.vide -> EtatCourt("⏳", "Pas encore de données", "Pas encore de données.")
                else -> {
                    if (phase != null) {
                        val nom = ConseilsCycle.nom(phase)
                        CycleRingPhase(
                            phase = phase.versDesign(),
                            lecture = "$prenom, $nom",
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (resume.conseil) {
                            val (emoji, texte) = conseilCourt(phase)
                            PastilleEmoji(emoji, texte, lecture = ConseilsCycle.conseil(phase, prenom))
                        }
                    }
                    PastillesResume(resume, aujourdhui)
                }
            }
        }
    }
}

@Composable
private fun EtatCourt(emoji: String, texte: String, lecture: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clearAndSetSemantics { contentDescription = lecture },
    ) {
        Text(emoji, style = MaterialTheme.typography.displaySmall)
        Text(texte, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    }
}

/** Prochaines règles, agenda et fertilité, en pastilles courtes. */
@Composable
private fun PastillesResume(resume: ResumeCycle, aujourdhui: LocalDate) {
    val regles = texteRegles(resume, aujourdhui)
    val agenda = texteAgenda(resume)
    val fertilite = textesFertilite(resume, aujourdhui)
    if (regles == null && agenda == null && fertilite.isEmpty()) return
    RangeePastilles {
        if (regles != null) {
            val court = when {
                resume.reglesImminentes -> "d'un jour à l'autre"
                else -> resume.fourchette?.let { "dans ${dansJours(it, aujourdhui)}" }
            }
            if (court != null) PastilleEmoji("🩸", court, lecture = regles)
        }
        if (agenda != null) PastilleEmoji("📅", "dans l'agenda", lecture = agenda)
        resume.fenetreFertile?.let { fenetre ->
            PastilleEmoji(
                "👶",
                "${dateCourte(fenetre.start)} au ${dateCourte(fenetre.endInclusive)}",
                lecture = fertilite.joinToString(" "),
            )
        }
    }
}

/** Jamais un nombre de jours de retard : passée la fourchette, « d'un jour à l'autre ». */
internal fun texteRegles(resume: ResumeCycle, aujourdhui: LocalDate): String? = when {
    resume.reglesImminentes -> "Règles attendues d'un jour à l'autre."
    resume.fourchette != null -> "Prochaines règles estimées ${fourchette(resume.fourchette!!, aujourdhui)}."
    else -> null
}

/** Règles prévues partagées pour l'agenda (EF-CAL-06) : où les trouver, sans les redire. */
internal fun texteAgenda(resume: ResumeCycle): String? =
    if (resume.reglesPrevues.isEmpty()) null else "Règles prévues dans ton calendrier, notées « Cycle »."

/** Projet bébé (EF-CYC-15) : fenêtre fertile et jours favorables, toujours dits estimés. */
internal fun textesFertilite(resume: ResumeCycle, aujourdhui: LocalDate): List<String> = buildList {
    resume.fenetreFertile?.let { add("Fenêtre fertile estimée ${fourchette(it, aujourdhui)}.") }
    resume.joursFavorables?.let { add("Jours les plus favorables ${fourchette(it, aujourdhui)}.") }
}

internal fun PhasePartagee.versDesign(): PhaseCycle = when (this) {
    PhasePartagee.Menstruelle -> PhaseCycle.Menstruelle
    PhasePartagee.Folliculaire -> PhaseCycle.Folliculaire
    PhasePartagee.Ovulatoire -> PhaseCycle.Ovulatoire
    PhasePartagee.Luteale -> PhaseCycle.Luteale
}

/** Ligne interrupteur du design système, sous son ancien nom dans ce module. */
@Composable
internal fun LigneInterrupteur(
    libelle: String,
    actif: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    detail: String? = null,
    enabled: Boolean = true,
) = CocoLigneInterrupteur(libelle, actif, onChange, modifier, detail, enabled)

@CocoPreviews
@Composable
private fun ResumesRecusPreview() {
    val aujourdhui = LocalDate.of(2026, 11, 29)
    CocooningTheme {
        EcranResumesRecus(
            etat = ResumesRecusUi(
                aujourdhui = aujourdhui,
                resumes = listOf(
                    ResumeRecu(
                        "Alex",
                        ResumeCycle(
                            phase = PhasePartagee.Luteale,
                            conseil = true,
                            reglesDu = aujourdhui.plusDays(3).toEpochDay(),
                            reglesAu = aujourdhui.plusDays(6).toEpochDay(),
                        ),
                    ),
                ),
                alertes = AlertesCycle(),
            ),
            onPrevenirPhase = {},
            onDelai = {},
        )
    }
}

@CocoPreviews
@Composable
private fun RienPartagePreview() {
    CocooningTheme {
        EcranResumesRecus(
            etat = ResumesRecusUi(LocalDate.of(2026, 11, 29), listOf(ResumeRecu("Alex", null)), AlertesCycle()),
            onPrevenirPhase = {},
            onDelai = {},
        )
    }
}
