package fr.agdc.cocooning.feature.configuration

import fr.agdc.cocooning.core.profil.AlertesCycle
import fr.agdc.cocooning.core.profil.EtapeConfiguration
import fr.agdc.cocooning.core.profil.ReglagesNotifications
import fr.agdc.cocooning.core.profil.ReglagesPartageCycle

/** Les mots de la configuration : titres, explications et lignes du récapitulatif (EF-ONB-18). */
object TextesConfiguration {
    fun titre(etape: EtapeConfiguration, partenaire: String?): String = when (etape) {
        EtapeConfiguration.Notifications -> "Ce qui te prévient"
        EtapeConfiguration.PartageCycle -> "Ce que ${partenaire ?: "ton partenaire"} voit de ton cycle"
        EtapeConfiguration.AlertesCycle -> "Le cycle de ${partenaire ?: "ta partenaire"}"
        EtapeConfiguration.Sos -> "Préparer le S.O.S"
        EtapeConfiguration.Verrou -> "Verrouiller l'appli"
        EtapeConfiguration.Sauvegarde -> "Protéger tes données"
    }

    /** Le nom court du thème, pour TalkBack et le récapitulatif. */
    fun theme(etape: EtapeConfiguration): String = when (etape) {
        EtapeConfiguration.Notifications -> "Notifications"
        EtapeConfiguration.PartageCycle -> "Partage du cycle"
        EtapeConfiguration.AlertesCycle -> "Alertes du cycle"
        EtapeConfiguration.Sos -> "S.O.S"
        EtapeConfiguration.Verrou -> "Verrouillage"
        EtapeConfiguration.Sauvegarde -> "Sauvegarde"
    }

    fun explication(etape: EtapeConfiguration, partenaire: String?): String = when (etape) {
        EtapeConfiguration.Notifications ->
            "Une alerte S.O.S sonne toujours."
        EtapeConfiguration.PartageCycle ->
            "Tant que tu ne coches rien, rien ne part de ton téléphone."
        EtapeConfiguration.AlertesCycle ->
            "Seulement pour ce que ${partenaire ?: "ta partenaire"} partage."
        EtapeConfiguration.Sos ->
            "Pour qu'une alerte sonne même en silence et téléphone verrouillé. Touche chaque ligne à régler."
        EtapeConfiguration.Verrou ->
            "Ton code ou ton empreinte pour ouvrir Cocooning. Le S.O.S reste libre."
        EtapeConfiguration.Sauvegarde ->
            "Pour tout retrouver sur un nouveau téléphone, avec une phrase que toi seul connais."
    }

    /** « Étape 2 sur 4, Notifications » : ce que TalkBack annonce à l'ouverture de l'écran (EF-ONB-20). */
    fun annonce(numero: Int, total: Int, etape: EtapeConfiguration?): String =
        if (etape == null) "Récapitulatif" else "Étape $numero sur $total, ${theme(etape)}"

    fun notifications(reglages: ReglagesNotifications): String {
        val actifs = buildList {
            if (reglages.messages) add("messages")
            if (reglages.humeur) add("humeur")
            if (reglages.calendrier) add("calendrier")
            if (reglages.notes) add("notes")
        }
        return when (actifs.size) {
            0 -> "Aucune, sauf le S.O.S"
            else -> actifs.joinToString(", ").replaceFirstChar { it.uppercase() }
        }
    }

    /** « Yassine voit : ta phase et tes prochaines règles. » */
    fun partage(reglages: ReglagesPartageCycle, partenaire: String?): String {
        val lui = partenaire ?: "Ton partenaire"
        val donnees = buildList {
            if (reglages.phase) add(if (reglages.ovulation) "ta phase, ovulation comprise" else "ta phase")
            if (reglages.regles) add("tes prochaines règles")
            if (reglages.reglesAgenda) add("tes règles prévues dans son agenda")
        }
        return if (donnees.isEmpty()) {
            "$lui ne voit rien de ton cycle."
        } else {
            "$lui voit : ${donnees.dropLast(1).joinToString(", ").let { if (it.isEmpty()) "" else "$it et " }}${donnees.last()}."
        }
    }

    fun alertes(alertes: AlertesCycle): String {
        val delai = alertes.joursAvantRegles
        val avant = when (delai) {
            null -> null
            1 -> "la veille de ses règles"
            else -> "$delai jours avant ses règles"
        }
        return when {
            alertes.changementPhase && avant != null -> "Quand sa phase change, et $avant"
            alertes.changementPhase -> "Quand sa phase change"
            avant != null -> "Seulement $avant"
            else -> "Aucune alerte"
        }
    }

    fun sos(manquantes: Int): String = when (manquantes) {
        0 -> "Prêt"
        1 -> "1 réglage à faire"
        else -> "$manquantes réglages à faire"
    }

    fun sauvegarde(faite: Boolean): String =
        if (faite) "Faite" else "Pas encore faite"

    /** « 3 étapes restantes » sur la carte de l'accueil. */
    fun restantes(nombre: Int): String = if (nombre <= 1) "Il reste 1 étape." else "Il reste $nombre étapes."
}
