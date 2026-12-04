package fr.agdc.cocooning.feature.notes

import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import fr.agdc.cocooning.core.notes.domaine.Dessin
import fr.agdc.cocooning.core.notes.domaine.PieceJointe

/**
 * Les images des notes, branchées par l'appli (compression, chiffrement, envoi et cache).
 * Sans elles (aperçus, tests), les blocs image s'affichent sans contenu.
 */
interface ImagesNotes {
    /** Compresse et chiffre l'image choisie ; null si elle est illisible ou trop grosse. */
    suspend fun preparer(uri: Uri): PieceJointe?

    /** L'image réduite à [cote] pixels sur le grand côté ; null tant qu'elle n'est pas arrivée. */
    suspend fun image(piece: PieceJointe, cote: Int): ImageBitmap?

    /** Chiffre le dessin (ses traits) et son image [png] ; ils partiront à la synchro. */
    suspend fun enregistrerDessin(dessin: Dessin, png: ByteArray, largeur: Int, hauteur: Int): PieceJointe

    /** Les traits d'un dessin, pour le reprendre ; null tant qu'il n'est pas arrivé. */
    suspend fun lireDessin(piece: PieceJointe): Dessin?

    /** [piece] est remplacée : supprimée du serveur quand plus rien ne la cite. */
    suspend fun oublier(piece: PieceJointe)
}
