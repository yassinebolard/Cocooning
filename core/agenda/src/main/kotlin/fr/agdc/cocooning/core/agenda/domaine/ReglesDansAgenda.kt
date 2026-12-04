package fr.agdc.cocooning.core.agenda.domaine

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Règles prévues dans le calendrier (EF-CAL-06), seulement si madame l'a activé, sur son
 * téléphone : dans Cocooning et dans l'agenda local « Cocooning » du téléphone, jamais envoyées au
 * serveur ni à un agenda en ligne. Libellé discret, sans le mot « règles ».
 */
object ReglesDansAgenda {
    const val LIBELLE = "Cycle"

    /** Identifiants réservés : jamais ceux d'un évènement Cocooning (UUID). */
    private const val PREFIXE = "cycle-"

    private val COULEUR = CouleurEvenement.Rose

    fun estCycle(id: String?): Boolean = id?.startsWith(PREFIXE) == true

    /** Occurrences des [periodes] qui touchent la fenêtre [[de], [a][, sans action au toucher. */
    fun occurrences(periodes: List<ClosedRange<LocalDate>>, de: LocalDateTime, a: LocalDateTime): List<Occurrence> =
        periodes.map { p ->
            Occurrence(
                cle = PREFIXE + p.start,
                idEvenement = null,
                titre = LIBELLE,
                lieu = "",
                debut = p.start.atStartOfDay(),
                fin = p.endInclusive.plusDays(1).atStartOfDay(),
                journee = true,
                couleur = COULEUR.argb,
                prive = true,
            )
        }.filter { it.debut < a && it.fin > de }

    /** Les mêmes périodes en évènements privés, pour la copie dans l'agenda local du téléphone. */
    fun evenements(periodes: List<ClosedRange<LocalDate>>, zone: ZoneId): List<Evenement> = periodes.map { p ->
        Evenement(
            id = PREFIXE + p.start,
            titre = LIBELLE,
            lieu = "",
            horaire = Horaire.journees(p.start, p.endInclusive, zone),
            frequence = Frequence.Aucune,
            rappelMinutes = null,
            couleur = COULEUR,
            participants = emptyList(),
            prive = true,
            creePar = "",
            modifiePar = "",
            modifieLe = 0,
        )
    }
}
