package fr.agdc.cocooning.feature.notes

import fr.agdc.cocooning.core.notes.domaine.PieceJointe
import kotlinx.coroutines.flow.StateFlow

/**
 * Les notes vocales des notes, branchées par l'appli (micro, chiffrement, envoi, lecture).
 * Sans elles (aperçus, tests), le bouton micro n'apparaît pas.
 *
 * La permission RECORD_AUDIO doit être accordée avant [demarrer].
 */
interface VocauxNotes {
    /** Commence à enregistrer ; faux si le micro est indisponible. */
    fun demarrer(): Boolean

    /** Niveau du micro depuis l'appel précédent, de 0 à 1. */
    fun niveau(): Float

    /** Durée de l'enregistrement en cours, en millisecondes. */
    val duree: Long

    /** Arrête et chiffre l'enregistrement ; null s'il est trop court ou a échoué. */
    suspend fun terminer(): PieceJointe?

    /** Abandonne l'enregistrement en cours. */
    fun annuler()

    /** Média en cours de lecture, null quand rien ne joue. */
    val lecture: StateFlow<String?>

    /** Lit [piece] (téléchargée au besoin) ; arrête la lecture précédente. */
    suspend fun lire(piece: PieceJointe)

    fun arreter()

    /**
     * Texte tiré du vocal sur ce téléphone, sans rien envoyer ; null si la transcription n'est
     * pas possible ici ou n'a rien entendu.
     */
    suspend fun transcrire(piece: PieceJointe): String? = null
}
