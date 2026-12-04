package fr.agdc.cocooning.core.notes.medias

import fr.agdc.cocooning.core.notes.domaine.DocumentNote
import fr.agdc.cocooning.core.notes.domaine.PieceJointe
import fr.agdc.cocooning.protocole.media.ChiffreurMedia
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.Base64
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException

/** Ce que le serveur dit d'un média ; null quand il ne le connaît pas (jamais envoyé, ou supprimé). */
data class EtatDistant(val taille: Long, val tailleMorceau: Int, val recus: List<Int>, val termine: Boolean)

/** Les appels au serveur dont les médias des notes ont besoin (branchés sur le synchroniseur). */
interface ServeurMedias {
    suspend fun creer(id: String, taille: Long)
    suspend fun etat(id: String): EtatDistant?
    suspend fun envoyer(id: String, numero: Int, octets: ByteArray)
    suspend fun terminer(id: String)
    suspend fun telecharger(id: String, numero: Int): ByteArray

    /** Sans effet si le serveur ne le connaît déjà plus. */
    suspend fun supprimer(id: String)
}

/**
 * Images (puis dessins et vocaux) des notes, ADR 0006. Chaque fichier est chiffré par sa propre
 * clé, rangée dans la note ; le serveur le garde tant que la note le cite.
 *
 * Le téléphone choisit l'identifiant : le bloc entre dans la note tout de suite, même hors ligne,
 * et le fichier part à la synchro suivante. Un fichier pas encore arrivé s'affiche « en attente »
 * chez l'autre, qui réessaie plus tard. Le blob téléchargé est vérifié par son empreinte.
 *
 * Dans [dossier] : `<id>` le blob chiffré, `<id>.envoi` s'il reste à envoyer, `<id>.part` un
 * téléchargement en cours, et `supprimes` la liste des médias déjà supprimés du serveur.
 */
class MediasNotes(
    private val dossier: File,
    private val serveur: ServeurMedias,
    private val contexte: CoroutineDispatcher = Dispatchers.IO,
) {
    private val verrou = Mutex()

    fun fichier(id: String) = File(dossier, id)

    /** Le blob de [id] vient d'être chiffré dans [dossier] : il partira à la prochaine synchro. */
    suspend fun aEnvoyer(id: String) = withContext(contexte) {
        dossier.mkdirs()
        File(dossier, "$id$ENVOI").createNewFile()
    }

    /**
     * Chiffre [clair] par une clé neuve sous un identifiant neuf, le met en attente d'envoi et
     * renvoie sa pièce jointe (dessin et son image, ou tout média déjà préparé en mémoire).
     */
    suspend fun ajouter(clair: ByteArray, type: String, largeur: Int? = null, hauteur: Int? = null, vignette: PieceJointe? = null): PieceJointe =
        withContext(contexte) {
            dossier.mkdirs()
            val id = UUID.randomUUID().toString()
            val cle = ChiffreurMedia.nouvelleCle()
            val blob = fichier(id)
            val resultat = blob.outputStream().buffered().use { ChiffreurMedia.chiffrer(clair.inputStream(), it, cle) }
            File(dossier, "$id$ENVOI").createNewFile()
            PieceJointe(
                media = id,
                cle = Base64.getEncoder().encodeToString(cle),
                empreinte = resultat.empreinte.joinToString("") { "%02x".format(it) },
                type = type,
                taille = resultat.taille,
                largeur = largeur,
                hauteur = hauteur,
                vignette = vignette,
            )
        }

    /** [piece] a été remplacée (dessin repris) : à supprimer au prochain ménage si plus rien ne la cite. */
    suspend fun oublier(piece: PieceJointe) = withContext(contexte) {
        dossier.mkdirs()
        listOfNotNull(piece.media, piece.vignette?.media).forEach { File(dossier, "$it$OUBLI").createNewFile() }
    }

    /** Envoie ce qui attend ; s'arrête à la première erreur (hors ligne...), reprise la fois suivante. */
    suspend fun envoyer() = verrou.withLock {
        val enAttente = withContext(contexte) { dossier.listFiles { f -> f.name.endsWith(ENVOI) }.orEmpty().toList() }
        for (marque in enAttente) {
            val id = marque.name.removeSuffix(ENVOI)
            val blob = fichier(id)
            if (!blob.isFile) {
                marque.delete()
                continue
            }
            try {
                envoyerUn(id, blob)
                withContext(contexte) { marque.delete() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return@withLock
            }
        }
    }

    private suspend fun envoyerUn(id: String, blob: File) {
        val taille = blob.length()
        val etat = serveur.etat(id) ?: run {
            serveur.creer(id, taille)
            checkNotNull(serveur.etat(id))
        }
        if (etat.termine) return
        val nombre = ((taille + etat.tailleMorceau - 1) / etat.tailleMorceau).toInt()
        RandomAccessFile(blob, "r").use { acces ->
            for (numero in 0 until nombre) {
                if (numero in etat.recus) continue
                val debut = numero.toLong() * etat.tailleMorceau
                val octets = ByteArray(minOf(etat.tailleMorceau.toLong(), taille - debut).toInt())
                withContext(contexte) {
                    acces.seek(debut)
                    acces.readFully(octets)
                }
                serveur.envoyer(id, numero, octets)
            }
        }
        serveur.terminer(id)
    }

    /**
     * Le blob de [piece] sur le téléphone, téléchargé au besoin ; null s'il n'est pas (encore)
     * sur le serveur, si le réseau manque, ou s'il a été falsifié.
     */
    suspend fun disponible(piece: PieceJointe): File? = verrou.withLock {
        val blob = fichier(piece.media)
        if (blob.isFile && blob.length() == piece.taille) return@withLock blob
        try {
            telecharger(piece, blob)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    private suspend fun telecharger(piece: PieceJointe, blob: File): File? {
        val etat = serveur.etat(piece.media) ?: return null
        if (!etat.termine || etat.taille != piece.taille) return null
        dossier.mkdirs()
        val partiel = File(dossier, piece.media + PARTIEL)
        val nombre = ((piece.taille + etat.tailleMorceau - 1) / etat.tailleMorceau).toInt()
        val dejaLus = if (partiel.isFile) (partiel.length() / etat.tailleMorceau).toInt().coerceAtMost(nombre) else 0
        RandomAccessFile(partiel, "rw").use { acces ->
            withContext(contexte) { acces.setLength(dejaLus.toLong() * etat.tailleMorceau) }
            for (numero in dejaLus until nombre) {
                val octets = serveur.telecharger(piece.media, numero)
                withContext(contexte) {
                    acces.seek(numero.toLong() * etat.tailleMorceau)
                    acces.write(octets)
                }
            }
        }
        return withContext(contexte) {
            if (empreinte(partiel) != piece.empreinte.lowercase()) {
                partiel.delete()
                null
            } else {
                partiel.renameTo(blob)
                blob
            }
        }
    }

    /** Le contenu en clair de [piece], ou null s'il n'est pas disponible. Reste en mémoire seulement. */
    suspend fun lire(piece: PieceJointe): ByteArray? {
        val blob = disponible(piece) ?: return null
        return withContext(contexte) {
            try {
                ByteArrayOutputStream().also { sortie ->
                    blob.inputStream().buffered().use { ChiffreurMedia.dechiffrer(it, sortie, Base64.getDecoder().decode(piece.cle)) }
                }.toByteArray()
            } catch (e: Exception) {
                null
            }
        }
    }

    /**
     * Après la synchro : supprime du serveur et du téléphone les médias des blocs retirés et des
     * notes supprimées pour de bon (une fois par téléphone), et les fichiers locaux qu'aucune
     * note ne cite plus depuis [delaiOrphelin] (image ajoutée puis retirée avant l'enregistrement).
     */
    suspend fun menage(notes: List<DocumentNote>, maintenant: Long = System.currentTimeMillis(), delaiOrphelin: Long = UN_JOUR) = verrou.withLock {
        val cites = mutableSetOf<String>()
        val retires = mutableSetOf<String>()
        for (note in notes) {
            for (bloc in note.blocs.values) {
                val piece = bloc.piece?.valeur ?: continue
                val ids = listOfNotNull(piece.media, piece.vignette?.media)
                if (note.supprimee.valeur || bloc.supprime.valeur) retires += ids else cites += ids
            }
        }
        retires -= cites
        val journal = File(dossier, SUPPRIMES)
        val dejaFaits = withContext(contexte) { if (journal.isFile) journal.readLines().toMutableSet() else mutableSetOf() }
        val locaux = withContext(contexte) { dossier.listFiles().orEmpty().filter { it.isFile && '.' !in it.name && it.name != SUPPRIMES } }
        val oublies = withContext(contexte) { dossier.listFiles { f -> f.name.endsWith(OUBLI) }.orEmpty().map { it.name.removeSuffix(OUBLI) } }
        retires += oublies.filterNot { it in cites }
        val orphelins = locaux.filter { it.name !in cites && it.name !in retires && maintenant - it.lastModified() > delaiOrphelin }.map { it.name }
        for (id in (retires + orphelins) - dejaFaits) {
            try {
                serveur.supprimer(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                break
            }
            dejaFaits += id
            withContext(contexte) {
                fichier(id).delete()
                File(dossier, "$id$ENVOI").delete()
                File(dossier, "$id$PARTIEL").delete()
                File(dossier, "$id$OUBLI").delete()
            }
        }
        withContext(contexte) {
            dossier.mkdirs()
            journal.writeText(dejaFaits.joinToString("\n"))
        }
    }

    companion object {
        private const val ENVOI = ".envoi"
        private const val PARTIEL = ".part"
        private const val OUBLI = ".oubli"
        private const val SUPPRIMES = "supprimes"
        const val UN_JOUR = 24 * 60 * 60 * 1000L

        fun empreinte(fichier: File): String {
            val sha = MessageDigest.getInstance("SHA-256")
            fichier.inputStream().use { entree ->
                val tampon = ByteArray(64 * 1024)
                while (true) {
                    val n = entree.read(tampon)
                    if (n < 0) break
                    sha.update(tampon, 0, n)
                }
            }
            return sha.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
