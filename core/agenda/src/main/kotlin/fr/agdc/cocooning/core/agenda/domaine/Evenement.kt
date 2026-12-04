package fr.agdc.cocooning.core.agenda.domaine

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Quand a lieu un évènement. Les heures sont celles du fuseau de l'auteur ([fuseau]) : un rendez-vous
 * à 14 h à Paris reste à 14 h à Paris, et se décale chez un membre en voyage. Un évènement sur la
 * journée ([journee]) n'a pas de fuseau : il tombe le même jour partout.
 *
 * Rangé en un seul bloc : deux modifications faites hors ligne ne peuvent pas laisser une fin
 * avant le début.
 *
 * @param debut « 2026-12-03T14:30 », ou « 2026-12-03 » pour une journée.
 * @param fin même format ; pour une journée, le dernier jour compris.
 */
@Serializable
data class Horaire(
    val debut: String,
    val fin: String,
    val journee: Boolean,
    val fuseau: String,
) {
    /** Début dans le fuseau de l'auteur (minuit pour une journée). */
    fun debutDansSonFuseau(): ZonedDateTime =
        if (journee) LocalDate.parse(debut).atStartOfDay(ZoneId.of(fuseau)) else LocalDateTime.parse(debut).atZone(ZoneId.of(fuseau))

    val premierJour: LocalDate get() = if (journee) LocalDate.parse(debut) else LocalDateTime.parse(debut).toLocalDate()
    val dernierJour: LocalDate get() = if (journee) LocalDate.parse(fin) else LocalDateTime.parse(fin).toLocalDate()

    companion object {
        fun heures(debut: LocalDateTime, fin: LocalDateTime, fuseau: ZoneId): Horaire =
            Horaire(debut.withSecond(0).withNano(0).toString(), fin.withSecond(0).withNano(0).toString(), false, fuseau.id)

        fun journees(premier: LocalDate, dernier: LocalDate, fuseau: ZoneId): Horaire =
            Horaire(premier.toString(), dernier.toString(), true, fuseau.id)
    }
}

/** Répétition d'un évènement (EF-CAL-02), traduite en RRULE pour l'agenda du téléphone. */
enum class Frequence(val libelle: String, val rrule: String?) {
    Aucune("Jamais", null),
    Quotidienne("Chaque jour", "FREQ=DAILY"),
    Hebdomadaire("Chaque semaine", "FREQ=WEEKLY"),
    Mensuelle("Chaque mois", "FREQ=MONTHLY"),
    Annuelle("Chaque année", "FREQ=YEARLY"),
    ;

    companion object {
        /** Valeur inconnue (version plus récente en face) : sans répétition plutôt qu'une erreur. */
        fun depuis(nom: String): Frequence = entries.firstOrNull { it.name == nom } ?: Aucune
    }
}

/**
 * Couleurs des évènements (EF-CAL-02) : des teintes moyennes de la famille « Lavande poudrée »,
 * lisibles en pastille sur fond clair comme sombre (3:1 au moins pour un objet graphique), et
 * recopiées telles quelles dans l'agenda du téléphone.
 */
enum class CouleurEvenement(val libelle: String, val argb: Long) {
    Lavande("Lavande", 0xFF7C5CC4),
    Rose("Rose", 0xFFC2548A),
    Peche("Pêche", 0xFFD9774A),
    Miel("Miel", 0xFFB8901A),
    Sauge("Sauge", 0xFF5E8A45),
    Menthe("Menthe", 0xFF2E9A72),
    Ciel("Ciel", 0xFF3F7FC4),
    Ardoise("Ardoise", 0xFF6B6880),
    ;

    companion object {
        val parDefaut = Lavande

        fun depuis(nom: String): CouleurEvenement = entries.firstOrNull { it.name == nom } ?: parDefaut
    }
}

/** Pour qui est un évènement (EF-CAL-02) : des identifiants de membres, ou [TOUS]. */
object Participants {
    /** « Nous deux » (ou tout l'espace quand il compte plus de deux membres). */
    const val TOUS = "*"

    fun concerne(participants: List<String>, membre: String): Boolean = TOUS in participants || membre in participants
}

/** Délais de rappel proposés, en minutes avant le début (EF-CAL-02). */
enum class Rappel(val minutes: Int?, val libelle: String) {
    Aucun(null, "Aucun"),
    DixMinutes(10, "10 min avant"),
    UneHeure(60, "1 h avant"),
    UnJour(24 * 60, "La veille"),
    ;

    companion object {
        fun depuis(minutes: Int?): Rappel = entries.firstOrNull { it.minutes == minutes } ?: if (minutes == null) Aucun else UneHeure
    }
}

/**
 * Un évènement du calendrier commun, tel que les écrans le lisent.
 *
 * @param prive gardé sur ce téléphone, jamais envoyé à l'autre membre.
 * @param rappelMinutes délai du rappel avant le début, nul sans rappel.
 */
data class Evenement(
    val id: String,
    val titre: String,
    val lieu: String,
    val horaire: Horaire,
    val frequence: Frequence,
    val rappelMinutes: Int?,
    val couleur: CouleurEvenement,
    val participants: List<String>,
    val prive: Boolean,
    val creePar: String,
    val modifiePar: String,
    val modifieLe: Long,
)

/** Ce que l'écran d'édition envoie : l'évènement complet, tel que l'utilisateur l'a réglé. */
data class BrouillonEvenement(
    val titre: String,
    val lieu: String,
    val horaire: Horaire,
    val frequence: Frequence = Frequence.Aucune,
    val rappelMinutes: Int? = null,
    val couleur: CouleurEvenement = CouleurEvenement.parDefaut,
    val participants: List<String> = listOf(Participants.TOUS),
    val prive: Boolean = false,
)

/**
 * Une occurrence à afficher : un évènement Cocooning à une date donnée (répétitions dépliées), ou
 * un évènement lu dans un agenda du téléphone (EF-CAL-04, [agendaTelephone] non nul).
 *
 * @param debut heure locale du téléphone ; minuit pour une journée.
 * @param fin exclue : le lendemain à minuit pour une journée.
 */
data class Occurrence(
    val cle: String,
    val idEvenement: String?,
    val titre: String,
    val lieu: String,
    val debut: LocalDateTime,
    val fin: LocalDateTime,
    val journee: Boolean,
    val couleur: Long,
    val participants: List<String> = emptyList(),
    val prive: Boolean = false,
    val agendaTelephone: String? = null,
) {
    /** Vrai si l'occurrence touche le jour [jour] (au moins une minute de ce jour). */
    fun touche(jour: LocalDate): Boolean = debut < jour.plusDays(1).atStartOfDay() && fin > jour.atStartOfDay()
}
