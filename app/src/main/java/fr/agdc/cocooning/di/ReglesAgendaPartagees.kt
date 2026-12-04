package fr.agdc.cocooning.di

import fr.agdc.cocooning.core.agenda.ReglagesAgenda
import fr.agdc.cocooning.core.agenda.domaine.Evenement
import fr.agdc.cocooning.core.agenda.domaine.ReglesDansAgenda
import fr.agdc.cocooning.core.profil.EtatProfils
import fr.agdc.cocooning.core.profil.Sexe
import java.time.LocalDate
import java.time.ZoneId

/*
 * Règles prévues dans l'agenda (EF-CAL-06), des deux côtés. Chez madame, ses propres règles
 * prévues, si elle les a mises dans son calendrier. Chez monsieur, celles qu'une partenaire a
 * accepté à part de lui partager dans son résumé (EF-CYC-12) : elles suivent ce résumé, donc
 * disparaissent de son agenda dès qu'elle coupe ce partage.
 */
object ReglesAgendaPartagees {

    /** Règles prévues reçues des partenaires encore dans l'espace, chez un homme seulement. */
    fun recues(etat: EtatProfils): List<ClosedRange<LocalDate>> {
        if (etat.moi?.sexe != Sexe.Homme) return emptyList()
        return etat.resumesCycle
            .filterKeys { membre -> etat.autres[membre]?.sexe == Sexe.Femme }
            .values
            .flatMap { resume -> resume.reglesPrevues.map { it.jours } }
            .distinct()
            .sortedBy { it.start }
    }

    /**
     * Les journées « Cycle » à écrire dans l'agenda local du téléphone, avec la copie des
     * évènements Cocooning. Rien si la copie vers le téléphone est coupée : c'est l'appelant qui
     * retire alors tout l'agenda local.
     *
     * @param suitSonCycle ce téléphone suit son propre cycle (madame).
     * @param propres ses propres règles prévues, chez madame.
     * @param partagees règles reçues d'une partenaire, chez monsieur ([recues]).
     */
    fun aCopier(
        reglages: ReglagesAgenda,
        suitSonCycle: Boolean,
        propres: List<ClosedRange<LocalDate>>,
        partagees: List<ClosedRange<LocalDate>>,
        zone: ZoneId,
    ): List<Evenement> {
        if (!reglages.copieTelephone) return emptyList()
        val miennes = if (reglages.reglesCycle && suitSonCycle) propres else emptyList()
        return ReglesDansAgenda.evenements((miennes + partagees).distinctBy { it.start }, zone)
    }
}
