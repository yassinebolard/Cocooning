package fr.agdc.cocooning.feature.sos.domaine

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** Textes et liens du S.O.S, sans Android. */
object TextesSos {
    private val heure = DateTimeFormatter.ofPattern("HH:mm", Locale.FRANCE)

    /**
     * Lien de position du SMS de secours : Google Maps, que presque tous les téléphones ouvrent
     * dans l'appli de cartes ou le navigateur. Les coordonnées y sont en clair et celui qui
     * l'ouvre contacte Google : choix assumé pour le SMS de secours (voir docs/sos.md).
     */
    fun lienSms(point: PointSos): String = String.format(
        Locale.ROOT,
        "https://www.google.com/maps?q=%.6f,%.6f",
        point.latitude, point.longitude,
    )

    /** Lien de carte OpenStreetMap, sans compte ni service Google (repli de l'itinéraire dans l'appli). */
    fun lienCarte(point: PointSos): String = String.format(
        Locale.ROOT,
        "https://www.openstreetmap.org/?mlat=%.6f&mlon=%.6f#map=18/%.6f/%.6f",
        point.latitude, point.longitude, point.latitude, point.longitude,
    )

    /** Adresse `geo:` pour l'appli de navigation du téléphone (« Itinéraire »). */
    fun lienNavigation(point: PointSos, nom: String): String {
        val coordonnees = String.format(Locale.ROOT, "%.6f,%.6f", point.latitude, point.longitude)
        val etiquette = nom.filter { it.isLetterOrDigit() || it == ' ' || it == '-' }.ifBlank { "S.O.S" }
        return "geo:$coordonnees?q=$coordonnees(${etiquette.replace(' ', '+')})"
    }

    /**
     * Le SMS de secours (EF-SOS-08) : qui, où, avec quelle précision et de quelle heure. Une alerte
     * d'essai est marquée « TEST » dès le début du message (EF-SOS-10).
     */
    fun sms(prenom: String, alerte: AlerteEmise, zone: ZoneId = ZoneId.systemDefault()): String = buildString {
        if (alerte.test) append("[TEST, personne n'est en danger] ")
        append("S.O.S de ")
        append(prenom.ifBlank { "ton partenaire" })
        append(" (Cocooning). ")
        val point = alerte.derniere
        if (point == null) {
            append("Position inconnue.")
        } else {
            append("Position : ")
            append(lienSms(point))
            append(" (à ")
            append(point.precision.roundToInt())
            append(" m près, ")
            append(heure.format(Instant.ofEpochMilli(point.mesureeLe).atZone(zone)))
            append(").")
        }
    }

    /** Numéro gardé tel que saisi, nettoyé des espaces et séparateurs ; vide s'il n'en reste rien d'utile. */
    fun numeroNettoye(saisie: String): String {
        val garde = saisie.trim().filterIndexed { i, c -> c.isDigit() || (c == '+' && i == saisie.trim().indexOf('+') && i == 0) }
        return if (garde.count { it.isDigit() } >= 3) garde else ""
    }
}
