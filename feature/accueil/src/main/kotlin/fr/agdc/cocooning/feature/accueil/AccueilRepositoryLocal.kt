package fr.agdc.cocooning.feature.accueil

import fr.agdc.cocooning.core.cycle.domaine.CalculateurCycle
import fr.agdc.cocooning.core.cycle.domaine.EtatCycle
import fr.agdc.cocooning.core.cycle.domaine.ModePause
import fr.agdc.cocooning.core.cycle.domaine.OperationCycle
import fr.agdc.cocooning.core.cycle.domaine.Phase
import fr.agdc.cocooning.core.cycle.donnees.CycleRepository
import fr.agdc.cocooning.core.cycle.donnees.ResultatSaisie
import fr.agdc.cocooning.core.cycle.donnees.joursCalendrier
import fr.agdc.cocooning.designsystem.components.PhaseCycle
import fr.agdc.cocooning.designsystem.components.SegmentCycle
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import java.time.Clock
import java.time.LocalDate

/**
 * Accueil avec le vrai cycle de madame, lu dans [cycles] et recalculé chaque jour, et les
 * vraies notes épinglées quand [notesEpinglees] est fourni.
 * Les autres blocs viennent de [contenuFictif] tant que leurs modules n'existent pas.
 *
 * @param jours date du jour, réémise à minuit pour faire avancer le jour J.
 */
class AccueilRepositoryLocal(
    private val fournirCycles: () -> CycleRepository,
    private val horloge: Clock = Clock.systemDefaultZone(),
    private val jours: Flow<LocalDate> = joursCalendrier(horloge),
    private val contenuFictif: (LocalDate) -> DonneesAccueil = ::contenuFictifAccueil,
    private val notesEpinglees: Flow<List<ApercuNote>>? = null,
    /** Prénoms et suivi du cycle selon le profil ; nul : prénoms fictifs et cycle suivi. */
    private val profil: Flow<ProfilAccueil>? = null,
    /** Vrais messages non lus : remplacent le message fictif (son texte n'est pas montré). */
    private val nonLus: Flow<Int>? = null,
    /** Faux tant que le calendrier n'existe pas : pas d'évènement fictif sur l'accueil. */
    private val avecCalendrier: Boolean = true,
    /** Vrai prochain évènement du calendrier ; nul quand rien n'est prévu, et la carte disparaît. */
    private val prochainEvenement: Flow<ApercuEvenement?>? = null,
) : AccueilRepository {

    constructor(
        cycles: CycleRepository,
        horloge: Clock = Clock.systemDefaultZone(),
        jours: Flow<LocalDate> = joursCalendrier(horloge),
        contenuFictif: (LocalDate) -> DonneesAccueil = ::contenuFictifAccueil,
        notesEpinglees: Flow<List<ApercuNote>>? = null,
    ) : this({ cycles }, horloge, jours, contenuFictif, notesEpinglees)

    private val cycles: CycleRepository by lazy(fournirCycles)

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun donnees(): Flow<DonneesAccueil> {
        val profils = profil ?: flowOf(null)
        val base = profils.flatMapLatest { p ->
            if (p != null && !p.suitSonCycle) {
                // Un homme ne suit pas de cycle : la base n'est pas ouverte (EF-ONB-07). Il voit
                // seulement ce que sa partenaire partage (EF-CYC-12).
                jours.map { aujourdhui -> contenuFictif(aujourdhui).avec(p).copy(cycle = p.partage) }
            } else {
                combine(jours, cycles.historique(), cycles.parametres()) { aujourdhui, historique, parametres ->
                    contenuFictif(aujourdhui).avec(p).copy(
                        cycle = CalculateurCycle.etat(historique, parametres, aujourdhui).versResume(),
                    )
                }
            }
        }
        val sansFictif = when {
            !avecCalendrier -> base.map { it.copy(prochainEvenement = null) }
            prochainEvenement != null ->
                combine(base, prochainEvenement.onStart { emit(null) }) { donnees, evenement -> donnees.copy(prochainEvenement = evenement) }
            else -> base
        }
        val avecNotes = notesEpinglees?.let { notes ->
            combine(sansFictif, notes) { donnees, epinglees -> donnees.copy(notesEpinglees = epinglees) }
        } ?: sansFictif
        return nonLus?.let { n ->
            // 0 d'abord : l'accueil n'attend pas l'ouverture de la base des messages.
            combine(avecNotes, n.onStart { emit(0) }) { donnees, nombre -> donnees.copy(dernierMessage = null, nouveauxMessages = nombre) }
        } ?: avecNotes
    }

    private fun DonneesAccueil.avec(p: ProfilAccueil?) =
        if (p == null) this else copy(prenom = p.prenom, prenomPartenaire = p.prenomPartenaire)

    override suspend fun basculerRegles(): ResultatBascule {
        val aujourdhui = LocalDate.now(horloge)
        return when (val resultat = cycles.basculerRegles(aujourdhui)) {
            is ResultatSaisie.Enregistree -> when (val operation = resultat.operation) {
                is OperationCycle.Terminer -> {
                    val debut = cycles.historique().first().firstOrNull { it.id == operation.cycleId }?.debut
                    ResultatBascule.Fin(debut?.let { CalculateurCycle.joursEntreInclus(it, operation.fin) } ?: 1)
                }
                is OperationCycle.Rouvrir -> ResultatBascule.Reprise
                is OperationCycle.Commencer, null -> ResultatBascule.Debut
            }
            is ResultatSaisie.Refusee, is ResultatSaisie.Echec -> ResultatBascule.Echec
        }
    }
}

/** Traduit l'état du domaine pour l'accueil et le design système. */
internal fun EtatCycle.versResume(): ResumeCycle = when (this) {
    EtatCycle.SansDonnees -> ResumeCycle.PremiereSaisie
    is EtatCycle.EnPause -> ResumeCycle.EnPause(grossesse = pause.mode == ModePause.Grossesse)
    is EtatCycle.Suivi -> ResumeCycle.Suivi(
        phase = phase.versDesign(),
        jour = jour,
        segments = segments.map { SegmentCycle(it.phase.versDesign(), it.premierJour, it.dernierJour) },
        prochainesRegles = prochainesRegles,
        reglesEnCours = reglesEnCours,
        finOubliee = finOubliee,
        dureeRegles = dureeRegles,
        joursDeRetard = joursDeRetard,
    )
}

private fun Phase.versDesign(): PhaseCycle = when (this) {
    Phase.Menstruelle -> PhaseCycle.Menstruelle
    Phase.Folliculaire -> PhaseCycle.Folliculaire
    Phase.Ovulatoire -> PhaseCycle.Ovulatoire
    Phase.Luteale -> PhaseCycle.Luteale
}
