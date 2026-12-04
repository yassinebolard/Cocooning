package fr.agdc.cocooning.core.securite.sauvegarde

import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Coût de la dérivation Argon2id. Écrit dans chaque fichier, pour pouvoir le relever plus tard. */
data class ParametresArgon2(val memoireKio: Int, val iterations: Int, val parallelisme: Int) {
    companion object {
        /** 64 Mio, 3 passes : deuxième recommandation de la RFC 9106, de l'ordre d'une seconde sur le S25+. */
        val PAR_DEFAUT = ParametresArgon2(memoireKio = 64 * 1024, iterations = 3, parallelisme = 1)

        /**
         * Code du verrou de l'appli : 19 Mio, 2 passes, le minimum de l'OWASP pour Argon2id. Assez
         * rapide pour chaque ouverture, même sur l'OPPO de 2022 ; le nombre d'essais limité et le
         * Keystore qui chiffre les préférences font le reste.
         */
        val CODE_VERROU = ParametresArgon2(memoireKio = 19 * 1024, iterations = 2, parallelisme = 1)

        // Bornes à la lecture : un fichier piégé ne doit pas pouvoir épuiser la mémoire du téléphone.
        internal const val MEMOIRE_MAX_KIO = 256 * 1024
        internal const val ITERATIONS_MAX = 20
        internal const val PARALLELISME_MAX = 8

        internal fun valides(p: ParametresArgon2): Boolean =
            p.memoireKio in 8 * p.parallelisme..MEMOIRE_MAX_KIO &&
                p.iterations in 1..ITERATIONS_MAX &&
                p.parallelisme in 1..PARALLELISME_MAX
    }
}

/** Contenu en clair d'une sauvegarde : des entrées nommées (phrases de passe, bases, préférences). */
class ContenuSauvegarde(val entrees: Map<String, ByteArray>) {
    operator fun get(nom: String): ByteArray? = entrees[nom]
}

/**
 * Clé de sauvegarde dérivée une seule fois de la phrase, pour la sauvegarde quotidienne sans
 * redemander la phrase (EF-CPT-08). Un fichier scellé avec elle s'ouvre avec la phrase, comme un
 * export : son [sel] et ses [parametres] sont écrits dans l'en-tête.
 */
class CleDerivee(val cle: ByteArray, val sel: ByteArray, val parametres: ParametresArgon2) {
    /** Forme rangée dans les préférences chiffrées : paramètres, sel, clé. */
    fun encoder(): ByteArray {
        val flux = ByteArrayOutputStream()
        DataOutputStream(flux).apply {
            writeInt(parametres.memoireKio)
            writeInt(parametres.iterations)
            writeByte(parametres.parallelisme)
            writeByte(sel.size); write(sel)
            writeByte(cle.size); write(cle)
            flush()
        }
        return flux.toByteArray()
    }

    companion object {
        /** Nul si les octets ne sont pas une clé rangée par [encoder]. */
        fun decoder(octets: ByteArray): CleDerivee? = try {
            val e = DataInputStream(octets.inputStream())
            val p = ParametresArgon2(e.readInt(), e.readInt(), e.readByte().toInt())
            val sel = ByteArray(e.readUnsignedByte()).also(e::readFully)
            val cle = ByteArray(e.readUnsignedByte()).also(e::readFully)
            if (sel.size == 16 && cle.size == 32 && ParametresArgon2.valides(p)) CleDerivee(cle, sel, p) else null
        } catch (e: EOFException) {
            null
        }
    }
}

sealed class EchecOuverture(message: String) : Exception(message) {
    /** Mauvaise phrase, ou fichier modifié : GCM ne permet pas de distinguer les deux. */
    class PhraseIncorrecte : EchecOuverture("Phrase de récupération incorrecte ou fichier modifié")

    class FichierIllisible(raison: String) : EchecOuverture(raison)
}

/**
 * Fichier de sauvegarde chiffré par la phrase de récupération (EF-CPT-08).
 *
 * Clé AES-256 dérivée de la phrase normalisée par Argon2id (sel aléatoire de 16 octets), puis
 * AES-256-GCM sur le contenu. L'en-tête entier (format, paramètres, sel, nonce) est authentifié :
 * baisser le coût dans un fichier pour accélérer une attaque le rend illisible.
 *
 * Le même format part chaque jour vers le serveur Cocooning, qui ne peut pas le lire : la clé,
 * dérivée une fois ([deriverCle]), reste sur le téléphone et le fichier s'ouvre avec la phrase.
 *
 * Format : `COCOSAV` + version (1) + algorithme (1 = Argon2id) + mémoire (Kio, int) + passes (int)
 * + parallélisme (octet) + sel (longueur, octets) + nonce (longueur, octets) + contenu chiffré.
 * Variante de transfert direct ([scellerPourTransfert], EF-CPT-09) : algorithme 2, clé aléatoire
 * de 32 octets donnée par le QR code, puis nonce et contenu chiffré.
 */
object SauvegardeChiffree {

    private val MAGIQUE = "COCOSAV".toByteArray(Charsets.US_ASCII)
    private const val VERSION: Byte = 1
    private const val ALGO_ARGON2ID: Byte = 1
    private const val ALGO_CLE_BRUTE: Byte = 2
    private const val TAILLE_SEL = 16
    private const val TAILLE_NONCE = 12
    const val TAILLE_CLE = 32
    private const val ENTREES_MAX = 1_000

    /** Sel fixe du [localisateur], propre à cet usage : jamais celui d'un fichier. */
    private val SEL_LOCALISATEUR: ByteArray = MessageDigest.getInstance("SHA-256")
        .digest("cocooning/sauvegarde/localisateur/v1".toByteArray(Charsets.US_ASCII))
        .copyOf(TAILLE_SEL)

    /**
     * Vrai si [debut] commence comme une sauvegarde Cocooning. Ne vérifie ni la phrase ni
     * l'intégrité : sert seulement à refuser tout de suite un fichier choisi par erreur.
     */
    fun estUneSauvegarde(debut: ByteArray): Boolean =
        debut.size >= MAGIQUE.size && debut.copyOfRange(0, MAGIQUE.size).contentEquals(MAGIQUE)

    fun sceller(
        contenu: ContenuSauvegarde,
        phrase: CharSequence,
        parametres: ParametresArgon2 = ParametresArgon2.PAR_DEFAUT,
        aleatoire: SecureRandom = SecureRandom(),
    ): ByteArray {
        val cle = deriverCle(phrase, parametres, aleatoire)
        try {
            return scellerAvecCle(contenu, cle, aleatoire)
        } finally {
            cle.cle.fill(0)
        }
    }

    /** Dérive la clé de [phrase] avec un sel neuf (Argon2id, quelques secondes). Refuse une phrase trop faible. */
    fun deriverCle(
        phrase: CharSequence,
        parametres: ParametresArgon2 = ParametresArgon2.PAR_DEFAUT,
        aleatoire: SecureRandom = SecureRandom(),
    ): CleDerivee {
        require(PhraseRecuperation.evaluer(phrase).acceptable) { "Phrase de récupération trop faible" }
        val sel = ByteArray(TAILLE_SEL).also(aleatoire::nextBytes)
        return CleDerivee(deriver(phrase, sel, parametres), sel, parametres)
    }

    /** Scelle avec une clé déjà dérivée : rapide, et le fichier s'ouvre avec la phrase. */
    fun scellerAvecCle(contenu: ContenuSauvegarde, cle: CleDerivee, aleatoire: SecureRandom = SecureRandom()): ByteArray {
        val nonce = ByteArray(TAILLE_NONCE).also(aleatoire::nextBytes)
        return chiffrer(cle.cle, nonce, entete(cle.parametres, cle.sel, nonce), contenu)
    }

    fun ouvrir(fichier: ByteArray, phrase: CharSequence): ContenuSauvegarde {
        val lecteur = DataInputStream(fichier.inputStream())
        val (parametres, sel, nonce) = try {
            lireEntete(lecteur)
        } catch (e: EOFException) {
            throw EchecOuverture.FichierIllisible("Fichier de sauvegarde tronqué")
        }
        val tailleEntete = fichier.size - lecteur.available()
        val entete = fichier.copyOfRange(0, tailleEntete)
        val chiffre = fichier.copyOfRange(tailleEntete, fichier.size)

        val cle = deriver(phrase, sel, parametres)
        try {
            return dechiffrer(cle, nonce, entete, chiffre)
        } finally {
            cle.fill(0)
        }
    }

    /** Nouvelle clé de transfert, à mettre dans le QR code. */
    fun nouvelleCleTransfert(aleatoire: SecureRandom = SecureRandom()): ByteArray =
        ByteArray(TAILLE_CLE).also(aleatoire::nextBytes)

    /**
     * Scelle pour un transfert direct (EF-CPT-09) : la clé ne quitte l'ancien téléphone que dans
     * le QR code ; le serveur qui relaie le fichier ne peut pas l'ouvrir.
     */
    fun scellerPourTransfert(contenu: ContenuSauvegarde, cle: ByteArray, aleatoire: SecureRandom = SecureRandom()): ByteArray {
        require(cle.size == TAILLE_CLE) { "Clé de transfert de $TAILLE_CLE octets attendue" }
        val nonce = ByteArray(TAILLE_NONCE).also(aleatoire::nextBytes)
        val flux = ByteArrayOutputStream()
        DataOutputStream(flux).apply {
            write(MAGIQUE)
            writeByte(VERSION.toInt())
            writeByte(ALGO_CLE_BRUTE.toInt())
            writeByte(nonce.size); write(nonce)
            flush()
        }
        return chiffrer(cle, nonce, flux.toByteArray(), contenu)
    }

    /** Ouvre un fichier de transfert avec la clé du QR code. Lève [EchecOuverture]. */
    fun ouvrirTransfert(fichier: ByteArray, cle: ByteArray): ContenuSauvegarde {
        val lecteur = DataInputStream(fichier.inputStream())
        val nonce = try {
            val magique = ByteArray(MAGIQUE.size).also(lecteur::readFully)
            if (!magique.contentEquals(MAGIQUE)) throw EchecOuverture.FichierIllisible("Ce n'est pas une sauvegarde Cocooning")
            if (lecteur.readByte() != VERSION) throw EchecOuverture.FichierIllisible("Sauvegarde d'une version plus récente de Cocooning")
            if (lecteur.readByte() != ALGO_CLE_BRUTE) throw EchecOuverture.FichierIllisible("Ce n'est pas un transfert")
            ByteArray(lecteur.readUnsignedByte()).also(lecteur::readFully)
        } catch (e: EOFException) {
            throw EchecOuverture.FichierIllisible("Transfert tronqué")
        }
        if (nonce.size != TAILLE_NONCE || cle.size != TAILLE_CLE) throw EchecOuverture.FichierIllisible("En-tête invalide")
        val tailleEntete = fichier.size - lecteur.available()
        return dechiffrer(cle, nonce, fichier.copyOfRange(0, tailleEntete), fichier.copyOfRange(tailleEntete, fichier.size))
    }

    /**
     * Où le serveur range la sauvegarde quotidienne de cette phrase (EF-CPT-08) : 32 octets
     * dérivés de la phrase normalisée par Argon2id avec un sel fixe, propre à cet usage. Un
     * nouveau téléphone le recalcule avec la seule phrase ; le serveur n'en garde que le SHA-256 et
     * n'en tire ni la phrase ni la clé du fichier, dérivée avec un autre sel.
     */
    fun localisateur(phrase: CharSequence, parametres: ParametresArgon2 = ParametresArgon2.PAR_DEFAUT): ByteArray =
        deriver(phrase, SEL_LOCALISATEUR, parametres)

    internal fun deriver(phrase: CharSequence, sel: ByteArray, p: ParametresArgon2): ByteArray {
        val octets = PhraseRecuperation.normaliser(phrase).toByteArray(Charsets.UTF_8)
        val generateur = Argon2BytesGenerator()
        generateur.init(
            Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                .withVersion(Argon2Parameters.ARGON2_VERSION_13)
                .withSalt(sel)
                .withMemoryAsKB(p.memoireKio)
                .withIterations(p.iterations)
                .withParallelism(p.parallelisme)
                .build(),
        )
        val cle = ByteArray(TAILLE_CLE)
        generateur.generateBytes(octets, cle)
        octets.fill(0)
        return cle
    }

    private fun chiffrer(cle: ByteArray, nonce: ByteArray, entete: ByteArray, contenu: ContenuSauvegarde): ByteArray {
        val chiffreur = Cipher.getInstance("AES/GCM/NoPadding")
        chiffreur.init(Cipher.ENCRYPT_MODE, SecretKeySpec(cle, "AES"), GCMParameterSpec(128, nonce))
        chiffreur.updateAAD(entete)
        val clair = serialiser(contenu)
        try {
            return entete + chiffreur.doFinal(clair)
        } finally {
            clair.fill(0)
        }
    }

    private fun dechiffrer(cle: ByteArray, nonce: ByteArray, entete: ByteArray, chiffre: ByteArray): ContenuSauvegarde {
        val clair = try {
            val dechiffreur = Cipher.getInstance("AES/GCM/NoPadding")
            dechiffreur.init(Cipher.DECRYPT_MODE, SecretKeySpec(cle, "AES"), GCMParameterSpec(128, nonce))
            dechiffreur.updateAAD(entete)
            dechiffreur.doFinal(chiffre)
        } catch (e: AEADBadTagException) {
            throw EchecOuverture.PhraseIncorrecte()
        }
        return try {
            deserialiser(clair)
        } finally {
            clair.fill(0)
        }
    }

    private fun entete(p: ParametresArgon2, sel: ByteArray, nonce: ByteArray): ByteArray {
        val flux = ByteArrayOutputStream()
        DataOutputStream(flux).apply {
            write(MAGIQUE)
            writeByte(VERSION.toInt())
            writeByte(ALGO_ARGON2ID.toInt())
            writeInt(p.memoireKio)
            writeInt(p.iterations)
            writeByte(p.parallelisme)
            writeByte(sel.size); write(sel)
            writeByte(nonce.size); write(nonce)
            flush()
        }
        return flux.toByteArray()
    }

    private fun lireEntete(e: DataInputStream): Triple<ParametresArgon2, ByteArray, ByteArray> {
        val magique = ByteArray(MAGIQUE.size).also(e::readFully)
        if (!magique.contentEquals(MAGIQUE)) throw EchecOuverture.FichierIllisible("Ce n'est pas une sauvegarde Cocooning")
        val version = e.readByte()
        if (version != VERSION) throw EchecOuverture.FichierIllisible("Sauvegarde d'une version plus récente de Cocooning")
        if (e.readByte() != ALGO_ARGON2ID) throw EchecOuverture.FichierIllisible("Dérivation de clé inconnue")
        val p = ParametresArgon2(memoireKio = e.readInt(), iterations = e.readInt(), parallelisme = e.readByte().toInt())
        if (!ParametresArgon2.valides(p)) throw EchecOuverture.FichierIllisible("Paramètres de dérivation hors bornes")
        val sel = ByteArray(e.readUnsignedByte()).also(e::readFully)
        val nonce = ByteArray(e.readUnsignedByte()).also(e::readFully)
        if (sel.size != TAILLE_SEL || nonce.size != TAILLE_NONCE) throw EchecOuverture.FichierIllisible("En-tête invalide")
        return Triple(p, sel, nonce)
    }

    private fun serialiser(contenu: ContenuSauvegarde): ByteArray {
        val flux = ByteArrayOutputStream()
        DataOutputStream(flux).apply {
            writeInt(contenu.entrees.size)
            contenu.entrees.toSortedMap().forEach { (nom, octets) ->
                writeUTF(nom)
                writeInt(octets.size)
                write(octets)
            }
            flush()
        }
        return flux.toByteArray()
    }

    private fun deserialiser(clair: ByteArray): ContenuSauvegarde {
        val e = DataInputStream(clair.inputStream())
        try {
            val nombre = e.readInt()
            if (nombre !in 0..ENTREES_MAX) throw EchecOuverture.FichierIllisible("Contenu invalide")
            val entrees = LinkedHashMap<String, ByteArray>()
            repeat(nombre) {
                val nom = e.readUTF()
                val taille = e.readInt()
                if (taille < 0 || taille > e.available()) throw EchecOuverture.FichierIllisible("Contenu invalide")
                entrees[nom] = ByteArray(taille).also(e::readFully)
            }
            return ContenuSauvegarde(entrees)
        } catch (ex: EOFException) {
            throw EchecOuverture.FichierIllisible("Contenu tronqué")
        }
    }
}
