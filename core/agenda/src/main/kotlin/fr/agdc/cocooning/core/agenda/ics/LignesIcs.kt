package fr.agdc.cocooning.core.agenda.ics

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID

/** Une ligne de contenu iCalendar : « NOM;PARAM=valeur:valeur » (RFC 5545, 3.1). */
internal data class Propriete(val nom: String, val parametres: Map<String, String>, val valeur: String) {
    fun parametre(nom: String): String? = parametres[nom.uppercase()]
}

/** Lecture et écriture des lignes iCalendar : pliage, dépliage, échappements, dates. */
internal object LignesIcs {
    /** Au plus 75 octets par ligne, saut de ligne exclu (RFC 5545, 3.1). */
    const val LARGEUR = 75
    const val FIN = "\r\n"

    val JOUR: DateTimeFormatter = DateTimeFormatter.BASIC_ISO_DATE
    val LOCALE: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")

    /** Lignes logiques : une ligne qui commence par une espace ou une tabulation prolonge la précédente. */
    fun deplier(texte: String): List<String> {
        val lignes = mutableListOf<StringBuilder>()
        texte.removePrefix("\uFEFF").split(Regex("\r\n|\n|\r")).forEach { ligne ->
            if ((ligne.startsWith(" ") || ligne.startsWith("\t")) && lignes.isNotEmpty()) {
                lignes.last().append(ligne, 1, ligne.length)
            } else if (ligne.isNotBlank()) {
                lignes += StringBuilder(ligne)
            }
        }
        return lignes.map { it.toString() }
    }

    /** Plie [ligne] en morceaux de 75 octets UTF-8 au plus, sans couper un caractère, puis CRLF. */
    fun plier(ligne: String): String {
        val sortie = StringBuilder()
        var octets = 0
        var i = 0
        while (i < ligne.length) {
            val cp = ligne.codePointAt(i)
            val taille = when {
                cp < 0x80 -> 1
                cp < 0x800 -> 2
                cp < 0x10000 -> 3
                else -> 4
            }
            if (octets + taille > LARGEUR) {
                sortie.append(FIN).append(' ')
                octets = 1
            }
            sortie.appendCodePoint(cp)
            octets += taille
            i += Character.charCount(cp)
        }
        return sortie.append(FIN).toString()
    }

    /** Sépare nom, paramètres et valeur ; nul pour une ligne sans « : ». */
    fun lire(ligne: String): Propriete? {
        var i = 0
        while (i < ligne.length && ligne[i] != ';' && ligne[i] != ':') i++
        if (i == 0 || i >= ligne.length) return null
        val nom = ligne.substring(0, i).uppercase()
        val parametres = mutableMapOf<String, String>()
        while (i < ligne.length && ligne[i] == ';') {
            i++
            val debutNom = i
            while (i < ligne.length && ligne[i] != '=' && ligne[i] != ':' && ligne[i] != ';') i++
            val cle = ligne.substring(debutNom, i).uppercase()
            val valeur = StringBuilder()
            if (i < ligne.length && ligne[i] == '=') {
                i++
                var guillemets = false
                while (i < ligne.length && (guillemets || (ligne[i] != ';' && ligne[i] != ':'))) {
                    if (ligne[i] == '"') guillemets = !guillemets else valeur.append(ligne[i])
                    i++
                }
            }
            if (cle.isNotEmpty()) parametres[cle] = valeur.toString()
        }
        if (i >= ligne.length || ligne[i] != ':') return null
        return Propriete(nom, parametres, ligne.substring(i + 1))
    }

    fun echapper(texte: String): String = buildString {
        texte.replace("\r\n", "\n").forEach { c ->
            when (c) {
                '\\' -> append("\\\\")
                ';' -> append('\\').append(';')
                ',' -> append("\\,")
                '\n', '\r' -> append("\\n")
                else -> append(c)
            }
        }
    }

    fun desechapper(texte: String): String = buildString {
        var i = 0
        while (i < texte.length) {
            val c = texte[i]
            if (c == '\\' && i + 1 < texte.length) {
                when (val suivant = texte[i + 1]) {
                    'n', 'N' -> append('\n')
                    else -> append(suivant)
                }
                i += 2
            } else {
                append(c)
                i++
            }
        }
    }

    fun jour(date: LocalDate): String = date.format(JOUR)

    fun heureLocale(moment: LocalDateTime): String = moment.withNano(0).format(LOCALE)

    fun heureUtc(instant: java.time.Instant): String = heureLocale(LocalDateTime.ofInstant(instant, ZoneOffset.UTC)) + "Z"

    /** « +0100 », « -0330 ». */
    fun decalage(offset: ZoneOffset): String {
        val total = offset.totalSeconds
        val signe = if (total < 0) '-' else '+'
        val minutes = Math.abs(total) / 60
        return "$signe${(minutes / 60).toString().padStart(2, '0')}${(minutes % 60).toString().padStart(2, '0')}"
    }

    /** Durée iCalendar en minutes : « -PT15M », « P1D », « -P1W » ; nul si illisible. */
    fun dureeMinutes(texte: String): Long? {
        val m = Regex("""^([+-])?P(?:(\d+)W)?(?:(\d+)D)?(?:T(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?)?$""").matchEntire(texte.trim().uppercase()) ?: return null
        fun n(groupe: Int) = m.groupValues[groupe].toLongOrNull() ?: 0L
        val minutes = n(2) * 7 * 24 * 60 + n(3) * 24 * 60 + n(4) * 60 + n(5) + n(6) / 60
        return if (m.groupValues[1] == "-") -minutes else minutes
    }

    /** Écriture inverse de [dureeMinutes] : « -PT10M », « PT8H50M », « -P1D », « PT0M ». */
    fun duree(minutes: Long): String {
        val signe = if (minutes < 0) "-" else ""
        var reste = Math.abs(minutes)
        val jours = reste / (24 * 60)
        reste %= 24 * 60
        val heures = reste / 60
        val mins = reste % 60
        val partieJour = if (jours > 0) "${jours}D" else ""
        val partieHeure = buildString {
            if (heures > 0) append("${heures}H")
            if (mins > 0 || (heures == 0L && jours == 0L)) append("${mins}M")
        }
        return signe + "P" + partieJour + (if (partieHeure.isNotEmpty()) "T$partieHeure" else "")
    }
}

/**
 * Identifiants iCalendar (UID). Un évènement Cocooning part sous « id@cocooning » ; à l'import,
 * l'identifiant Cocooning se déduit toujours de l'UID, si bien qu'importer deux fois le même
 * fichier, ou un export de ce calendrier, ne crée pas de doublon.
 */
object IdentifiantsIcs {
    const val SUFFIXE = "@cocooning"

    fun uid(id: String): String = id + SUFFIXE

    fun idDepuisUid(uid: String): String {
        val brut = uid.removeSuffix(SUFFIXE)
        if (uid.endsWith(SUFFIXE) && runCatching { UUID.fromString(brut) }.isSuccess) return brut
        return derive("ics|$uid")
    }

    /** Identifiant suivant, quand le précédent est pris par un évènement supprimé. */
    fun suivant(id: String): String = derive("suite|$id")

    private fun derive(graine: String): String = UUID.nameUUIDFromBytes(graine.toByteArray(Charsets.UTF_8)).toString()
}
