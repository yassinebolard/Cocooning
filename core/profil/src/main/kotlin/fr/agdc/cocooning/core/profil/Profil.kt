package fr.agdc.cocooning.core.profil

import kotlinx.serialization.Serializable

/** Sexe déclaré au premier lancement (EF-ONB-02) : il décide des écrans du cycle (EF-ONB-07). */
@Serializable
enum class Sexe { Femme, Homme }

/**
 * Profil d'un membre de l'espace.
 *
 * @param couleur code de [CouleurProfil], nul si aucune n'a été choisie (EF-CPT-05).
 * @param photo empreinte de la photo de profil ([empreintePhoto]) ; la photo est dans [PhotosProfils].
 */
@Serializable
data class Profil(val prenom: String, val sexe: Sexe, val couleur: String? = null, val photo: String? = null) {
    val couleurProfil: CouleurProfil? get() = CouleurProfil.depuisCode(couleur)
}

/** Règles de saisie du prénom (EF-ONB-02). */
object Prenom {
    const val MAX = 30

    /** Espaces retirés au début et à la fin, espaces multiples réduits à un seul. */
    fun normaliser(saisie: String): String = saisie.trim().replace(Regex("\\s+"), " ")

    /** Nul si le prénom normalisé est acceptable, sinon le message à afficher. */
    fun erreur(saisie: String): String? {
        val prenom = normaliser(saisie)
        return when {
            prenom.isEmpty() -> "Écris ton prénom"
            prenom.length > MAX -> "Pas plus de $MAX caractères"
            else -> null
        }
    }
}

/**
 * Accord d'un libellé au sexe de la personne dont on parle : « fatiguée » pour Alex, « fatigué »
 * pour son mari. Sexe inconnu (profil pas encore reçu) : forme épicène « fatigué·e ».
 */
fun accorder(feminin: String, masculin: String, sexe: Sexe?): String = when (sexe) {
    Sexe.Femme -> feminin
    Sexe.Homme -> masculin
    null -> when {
        feminin == masculin -> feminin
        feminin == masculin + "e" -> "$masculin·e"
        else -> "$masculin ou $feminin"
    }
}
