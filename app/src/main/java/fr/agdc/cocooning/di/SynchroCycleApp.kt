package fr.agdc.cocooning.di

import fr.agdc.cocooning.core.cycle.domaine.EtatCycle
import fr.agdc.cocooning.core.cycle.partage.ResumePartage
import fr.agdc.cocooning.core.messagerie.donnees.EvenementRecu
import fr.agdc.cocooning.core.profil.ConseilsCycle
import fr.agdc.cocooning.core.profil.EnvoiCycle
import fr.agdc.cocooning.core.profil.MagasinProfils
import fr.agdc.cocooning.core.profil.PeriodePartagee
import fr.agdc.cocooning.core.profil.PhasePartagee
import fr.agdc.cocooning.core.profil.ResumeCycle
import fr.agdc.cocooning.core.profil.Sexe
import fr.agdc.cocooning.core.profil.recevoirResumeCycle
import fr.agdc.cocooning.protocole.contenu.ContenuClair
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Ce que monsieur doit voir apparaître, ou disparaître, en notification. */
sealed interface NotificationCycle {
    val membre: String

    data class Phase(override val membre: String, val texte: String) : NotificationCycle
    data class AvantRegles(override val membre: String, val texte: String) : NotificationCycle
    data class Effacer(override val membre: String) : NotificationCycle
}

/**
 * Le résumé du cycle entre madame et monsieur (EF-CYC-12, EF-NTF-01 et 03), par la messagerie
 * Signal : le serveur ne voit qu'un message chiffré.
 *
 * Chez madame, le résumé est recalculé à chaque synchro (au moins toutes les 15 minutes) et ne part
 * que s'il a changé, ou vers un téléphone de monsieur qui ne l'a pas encore. Il ne part qu'aux
 * membres de sexe homme. Partage coupé : un effacement part, une fois.
 *
 * Chez monsieur, il est rangé, notifié au changement de phase, et l'alerte avant les règles est
 * vérifiée à chaque synchro. Les deux attendent l'heure d'envoi choisie (EF-NTF-04) : avant elle,
 * rien ne s'affiche ; à partir d'elle, tout part aussitôt ([AlarmeCycle] réveille l'appli à l'heure).
 *
 * @param etatCycle état du cycle de ce téléphone ce jour-là ; appelé seulement chez une femme
 *   qui partage, pour ne jamais ouvrir de base du cycle chez un homme (EF-ONB-07).
 */
class SynchroCycleApp(
    private val envoyer: suspend (membres: Set<String>, ContenuClair.ResumeCycle) -> Set<String>?,
    private val appareilsDe: suspend (membres: Set<String>) -> Set<String>,
    private val magasin: MagasinProfils,
    private val etatCycle: suspend (LocalDate) -> EtatCycle,
    private val horloge: Clock = Clock.systemUTC(),
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val notifier: suspend (NotificationCycle) -> Unit = {},
    /** Mode « projet bébé » de madame (EF-CYC-15) : sans lui, la fenêtre fertile ne part jamais. */
    private val projetBebe: suspend () -> Boolean = { false },
) {
    private val verrouAlertes = Mutex()

    private fun aujourdhui(): LocalDate = LocalDate.now(horloge.withZone(zone()))

    private fun minuteDuJour(): Int = LocalTime.now(horloge.withZone(zone())).let { it.hour * 60 + it.minute }

    /** À appeler après la synchro des messages, une fois le téléphone inscrit. */
    suspend fun synchroniser() {
        when (magasin.lire().moi?.sexe) {
            Sexe.Femme -> envoyerResume()
            Sexe.Homme -> verifierAlertes()
            null -> Unit
        }
    }

    private suspend fun envoyerResume() {
        val etat = magasin.lire()
        val reglages = etat.partageCycle
        val deja = etat.envoiCycle
        // Rien jamais partagé et rien à partager : pas besoin d'ouvrir la base.
        if (!reglages.actif && deja == null) return
        val hommes = etat.autres.filterValues { it.sexe == Sexe.Homme }.keys
        if (hommes.isEmpty()) return
        val resume = if (reglages.actif) ResumePartage.construire(etatCycle(aujourdhui()), reglages, projetBebe(), aujourdhui()) else null
        val appareils = appareilsDe(hommes)
        val manquants = if (deja != null && deja.resume == resume) appareils - deja.appareils else appareils
        if (manquants.isEmpty()) return
        // Partage coupé et jamais rien reçu par ces téléphones : il n'y a rien à effacer.
        if (resume == null && deja?.resume == null) return
        val atteints = envoyer(hommes, resume?.versProtocole() ?: ContenuClair.ResumeCycle(coupe = true)) ?: return
        magasin.modifier {
            // Réglages changés pendant l'envoi : le nouveau résumé repartira à la synchro suivante.
            if (it.partageCycle != reglages) return@modifier it
            val precedents = it.envoiCycle?.takeIf { e -> e.resume == resume }?.appareils.orEmpty()
            it.copy(envoiCycle = EnvoiCycle(resume, precedents + atteints))
        }
    }

    /**
     * Chez monsieur seulement : affiche ce qui attendait l'heure d'envoi. Sans réseau ni base du
     * cycle : appelée aussi par l'alarme de cette heure.
     */
    suspend fun verifierAlertes() = verrouAlertes.withLock { envoyerAlertes() }

    private suspend fun envoyerAlertes() {
        val etat = magasin.lire()
        if (etat.moi?.sexe != Sexe.Homme || minuteDuJour() < etat.notifications.heureCycle) return
        for (membre in etat.phasesEnAttente) {
            val resume = etat.resumesCycle[membre]
            val prenom = etat.autres[membre]?.prenom
            // Alerte coupée pendant l'attente : rien ne part.
            if (etat.alertesCycle.changementPhase && resume != null && prenom != null) {
                ConseilsCycle.notificationPhase(resume, prenom)?.let { notifier(NotificationCycle.Phase(membre, it)) }
            }
            magasin.modifier { it.copy(phasesEnAttente = it.phasesEnAttente - membre) }
        }
        val delai = etat.alertesCycle.joursAvantRegles ?: return
        val jour = aujourdhui()
        for ((membre, resume) in etat.resumesCycle) {
            val debut = resume.reglesDu ?: continue
            if (etat.alertesReglesFaites[membre] == debut || !ConseilsCycle.alerteDue(resume, delai, jour)) continue
            val prenom = etat.autres[membre]?.prenom ?: continue
            val texte = ConseilsCycle.alerteRegles(resume, prenom, jour) ?: continue
            notifier(NotificationCycle.AvantRegles(membre, texte))
            magasin.modifier { it.copy(alertesReglesFaites = it.alertesReglesFaites + (membre to debut)) }
        }
    }

    /** Range un résumé reçu d'une partenaire (chez un homme seulement) et prévient si la phase change. */
    suspend fun recevoir(evenement: EvenementRecu.ResumeCycle): Unit = verrouAlertes.withLock {
        val etat = magasin.lire()
        if (etat.moi?.sexe != Sexe.Homme) return@withLock
        val membre = evenement.auteur.valeur
        val resume = evenement.resume.takeUnless { it.coupe }?.versDomaine()
        val precedent = magasin.recevoirResumeCycle(membre, resume)
        if (resume == null) {
            notifier(NotificationCycle.Effacer(membre))
            return@withLock
        }
        if (etat.alertesCycle.changementPhase && resume.phase != null && resume.phase != precedent?.phase) {
            magasin.modifier { it.copy(phasesEnAttente = it.phasesEnAttente + membre) }
        }
        envoyerAlertes()
    }
}

fun ResumeCycle.versProtocole() = ContenuClair.ResumeCycle(
    phase = phase?.let { ContenuClair.PhaseCycle.valueOf(it.name) },
    conseil = conseil,
    reglesDu = reglesDu,
    reglesAu = reglesAu,
    reglesImminentes = reglesImminentes,
    fertileDu = fertileDu,
    fertileAu = fertileAu,
    favorableDu = favorableDu,
    favorableAu = favorableAu,
    reglesPrevues = reglesPrevues.map { ContenuClair.PeriodeRegles(it.du, it.au) },
)

/** Un résumé reçu est borné : une fourchette incohérente est ignorée, pas affichée. */
fun ContenuClair.ResumeCycle.versDomaine(): ResumeCycle {
    val du = reglesDu
    val au = reglesAu
    val fourchetteValide = du != null && au != null && au >= du && au - du <= FOURCHETTE_MAX
    val fertileValide = valide(fertileDu, fertileAu, FENETRE_MAX)
    val favorableValide = fertileValide && valide(favorableDu, favorableAu, FENETRE_MAX) &&
        favorableDu!! >= fertileDu!! && favorableAu!! <= fertileAu!!
    return ResumeCycle(
        phase = phase?.let { PhasePartagee.valueOf(it.name) },
        conseil = conseil && phase != null,
        reglesDu = du.takeIf { fourchetteValide },
        reglesAu = au.takeIf { fourchetteValide },
        reglesImminentes = reglesImminentes,
        fertileDu = fertileDu.takeIf { fertileValide },
        fertileAu = fertileAu.takeIf { fertileValide },
        favorableDu = favorableDu.takeIf { favorableValide },
        favorableAu = favorableAu.takeIf { favorableValide },
        // Règles prévues pour l'agenda : chaque période doit être plausible, et pas plus que prévu.
        reglesPrevues = reglesPrevues
            .filter { valide(it.du, it.au, REGLES_MAX) }
            .take(PERIODES_MAX)
            .map { PeriodePartagee(it.du, it.au) },
    )
}

/** Au-delà de 15 jours, une période de règles prévue est incohérente. */
private const val REGLES_MAX = 15L

/** Madame en envoie trois au plus (`ReglesPrevues.NOMBRE`) ; marge pour une version future. */
private const val PERIODES_MAX = 6

private fun valide(du: Long?, au: Long?, max: Long) = du != null && au != null && au >= du && au - du <= max

private const val FOURCHETTE_MAX = 30L

/** Une fenêtre fertile dure environ 6 jours ; au-delà de 10, le résumé est incohérent. */
private const val FENETRE_MAX = 10L
