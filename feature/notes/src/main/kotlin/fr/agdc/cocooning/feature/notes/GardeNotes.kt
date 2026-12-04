package fr.agdc.cocooning.feature.notes

/**
 * Le code de l'appli, qui ouvre les notes verrouillées. Fourni par l'appli ; sans lui (aperçus,
 * tests), une note verrouillée ne s'ouvre pas.
 */
interface GardeNotes {
    /** Vrai si un code d'appli existe sur ce téléphone. */
    val disponible: Boolean

    /** Vrai si [code] est le bon. Les essais ratés comptent comme pour le verrou de l'appli. */
    suspend fun essayer(code: String): Boolean
}
