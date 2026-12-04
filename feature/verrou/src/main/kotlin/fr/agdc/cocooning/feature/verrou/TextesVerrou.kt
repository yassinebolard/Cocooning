package fr.agdc.cocooning.feature.verrou

import fr.agdc.cocooning.feature.verrou.domaine.RegleVerrou
import fr.agdc.cocooning.feature.verrou.domaine.RefusCode
import fr.agdc.cocooning.feature.verrou.domaine.ReglagesVerrou

/** Textes du verrou : courts à l'écran, les explications derrière le « ? » (interface allégée). */
object TextesVerrou {
    const val OUVRIR = "Ouvrir"
    const val VERIFICATION = "Vérification…"
    const val OUBLI = "Code oublié ?"
    const val CODE = "Code"
    const val EMPREINTE = "Empreinte"
    const val EFFACER = "Effacer"
    const val TITRE_INVITE = "Ouvrir Cocooning"
    const val TROP_D_ESSAIS = "Trop d'essais"
    const val EMPREINTE_COUPEE = "Empreinte coupée, utilise ton code"
    const val EMPREINTE_REFUSEE = "Empreinte refusée"
    const val EMPREINTE_INDISPONIBLE = "Empreinte indisponible"
    const val NOUVEAU_CODE = "Nouveau code"
    const val CODE_ACTUEL = "Code actuel"
    const val PHRASE = "Phrase de sauvegarde"

    const val VERROUILLER = "Verrouiller"
    const val DELAI = "Après"
    const val CHANGER_CODE = "Changer le code"
    const val TITRE_REGLAGES = "Verrouillage"

    val AIDE = listOf(
        "Cocooning se verrouille quand tu ne l'utilises plus pendant le délai choisi, et quand le téléphone redémarre.",
        "Redémarrage : seulement quand le téléphone redémarre, jamais par inactivité.",
        "Ton empreinte l'ouvre ; ton code marche toujours, même si l'empreinte échoue.",
        "Le bouton S.O.S reste sur l'écran du verrou, et une alerte reçue s'affiche toujours.",
        "Code oublié : ta phrase de sauvegarde permet d'en choisir un autre.",
        "Une empreinte ajoutée au téléphone coupe l'empreinte dans Cocooning jusqu'à ton prochain code.",
    )

    fun faux(essaisLibres: Int): String = if (essaisLibres > 0) "Code faux" else "Code faux, attente au prochain"

    fun attendre(millisecondes: Long): String {
        val secondes = (millisecondes + 999) / 1_000
        return if (secondes < 60) "Réessaie dans $secondes s" else "Réessaie dans ${(secondes + 59) / 60} min"
    }

    fun chiffresTapes(n: Int): String = when (n) {
        0 -> "Aucun chiffre"
        1 -> "1 chiffre"
        else -> "$n chiffres"
    }

    fun delai(secondes: Int): String = when {
        secondes == RegleVerrou.AU_REDEMARRAGE -> "Redémarrage"
        secondes < 60 -> "$secondes s"
        secondes < 3600 -> "${secondes / 60} min"
        else -> "${secondes / 3600} h"
    }

    /** Valeur montrée dans la ligne Réglages > Verrouillage. */
    fun resume(reglages: ReglagesVerrou): String = if (reglages.actif) delai(reglages.delaiSecondes) else "Coupé"

    fun refus(refus: RefusCode): String = when (refus) {
        RefusCode.Longueur -> "${RegleVerrou.CODE_MIN} à ${RegleVerrou.CODE_MAX} chiffres"
        RefusCode.PasQueDesChiffres -> "Chiffres seulement"
        RefusCode.TropSimple -> "Trop simple"
        RefusCode.PareilQueSos -> "Pas ton code S.O.S"
        RefusCode.Differents -> "Codes différents"
    }
}
