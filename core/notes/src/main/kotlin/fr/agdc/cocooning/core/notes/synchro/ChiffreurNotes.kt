package fr.agdc.cocooning.core.notes.synchro

import fr.agdc.cocooning.core.notes.domaine.ObjetCarnet
import fr.agdc.cocooning.core.notes.domaine.ancien.DocumentNoteV1
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Trousseau des clés de couple (ENF-SEC-01) : des clés AES-256 partagées par les deux membres,
 * transmises de l'un à l'autre par un message Signal. Si les deux téléphones en ont créé une
 * chacun avant de se connaître, ils finissent par avoir les deux ; tous chiffrent alors avec la
 * même, celle au plus petit identifiant, et gardent l'autre pour relire les anciennes versions.
 */
class TrousseauCouple(val cles: Map<String, ByteArray>) {
    init {
        require(cles.values.all { it.size == TAILLE_CLE }) { "Une clé de couple fait 32 octets" }
    }

    /** La clé qui chiffre, ou null tant que le trousseau est vide. */
    val active: Pair<String, ByteArray>? get() = cles.minByOrNull { it.key }?.toPair()

    /** Le trousseau augmenté de [autres] : vrai en second si une clé était nouvelle. */
    fun avec(autres: Map<String, ByteArray>): Pair<TrousseauCouple, Boolean> {
        val nouvelles = autres.filterKeys { it !in cles }.filterValues { it.size == TAILLE_CLE }
        return if (nouvelles.isEmpty()) this to false else TrousseauCouple(cles + nouvelles) to true
    }

    companion object {
        const val TAILLE_CLE = 32
        private val aleatoire = SecureRandom()

        /** Une clé neuve, avec un identifiant aléatoire. */
        fun nouvelleCle(): Pair<String, ByteArray> {
            val id = ByteArray(16).also(aleatoire::nextBytes).joinToString("") { "%02x".format(it) }
            return id to ByteArray(TAILLE_CLE).also(aleatoire::nextBytes)
        }
    }
}

/**
 * Chiffrement des documents partagés pour le serveur (notes, évènements du calendrier) :
 * AES-256-GCM avec la clé de couple active, nonce aléatoire de 96 bits. Les données associées
 * lient le chiffré à son usage ([contexte]), à l'espace et au document : le serveur ne peut pas
 * faire passer une note pour une autre, ni une note pour un évènement.
 *
 * Format : version (1 octet), longueur puis identifiant de la clé, nonce (12 octets), chiffré.
 */
open class ChiffreurCouple<T>(
    private val contexte: String,
    private val espace: String,
    private val serialiseur: KSerializer<T>,
    private val idDe: (T) -> String,
    private val trousseau: suspend () -> TrousseauCouple,
) {
    suspend fun pretAChiffrer(): Boolean = trousseau().active != null

    suspend fun chiffrer(document: T): ByteArray {
        val (idCle, cle) = checkNotNull(trousseau().active) { "Aucune clé de couple" }
        val nonce = ByteArray(TAILLE_NONCE).also(aleatoire::nextBytes)
        val clair = json.encodeToString(serialiseur, document).toByteArray(Charsets.UTF_8)
        val chiffre = Cipher.getInstance(ALGO).run {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(cle, "AES"), GCMParameterSpec(128, nonce))
            updateAAD(associees(idDe(document)))
            doFinal(clair)
        }
        val id = idCle.toByteArray(Charsets.UTF_8)
        return ByteBuffer.allocate(2 + id.size + TAILLE_NONCE + chiffre.size)
            .put(VERSION).put(id.size.toByte()).put(id).put(nonce).put(chiffre).array()
    }

    /** Le document, ou null si la clé manque encore ou si les octets ont été altérés. */
    suspend fun dechiffrer(idDocument: String, octets: ByteArray): T? = runCatching {
        val tampon = ByteBuffer.wrap(octets)
        require(tampon.get() == VERSION)
        val id = ByteArray(tampon.get().toInt() and 0xFF).also(tampon::get).toString(Charsets.UTF_8)
        val cle = trousseau().cles[id] ?: return null
        val nonce = ByteArray(TAILLE_NONCE).also(tampon::get)
        val chiffre = ByteArray(tampon.remaining()).also(tampon::get)
        val clair = Cipher.getInstance(ALGO).run {
            init(Cipher.DECRYPT_MODE, SecretKeySpec(cle, "AES"), GCMParameterSpec(128, nonce))
            updateAAD(associees(idDocument))
            doFinal(chiffre)
        }
        json.decodeFromString(serialiseur, clair.toString(Charsets.UTF_8)).takeIf { idDe(it) == idDocument }
    }.getOrNull()

    private fun associees(idDocument: String) = "$contexte|$espace|$idDocument".toByteArray(Charsets.UTF_8)

    private companion object {
        const val VERSION: Byte = 1
        const val TAILLE_NONCE = 12
        const val ALGO = "AES/GCM/NoPadding"
        val aleatoire = SecureRandom()
        val json = Json { ignoreUnknownKeys = true }
    }
}

/**
 * Chiffrement des notes du format 1 (données associées « cocooning-note-v1 », inchangées) :
 * seulement pour relire l'ancienne table pendant la transition.
 */
class ChiffreurNotes(espace: String, trousseau: suspend () -> TrousseauCouple) :
    ChiffreurCouple<DocumentNoteV1>("cocooning-note-v1", espace, DocumentNoteV1.serializer(), DocumentNoteV1::id, trousseau)

/** Chiffrement du carnet au format 2, notes et dossiers (données associées « cocooning-carnet-v2 »). */
class ChiffreurCarnet(espace: String, trousseau: suspend () -> TrousseauCouple) :
    ChiffreurCouple<ObjetCarnet>("cocooning-carnet-v2", espace, ObjetCarnet.serializer(), ObjetCarnet::id, trousseau)
