package fr.agdc.cocooning.di

import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import fr.agdc.cocooning.core.medias.MediaPrepare
import fr.agdc.cocooning.core.medias.PreparateurMedias
import fr.agdc.cocooning.core.messagerie.domaine.TypeMedia
import fr.agdc.cocooning.core.notes.domaine.Dessin
import fr.agdc.cocooning.core.notes.domaine.PieceJointe
import fr.agdc.cocooning.core.notes.medias.EtatDistant
import fr.agdc.cocooning.core.notes.medias.MediasNotes
import fr.agdc.cocooning.core.notes.medias.ServeurMedias
import fr.agdc.cocooning.core.reseau.ErreurReseau
import fr.agdc.cocooning.core.reseau.Synchroniseur
import fr.agdc.cocooning.feature.notes.ImagesNotes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Base64

/** Les médias des notes passent par le [Synchroniseur] (jeton, appels l'un après l'autre). */
class ServeurMediasSynchroniseur(private val synchroniseur: Synchroniseur) : ServeurMedias {
    override suspend fun creer(id: String, taille: Long) {
        try {
            synchroniseur.creerMediaNote(id, taille)
        } catch (e: ErreurReseau.Http) {
            // Déjà créé lors d'un envoi coupé : on reprend celui-là.
            if (e.statut != 409) throw e
        }
    }

    override suspend fun etat(id: String): EtatDistant? = try {
        synchroniseur.etatMediaNote(id).let { EtatDistant(it.taille, it.tailleMorceau, it.morceauxRecus, it.termine) }
    } catch (e: ErreurReseau.Http) {
        if (e.statut != 404) throw e
        null
    }

    override suspend fun envoyer(id: String, numero: Int, octets: ByteArray) {
        synchroniseur.envoyerMorceauNote(id, numero, octets)
    }

    override suspend fun terminer(id: String) {
        synchroniseur.terminerMediaNote(id)
    }

    override suspend fun telecharger(id: String, numero: Int): ByteArray = synchroniseur.telechargerMorceauNote(id, numero)

    override suspend fun supprimer(id: String) {
        try {
            synchroniseur.supprimerMediaNote(id)
        } catch (e: ErreurReseau.Http) {
            if (e.statut != 404) throw e
        }
    }
}

/**
 * Images des notes : compressées comme dans la messagerie (WebP, 2560 px, sans EXIF), chiffrées
 * par leur propre clé dans le dossier des médias des notes, puis envoyées à la synchro. Les
 * images déchiffrées ne vivent qu'en mémoire, dans un petit cache.
 */
class ImagesNotesApp(
    private val preparateur: PreparateurMedias,
    private val medias: MediasNotes,
    private val demanderSynchro: () -> Unit,
) : ImagesNotes {
    private val cache = object : LruCache<String, ImageBitmap>(32 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    override suspend fun preparer(uri: Uri): PieceJointe? {
        val pret = preparateur.preparer(uri) as? MediaPrepare.Pret ?: return null
        val p = pret.piece
        if (p.type != TypeMedia.Image) {
            medias.fichier(p.fichier).delete()
            return null
        }
        medias.aEnvoyer(p.fichier)
        demanderSynchro()
        return PieceJointe(
            media = p.fichier,
            cle = Base64.getEncoder().encodeToString(p.cle),
            empreinte = p.empreinte.joinToString("") { "%02x".format(it) },
            type = p.mime,
            taille = p.taille,
            largeur = p.largeur.takeIf { it > 0 },
            hauteur = p.hauteur.takeIf { it > 0 },
        )
    }

    override suspend fun enregistrerDessin(dessin: Dessin, png: ByteArray, largeur: Int, hauteur: Int): PieceJointe {
        val image = medias.ajouter(png, "image/png", largeur, hauteur)
        return medias.ajouter(dessin.encoder(), Dessin.TYPE, largeur, hauteur, vignette = image).also { demanderSynchro() }
    }

    override suspend fun lireDessin(piece: PieceJointe): Dessin? = medias.lire(piece)?.let(Dessin::decoder)

    override suspend fun oublier(piece: PieceJointe) = medias.oublier(piece)

    override suspend fun image(piece: PieceJointe, cote: Int): ImageBitmap? {
        val cle = "${piece.media}@$cote"
        cache.get(cle)?.let { return it }
        val octets = medias.lire(piece) ?: return null
        return withContext(Dispatchers.Default) {
            val bornes = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(octets, 0, octets.size, bornes)
            var reduction = 1
            while (maxOf(bornes.outWidth, bornes.outHeight) / (reduction * 2) >= cote) reduction *= 2
            BitmapFactory.decodeByteArray(octets, 0, octets.size, BitmapFactory.Options().apply { inSampleSize = reduction })
                ?.asImageBitmap()
                ?.also { cache.put(cle, it) }
        }
    }
}
