package fr.agdc.cocooning.protocole.media

import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/*
 * Chiffrement des médias (ENF-SEC-03, ADR 0003 section 5) : une clé AES-256 aléatoire par
 * fichier, transmise dans le message chiffré par Signal. Le serveur ne voit que ce blob.
 *
 * Construction STREAM (Hoang, Reyhanitabar, Rogaway, Vizár 2015), comme Tink :
 *
 *   blob    = entête || segment 0 || segment 1 || ... || segment n-1
 *   entête  = version (1 octet) || préfixe aléatoire (7 octets)
 *   segment = AES-256-GCM(clé, nonce, clair de 64 Kio au plus) : clair + étiquette de 16 octets
 *   nonce   = préfixe (7) || numéro du segment (4, gros-boutiste) || 1 si dernier, sinon 0 (1)
 *
 * Tous les segments sauf le dernier font exactement 64 Kio de clair. Un segment déplacé, retiré,
 * tronqué ou ajouté change son nonce et fait échouer l'étiquette : le blob est refusé. On chiffre
 * et déchiffre au fil de l'eau, et on relit n'importe quel segment seul (lecture d'une vidéo).
 */
object ChiffreurMedia {
    const val VERSION: Byte = 1
    const val TAILLE_CLE = 32
    const val TAILLE_SEGMENT = 64 * 1024
    const val TAILLE_ETIQUETTE = 16
    const val TAILLE_PREFIXE = 7
    const val TAILLE_ENTETE = 1 + TAILLE_PREFIXE
    const val TAILLE_SEGMENT_CHIFFRE = TAILLE_SEGMENT + TAILLE_ETIQUETTE

    private val aleatoire = SecureRandom()

    fun nouvelleCle(): ByteArray = ByteArray(TAILLE_CLE).also(aleatoire::nextBytes)

    /** Nombre de segments pour [clair] octets : au moins un, même vide. */
    fun nombreSegments(clair: Long): Long = maxOf(1L, (clair + TAILLE_SEGMENT - 1) / TAILLE_SEGMENT)

    fun tailleChiffree(clair: Long): Long {
        require(clair >= 0) { "Taille négative" }
        return TAILLE_ENTETE + clair + TAILLE_ETIQUETTE * nombreSegments(clair)
    }

    /** Taille du clair d'un blob de [chiffree] octets ; lève [MediaInvalide] si elle est impossible. */
    fun tailleClaire(chiffree: Long): Long {
        val corps = chiffree - TAILLE_ENTETE
        if (corps < TAILLE_ETIQUETTE) throw MediaInvalide("Blob trop court")
        val segments = (corps + TAILLE_SEGMENT_CHIFFRE - 1) / TAILLE_SEGMENT_CHIFFRE
        val dernier = corps - (segments - 1) * TAILLE_SEGMENT_CHIFFRE
        if (dernier < TAILLE_ETIQUETTE) throw MediaInvalide("Dernier segment tronqué")
        return corps - segments * TAILLE_ETIQUETTE
    }

    /** Ce que [chiffrer] a écrit : taille du blob et son empreinte SHA-256, vérifiée au téléchargement. */
    class Resultat(val taille: Long, val empreinte: ByteArray)

    /** Chiffre [entree] jusqu'à sa fin dans [sortie]. Ne ferme aucun des deux flux. */
    fun chiffrer(entree: InputStream, sortie: OutputStream, cle: ByteArray): Resultat {
        verifierCle(cle)
        val prefixe = ByteArray(TAILLE_PREFIXE).also(aleatoire::nextBytes)
        val empreinte = MessageDigest.getInstance("SHA-256")
        var taille = 0L
        fun ecrire(octets: ByteArray) {
            sortie.write(octets)
            empreinte.update(octets)
            taille += octets.size
        }
        ecrire(byteArrayOf(VERSION) + prefixe)
        var courant = lireSegment(entree)
        var numero = 0L
        while (true) {
            val suivant = if (courant.size == TAILLE_SEGMENT) lireSegment(entree) else ByteArray(0)
            val dernier = suivant.isEmpty()
            ecrire(chiffrerSegment(cle, prefixe, numero, dernier, courant))
            if (dernier) break
            courant = suivant
            numero++
        }
        return Resultat(taille, empreinte.digest())
    }

    /** Déchiffre un blob complet de [entree] dans [sortie] ; lève [MediaInvalide] au moindre défaut. */
    fun dechiffrer(entree: InputStream, sortie: OutputStream, cle: ByteArray) {
        verifierCle(cle)
        val prefixe = lireEntete(entree)
        var courant = lireExactement(entree, TAILLE_SEGMENT_CHIFFRE)
        var numero = 0L
        while (true) {
            if (courant.size < TAILLE_ETIQUETTE) throw MediaInvalide("Segment tronqué")
            val suivant = if (courant.size == TAILLE_SEGMENT_CHIFFRE) lireExactement(entree, TAILLE_SEGMENT_CHIFFRE) else ByteArray(0)
            val dernier = suivant.isEmpty()
            sortie.write(dechiffrerSegment(cle, prefixe, numero, dernier, courant))
            if (dernier) return
            courant = suivant
            numero++
        }
    }

    internal fun lireEntete(entree: InputStream): ByteArray {
        val entete = lireExactement(entree, TAILLE_ENTETE)
        if (entete.size != TAILLE_ENTETE) throw MediaInvalide("Entête tronqué")
        if (entete[0] != VERSION) throw MediaInvalide("Version de média inconnue : ${entete[0]}")
        return entete.copyOfRange(1, TAILLE_ENTETE)
    }

    internal fun chiffrerSegment(cle: ByteArray, prefixe: ByteArray, numero: Long, dernier: Boolean, clair: ByteArray): ByteArray =
        aes(Cipher.ENCRYPT_MODE, cle, nonce(prefixe, numero, dernier)).doFinal(clair)

    internal fun dechiffrerSegment(cle: ByteArray, prefixe: ByteArray, numero: Long, dernier: Boolean, chiffre: ByteArray): ByteArray =
        try {
            aes(Cipher.DECRYPT_MODE, cle, nonce(prefixe, numero, dernier)).doFinal(chiffre)
        } catch (e: GeneralSecurityException) {
            throw MediaInvalide("Segment $numero falsifié ou mal placé", e)
        }

    private fun aes(mode: Int, cle: ByteArray, nonce: ByteArray): Cipher =
        Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(cle, "AES"), GCMParameterSpec(TAILLE_ETIQUETTE * 8, nonce))
        }

    private fun nonce(prefixe: ByteArray, numero: Long, dernier: Boolean): ByteArray {
        require(numero in 0..0xFFFFFFFFL) { "Trop de segments" }
        return prefixe + byteArrayOf(
            (numero ushr 24).toByte(), (numero ushr 16).toByte(), (numero ushr 8).toByte(), numero.toByte(),
            if (dernier) 1 else 0,
        )
    }

    private fun verifierCle(cle: ByteArray) = require(cle.size == TAILLE_CLE) { "Clé de ${TAILLE_CLE} octets attendue" }

    private fun lireSegment(entree: InputStream) = lireExactement(entree, TAILLE_SEGMENT)

    /** Lit jusqu'à [n] octets ; moins seulement à la fin du flux. */
    private fun lireExactement(entree: InputStream, n: Int): ByteArray {
        val tampon = ByteArray(n)
        var lus = 0
        while (lus < n) {
            val r = entree.read(tampon, lus, n - lus)
            if (r < 0) break
            lus += r
        }
        return if (lus == n) tampon else tampon.copyOf(lus)
    }
}

/**
 * Lecture à n'importe quelle position du clair d'un blob chiffré posé sur le disque, sans le
 * déchiffrer en entier : sert au lecteur vidéo et vocal. Garde le dernier segment déchiffré.
 * Pas sûr entre plusieurs fils.
 */
class LecteurMediaChiffre(private val fichier: RandomAccessFile, private val cle: ByteArray) : AutoCloseable {
    private val tailleChiffree = fichier.length()
    private val prefixe: ByteArray
    private val segments: Long
    val tailleClaire: Long = ChiffreurMedia.tailleClaire(tailleChiffree)

    private var numeroEnCache = -1L
    private var enCache = ByteArray(0)

    init {
        val entete = ByteArray(ChiffreurMedia.TAILLE_ENTETE)
        fichier.seek(0)
        fichier.readFully(entete)
        prefixe = ChiffreurMedia.lireEntete(entete.inputStream())
        segments = ChiffreurMedia.nombreSegments(tailleClaire)
    }

    /**
     * Copie au plus [longueur] octets du clair à partir de [position] dans [destination] ; renvoie
     * le nombre copié, ou -1 à la fin.
     */
    fun lire(position: Long, destination: ByteArray, decalage: Int, longueur: Int): Int {
        if (position >= tailleClaire) return -1
        val numero = position / ChiffreurMedia.TAILLE_SEGMENT
        val segment = segment(numero)
        val dans = (position - numero * ChiffreurMedia.TAILLE_SEGMENT).toInt()
        val n = minOf(longueur, segment.size - dans)
        System.arraycopy(segment, dans, destination, decalage, n)
        return n
    }

    private fun segment(numero: Long): ByteArray {
        if (numero == numeroEnCache) return enCache
        val debut = ChiffreurMedia.TAILLE_ENTETE + numero * ChiffreurMedia.TAILLE_SEGMENT_CHIFFRE
        val taille = minOf(ChiffreurMedia.TAILLE_SEGMENT_CHIFFRE.toLong(), tailleChiffree - debut).toInt()
        val chiffre = ByteArray(taille)
        fichier.seek(debut)
        try {
            fichier.readFully(chiffre)
        } catch (e: EOFException) {
            throw MediaInvalide("Blob tronqué", e)
        }
        enCache = ChiffreurMedia.dechiffrerSegment(cle, prefixe, numero, numero == segments - 1, chiffre)
        numeroEnCache = numero
        return enCache
    }

    override fun close() = fichier.close()
}

class MediaInvalide(message: String, cause: Throwable? = null) : Exception(message, cause)
