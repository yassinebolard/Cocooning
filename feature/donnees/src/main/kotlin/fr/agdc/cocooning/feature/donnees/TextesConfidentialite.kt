package fr.agdc.cocooning.feature.donnees

/**
 * Politique de confidentialité en français simple (ENF-RGPD-06), une rubrique par question.
 * Tenir à jour avec le cahier des charges (section 7.2) et docs/rgpd.md.
 */
object TextesConfidentialite {

    data class Rubrique(val titre: String, val paragraphes: List<String>)

    const val TITRE = "Confidentialité"
    const val RESUME = "Vos données restent chez vous."

    val RUBRIQUES = listOf(
        Rubrique(
            "Pour qui",
            listOf(
                "Cocooning est une appli privée, pour votre couple seulement. Il n'y a ni publicité, ni traceur, ni statistiques.",
                "Le serveur est le vôtre : il est installé chez vous, en France.",
            ),
        ),
        Rubrique(
            "Sur ton téléphone",
            listOf(
                "Ton profil, tes messages, tes photos, les notes, le calendrier et tes réglages.",
                "Tout est chiffré sur le téléphone. Un code ou ton empreinte peut verrouiller l'appli.",
            ),
        ),
        Rubrique(
            "Sur le serveur",
            listOf(
                "Le serveur range des messages, des médias, des notes et une sauvegarde chiffrés par vos téléphones. Il ne peut pas les lire.",
                "Il sait seulement qui écrit à qui, quand, et la taille. Ton prénom n'y est pas.",
            ),
        ),
        Rubrique(
            "Le cycle",
            listOf(
                "Ce sont des données de santé. Elles restent sur le téléphone de madame. Le serveur n'en a que sa sauvegarde, chiffrée par sa phrase, qu'il ne peut pas lire.",
                "Monsieur ne reçoit que ce qu'elle choisit de partager. Elle peut tout couper, et tout effacer, à tout moment.",
            ),
        ),
        Rubrique(
            "Ce qui sort de chez vous",
            listOf(
                "Firebase (Google) ou ntfy reçoit un identifiant pour réveiller ton téléphone, jamais de contenu.",
                "Cloudflare transporte vos échanges chiffrés : il voit l'heure et la taille, pas le contenu.",
                "La recherche de GIF envoie seulement les mots tapés, par votre serveur.",
                "La carte d'une alerte S.O.S charge ses images chez OpenStreetMap. Le SMS de secours contient un lien Google Maps avec la position.",
            ),
        ),
        Rubrique(
            "Combien de temps",
            listOf(
                "Un message quitte le serveur dès que l'autre téléphone l'a reçu, et au plus tard après 30 jours.",
                "Un média est effacé 30 jours après sa réception. La sauvegarde est remplacée chaque jour.",
                "Les copies de secours du serveur sont gardées 14 jours.",
            ),
        ),
        Rubrique(
            "Tes droits",
            listOf(
                "Dans Réglages, « Mes données » te montre ce qui est gardé, l'exporte et l'efface.",
                "Effacer ton compte le retire du serveur tout de suite, puis vide ce téléphone.",
            ),
        ),
    )
}

/** Accord de madame avant le suivi de son cycle (ENF-RGPD-01). */
object TextesConsentement {
    const val TITRE = "Ton cycle"
    const val INTRO = "Ton suivi reste sur ton téléphone."
    const val ACCEPTER = "J'accepte"
    const val PLUS_TARD = "Pas maintenant"
    const val CARTE = "Ta vie privée"

    val POINTS = listOf(
        "Données de santé, rangées chiffrées",
        "Rien ne part sans ton accord",
        "Effaçable à tout moment",
    )

    val AIDE = listOf(
        "Tes règles, ton humeur et tes réponses au questionnaire sont des données de santé.",
        "Elles restent sur ce téléphone, chiffrées. Elles ne vont jamais sur le serveur, sauf dans ta sauvegarde, chiffrée par ta phrase.",
        "Ton partenaire ne voit que ce que tu choisis de partager, et rien par défaut.",
        "Tu peux tout effacer dans Réglages, « Mes données ».",
    )
}
