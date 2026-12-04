package fr.agdc.cocooning.core.agenda.ics

import fr.agdc.cocooning.core.agenda.domaine.BrouillonEvenement
import fr.agdc.cocooning.core.agenda.domaine.Frequence
import fr.agdc.cocooning.core.agenda.domaine.Horaire
import fr.agdc.cocooning.core.agenda.domaine.Rappel
import fr.agdc.cocooning.core.agenda.domaine.Rappels
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Ce qu'un évènement importé n'a pas pu garder tel quel, affiché dans l'aperçu. */
enum class AvertissementIcs(val libelle: String) {
    /** Fin, nombre de fois, intervalle ou exceptions : Cocooning ne sait pas (encore) les garder. */
    Repetition("Répétition non reprise"),

    /** Fuseau inconnu : heures lues dans celui du téléphone. */
    Fuseau("Heure à vérifier"),
}

/**
 * Un évènement lu dans un fichier .ics, prêt à être ajouté.
 *
 * @param id identifiant Cocooning tiré de l'UID (voir [IdentifiantsIcs]).
 * @param brouillon partagé (« Nous deux ») par défaut : l'écran d'import choisit la destination.
 */
data class EvenementIcs(
    val id: String,
    val brouillon: BrouillonEvenement,
    val avertissements: Set<AvertissementIcs> = emptySet(),
)

enum class ErreurIcs(val message: String) {
    PasUnCalendrier("Ce fichier n'est pas un agenda .ics."),
    Vide("Aucun évènement dans ce fichier."),
    TropGros("Fichier trop gros."),
    Illisible("Fichier illisible."),
}

sealed interface ResultatIcs {
    /** @param ignores évènements annulés, exceptions d'une série ou sans date. */
    data class Lu(val evenements: List<EvenementIcs>, val ignores: Int) : ResultatIcs

    data class Echec(val erreur: ErreurIcs) : ResultatIcs
}

/**
 * Import iCalendar (EF-CAL-07, RFC 5545), tolérant : lignes LF seules, noms en minuscules,
 * paramètres entre guillemets, fuseaux Outlook courants. Un évènement que Cocooning ne sait pas
 * représenter tout à fait est repris au plus près, avec un avertissement.
 */
object AnalyseurIcs {
    /** Au-delà, le fichier est refusé (un agenda d'une vie entière tient largement dedans). */
    const val TAILLE_MAX = 4 * 1024 * 1024
    const val EVENEMENTS_MAX = 5_000

    fun analyser(texte: String, zoneTelephone: ZoneId): ResultatIcs {
        if (texte.length > TAILLE_MAX) return ResultatIcs.Echec(ErreurIcs.TropGros)
        val lignes = LignesIcs.deplier(texte).mapNotNull(LignesIcs::lire)
        if (lignes.none { it.nom == "BEGIN" && it.valeur.trim().equals("VCALENDAR", true) }) return ResultatIcs.Echec(ErreurIcs.PasUnCalendrier)

        val evenements = mutableListOf<EvenementIcs>()
        var ignores = 0
        val pile = ArrayDeque<String>()
        var courant: MutableList<Propriete>? = null
        var alarmes = mutableListOf<List<Propriete>>()
        var alarme: MutableList<Propriete>? = null
        for (p in lignes) {
            when (p.nom) {
                "BEGIN" -> {
                    val composant = p.valeur.trim().uppercase()
                    pile.addLast(composant)
                    if (composant == "VEVENT" && pile.size == 2) {
                        courant = mutableListOf()
                        alarmes = mutableListOf()
                    } else if (composant == "VALARM" && courant != null) {
                        alarme = mutableListOf()
                    }
                }
                "END" -> {
                    val composant = pile.removeLastOrNull()
                    if (composant == "VALARM" && alarme != null) {
                        alarmes += alarme!!
                        alarme = null
                    } else if (composant == "VEVENT" && courant != null) {
                        val lu = evenement(courant!!, alarmes, zoneTelephone)
                        if (lu == null) ignores++ else evenements += lu
                        courant = null
                        if (evenements.size > EVENEMENTS_MAX) return ResultatIcs.Echec(ErreurIcs.TropGros)
                    }
                }
                else -> (alarme ?: courant)?.add(p)
            }
        }
        // Même UID deux fois (fichiers mal formés) : le dernier l'emporte.
        val uniques = evenements.associateBy { it.id }.values.toList()
        if (uniques.isEmpty()) return ResultatIcs.Echec(ErreurIcs.Vide)
        return ResultatIcs.Lu(uniques, ignores + evenements.size - uniques.size)
    }

    private sealed interface Moment {
        data class Jour(val date: LocalDate) : Moment

        /** [zone] nulle : heure « flottante », lue dans le fuseau du téléphone. */
        data class Heure(val locale: LocalDateTime, val zone: ZoneId?, val inconnue: Boolean) : Moment
    }

    private fun evenement(props: List<Propriete>, alarmes: List<List<Propriete>>, zoneTel: ZoneId): EvenementIcs? {
        fun premiere(nom: String) = props.firstOrNull { it.nom == nom }
        if (premiere("RECURRENCE-ID") != null) return null
        if (premiere("STATUS")?.valeur?.trim().equals("CANCELLED", true)) return null
        val debut = premiere("DTSTART")?.let(::moment) ?: return null
        val avertissements = mutableSetOf<AvertissementIcs>()
        val dureeMinutes = premiere("DURATION")?.valeur?.let(LignesIcs::dureeMinutes)

        val horaire = when (debut) {
            is Moment.Jour -> {
                val finExclue = (premiere("DTEND")?.let(::moment) as? Moment.Jour)?.date
                    ?: dureeMinutes?.let { debut.date.plusDays(maxOf(1, it / (24 * 60))) }
                    ?: debut.date.plusDays(1)
                Horaire.journees(debut.date, maxOf(debut.date, finExclue.minusDays(1)), zoneTel)
            }
            is Moment.Heure -> {
                if (debut.inconnue) avertissements += AvertissementIcs.Fuseau
                // UTC (« Z ») : ramené à l'heure du téléphone ; TZID connu : gardé tel quel.
                val fuseau = if (debut.zone == null || debut.zone == ZoneOffset.UTC || debut.inconnue) zoneTel else debut.zone
                val depart = dansFuseau(debut, fuseau)
                val fin = when (val f = premiere("DTEND")?.let(::moment)) {
                    is Moment.Heure -> dansFuseau(f, fuseau)
                    else -> dureeMinutes?.let { depart.plusMinutes(it) } ?: depart
                }
                Horaire.heures(depart, maxOf(depart, fin), fuseau)
            }
        }

        val frequence = premiere("RRULE")?.let { repetition(it.valeur, horaire.premierJour) }
        when {
            frequence == null && premiere("RRULE") != null -> avertissements += AvertissementIcs.Repetition
            frequence != null && (premiere("EXDATE") != null || premiere("RDATE") != null) -> avertissements += AvertissementIcs.Repetition
        }

        val uid = premiere("UID")?.valeur?.trim()?.takeIf { it.isNotEmpty() }
            ?: "sans-uid|${premiere("SUMMARY")?.valeur}|${premiere("DTSTART")?.valeur}"
        return EvenementIcs(
            id = IdentifiantsIcs.idDepuisUid(uid),
            brouillon = BrouillonEvenement(
                titre = premiere("SUMMARY")?.valeur?.let(LignesIcs::desechapper)?.trim()?.ifEmpty { null } ?: "Sans titre",
                lieu = premiere("LOCATION")?.valeur?.let(LignesIcs::desechapper)?.trim().orEmpty(),
                horaire = horaire,
                frequence = frequence ?: Frequence.Aucune,
                rappelMinutes = rappel(alarmes, horaire.journee),
            ),
            avertissements = avertissements,
        )
    }

    private fun dansFuseau(m: Moment.Heure, fuseau: ZoneId): LocalDateTime =
        if (m.zone == null || m.inconnue) m.locale else m.locale.atZone(m.zone).withZoneSameInstant(fuseau).toLocalDateTime()

    private fun moment(p: Propriete): Moment? = runCatching {
        val v = p.valeur.trim()
        if (p.parametre("VALUE").equals("DATE", true) || v.length == 8) return@runCatching Moment.Jour(LocalDate.parse(v, LignesIcs.JOUR))
        val locale = LocalDateTime.parse(v.removeSuffix("Z").removeSuffix("z").take(15), LignesIcs.LOCALE)
        when {
            v.endsWith("Z", ignoreCase = true) -> Moment.Heure(locale, ZoneOffset.UTC, false)
            p.parametre("TZID") != null -> {
                val zone = FuseauxIcs.depuis(p.parametre("TZID")!!)
                Moment.Heure(locale, zone, zone == null)
            }
            else -> Moment.Heure(locale, null, false)
        }
    }.getOrNull()

    /**
     * Répétition simple seulement : la fréquence, à intervalle 1, sans fin ni nombre, et des
     * BYxxx qui ne disent que le jour de départ. Sinon nul (non reprise).
     */
    private fun repetition(rrule: String, depart: LocalDate): Frequence? {
        val parties = rrule.trim().split(';').mapNotNull { morceau ->
            morceau.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0].trim().uppercase() to it[1].trim().uppercase() }
        }.toMap()
        val frequence = when (parties["FREQ"]) {
            "DAILY" -> Frequence.Quotidienne
            "WEEKLY" -> Frequence.Hebdomadaire
            "MONTHLY" -> Frequence.Mensuelle
            "YEARLY" -> Frequence.Annuelle
            else -> return null
        }
        val jourSemaine = depart.dayOfWeek.name.take(2)
        for ((cle, valeur) in parties) {
            val compatible = when (cle) {
                "FREQ", "WKST" -> true
                "INTERVAL" -> valeur == "1"
                "BYDAY" -> frequence == Frequence.Hebdomadaire && valeur == jourSemaine
                "BYMONTHDAY" -> (frequence == Frequence.Mensuelle || frequence == Frequence.Annuelle) && valeur == depart.dayOfMonth.toString()
                "BYMONTH" -> frequence == Frequence.Annuelle && valeur == depart.monthValue.toString()
                else -> false
            }
            if (!compatible) return null
        }
        return frequence
    }

    /** Premier rappel relatif au début, ramené au délai proposé le plus proche. */
    private fun rappel(alarmes: List<List<Propriete>>, journee: Boolean): Int? {
        for (alarme in alarmes) {
            val declencheur = alarme.firstOrNull { it.nom == "TRIGGER" } ?: continue
            if (declencheur.parametre("VALUE").equals("DATE-TIME", true)) continue
            if (declencheur.parametre("RELATED").equals("END", true)) continue
            val decalage = LignesIcs.dureeMinutes(declencheur.valeur) ?: continue
            val avant = if (journee) Rappels.HEURE_JOURNEE.toSecondOfDay() / 60L - decalage else -decalage
            if (avant < 0) continue
            return Rappel.entries.mapNotNull { it.minutes }.minBy { Math.abs(it - avant) }
        }
        return null
    }
}

/** Fuseaux nommés à la mode Outlook ou Mozilla, ramenés aux noms IANA connus de Java. */
internal object FuseauxIcs {
    private val WINDOWS = mapOf(
        "ROMANCE STANDARD TIME" to "Europe/Paris",
        "W. EUROPE STANDARD TIME" to "Europe/Berlin",
        "CENTRAL EUROPE STANDARD TIME" to "Europe/Budapest",
        "CENTRAL EUROPEAN STANDARD TIME" to "Europe/Warsaw",
        "GMT STANDARD TIME" to "Europe/London",
        "GREENWICH STANDARD TIME" to "Atlantic/Reykjavik",
        "MOROCCO STANDARD TIME" to "Africa/Casablanca",
        "W. CENTRAL AFRICA STANDARD TIME" to "Africa/Lagos",
        "E. EUROPE STANDARD TIME" to "Europe/Chisinau",
        "FLE STANDARD TIME" to "Europe/Kiev",
        "GTB STANDARD TIME" to "Europe/Bucharest",
        "TURKEY STANDARD TIME" to "Europe/Istanbul",
        "ARAB STANDARD TIME" to "Asia/Riyadh",
        "ARABIAN STANDARD TIME" to "Asia/Dubai",
        "EASTERN STANDARD TIME" to "America/New_York",
        "CENTRAL STANDARD TIME" to "America/Chicago",
        "MOUNTAIN STANDARD TIME" to "America/Denver",
        "PACIFIC STANDARD TIME" to "America/Los_Angeles",
        "UTC" to "UTC",
        "COORDINATED UNIVERSAL TIME" to "UTC",
    )

    fun depuis(tzid: String): ZoneId? {
        val nom = tzid.trim()
        runCatching { return ZoneId.of(nom) }
        WINDOWS[nom.uppercase()]?.let { return ZoneId.of(it) }
        // « /mozilla.org/20050126_1/Europe/Paris » : on retire les segments de tête un à un.
        val segments = nom.trim('/').split('/')
        for (i in 1 until segments.size) {
            runCatching { return ZoneId.of(segments.drop(i).joinToString("/")) }
        }
        return null
    }
}
