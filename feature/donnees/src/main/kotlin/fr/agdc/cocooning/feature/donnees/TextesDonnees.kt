package fr.agdc.cocooning.feature.donnees

import fr.agdc.cocooning.protocole.api.DonneesServeur
import fr.agdc.cocooning.protocole.api.TypeReveil
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Textes des écrans « Mes données » : courts à l'écran, le détail derrière « ? ». */
object TextesDonnees {
    const val TITRE = "Mes données"
    const val TELEPHONE = "Ce téléphone"
    const val SERVEUR = "Le serveur"
    const val EXPORTER = "Exporter"
    const val EXPORT_EN_COURS = "Export…"
    const val CONFIDENTIALITE = "Confidentialité"
    const val EFFACER_CYCLE = "Effacer le cycle"
    const val EFFACER_COMPTE = "Effacer mon compte"
    const val DEFINITIF = "Définitif"
    const val SANS_COMPTE = "Aucun compte"
    const val INJOIGNABLE = "Serveur injoignable"
    const val REESSAYER = "Réessayer"
    const val LECTURE = "Lecture…"
    const val EXPORT_FAIT = "Données exportées."
    const val EXPORT_RATE = "L'export n'a pas pu se faire."

    val AIDE = listOf(
        "Tu vois ici tout ce que Cocooning garde sur toi, sur ce téléphone et sur votre serveur.",
        "« Exporter » crée un fichier .zip lisible par d'autres applis. Les photos et vidéos n'y sont pas : enregistre-les depuis la conversation.",
        "Le contenu rangé sur le serveur est chiffré : le serveur ne peut pas le lire, il n'en connaît que le nombre et la taille.",
    )

    /** Nom du fichier proposé au sélecteur d'Android. */
    fun nomExport(jour: LocalDate): String = "cocooning-donnees-$jour.zip"

    /** Lignes de la carte « Le serveur » : libellé et valeur, dans l'ordre d'affichage. */
    fun lignesServeur(d: DonneesServeur, zone: ZoneId = ZoneId.systemDefault()): List<Pair<String, String>> = buildList {
        add("Compte créé" to date(d.inscritLe, zone))
        add("Téléphones" to d.appareils.count { it.actif }.toString())
        add("Réveil" to reveil(d.appareils.firstOrNull { it.actif }?.reveil ?: TypeReveil.Aucun))
        add("Sauvegarde" to (d.sauvegarde?.let { "${taille(it.taille)}, ${date(it.deposeLe, zone)}" } ?: "Aucune"))
        add("En attente" to messages(d.messagesEnAttente))
        add("Médias envoyés" to if (d.medias == 0) "Aucun" else "${d.medias} (${taille(d.octetsMedias)})")
        add("Notes communes" to d.notesCommunes.toString())
        add("Évènements communs" to d.evenementsCommuns.toString())
    }

    fun reveil(type: TypeReveil): String = when (type) {
        TypeReveil.Fcm -> "Firebase"
        TypeReveil.Ntfy -> "ntfy"
        TypeReveil.Aucun -> "Aucun"
    }

    fun messages(n: Int): String = when (n) {
        0 -> "Aucun message"
        1 -> "1 message"
        else -> "$n messages"
    }

    /** « 850 o », « 12 Ko », « 3,2 Mo » : une décimale au-delà du kilo-octet si utile. */
    fun taille(octets: Long): String {
        if (octets < 1024) return "$octets o"
        val unites = listOf("Ko", "Mo", "Go")
        var valeur = octets / 1024.0
        var i = 0
        while (valeur >= 1024 && i < unites.lastIndex) {
            valeur /= 1024
            i++
        }
        val texte = if (valeur >= 10) "%.0f".format(Locale.FRANCE, valeur) else "%.1f".format(Locale.FRANCE, valeur).removeSuffix(",0")
        return "$texte ${unites[i]}"
    }

    fun date(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        DateTimeFormatter.ofPattern("d MMM yyyy", Locale.FRANCE).format(Instant.ofEpochMilli(millis).atZone(zone))
}

/** Textes de la confirmation d'un effacement. */
object TextesEffacement {
    /** Le mot à taper, en capitales ou non : un geste qu'on ne fait pas par erreur. */
    const val MOT = "EFFACER"
    const val CHAMP_MOT = "Tape $MOT"
    const val CHAMP_CODE = "Code de verrouillage"
    const val BOUTON = "Effacer"
    const val ANNULER = "Annuler"
    const val EN_COURS = "Effacement…"
    const val DISPARAIT = "Disparaît pour toujours"
    const val CYCLE_EFFACE = "Ton cycle est effacé."

    fun titre(quoi: Effacement) = when (quoi) {
        Effacement.Cycle -> TextesDonnees.EFFACER_CYCLE
        Effacement.Compte -> TextesDonnees.EFFACER_COMPTE
    }

    fun disparait(quoi: Effacement): List<String> = when (quoi) {
        Effacement.Cycle -> listOf(
            "Tes règles et tes cycles",
            "Tes réponses au questionnaire",
            "Ce que tu partageais du cycle",
        )
        Effacement.Compte -> listOf(
            "Ton compte sur le serveur",
            "Ta sauvegarde",
            "Tout ce que garde ce téléphone",
        )
    }

    /** Ce qui reste chez l'autre membre ; rien pour le cycle, qui ne quitte pas le téléphone. */
    fun resteChez(quoi: Effacement, partenaire: String?): String? = when {
        quoi == Effacement.Cycle -> null
        partenaire == null -> null
        else -> "Reste chez $partenaire"
    }

    val RESTE = listOf("Les messages déjà reçus", "Les notes et le calendrier communs")

    fun aide(quoi: Effacement): List<String> = when (quoi) {
        Effacement.Cycle -> listOf(
            "Ton historique du cycle quitte ce téléphone pour toujours. Il n'était nulle part ailleurs.",
            "Le partage avec ton partenaire est coupé : le résumé disparaît aussi chez lui.",
            "Ton compte, tes messages et tes notes ne bougent pas. Tu pourras recommencer un suivi plus tard.",
        )
        Effacement.Compte -> listOf(
            "Ton compte est effacé du serveur tout de suite : téléphones, clés, sauvegarde, messages en attente, jeton de notification.",
            "Ensuite ce téléphone efface tout et Cocooning se ferme. À la prochaine ouverture, tout recommence.",
            "Les messages que l'autre a déjà reçus restent chez lui, comme les notes et le calendrier communs.",
            "Les copies de secours du serveur, chiffrées, disparaissent à leur tour en 14 jours au plus.",
            "Il faut une connexion : sans elle, le serveur garderait ton compte.",
        )
    }

    /** Le mot tapé suffit-il ? Espaces et casse ignorés. */
    fun motCorrect(saisie: String): Boolean = saisie.trim().equals(MOT, ignoreCase = true)

    fun erreur(resultat: ResultatEffacement): String? = when (resultat) {
        ResultatEffacement.HorsLigne -> "Pas de connexion au serveur. Réessaie plus tard."
        ResultatEffacement.SosEnCours -> "Impossible pendant une alerte S.O.S."
        ResultatEffacement.Echec -> "L'effacement n'a pas pu se faire. Rien n'a été effacé."
        ResultatEffacement.Fait -> null
    }

    fun erreur(code: VerificationCode): String? = when (code) {
        VerificationCode.Bon -> null
        is VerificationCode.Faux -> if (code.essaisLibres > 0) "Code faux." else "Code faux. Prochain essai après une attente."
        is VerificationCode.Attendre -> "Trop d'essais. Attends ${(code.millisecondes + 999) / 1000} s."
    }
}
