package fr.agdc.cocooning.core.reseau

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * « En train d'écrire » (EF-MSG-07), vu par l'écran de conversation : il signale la saisie et
 * lit si l'autre écrit. Rien du texte ne part, seulement « écrit » ou « a arrêté ».
 */
interface EcritureConversation {
    /** Vrai tant que le partenaire écrit, faux sinon ; repasse seul à faux sans nouvelles. */
    val partenaireEcrit: StateFlow<Boolean>

    /** La saisie a changé : vide, c'est un arrêt ; sinon une frappe. */
    fun saisieModifiee(texte: String)

    /** Message envoyé ou conversation quittée : l'indicateur s'éteint chez l'autre. */
    fun arret()
}

/**
 * Chiffrement d'un éphémère « en train d'écrire » avec la clé de couple active (AES-256-GCM,
 * nonce aléatoire), comme les notes. Signal n'est pas utilisé ici : un éphémère perdu ferait
 * avancer le ratchet pour rien. Le clair a toujours la même taille (état, heure), et les données
 * associées lient le chiffré à l'espace, à l'expéditeur et au destinataire : le serveur ne voit
 * qu'une trame opaque, qu'il ne peut ni lire, ni rediriger, ni rejouer plus de [FRAICHEUR_MS].
 *
 * Format : version (1 octet), longueur puis identifiant de la clé, nonce (12 octets), chiffré.
 */
class ChiffreurEcriture(
    private val espace: String,
    /** Le trousseau des clés de couple : la plus petite clé chiffre, toutes déchiffrent. */
    private val cles: suspend () -> Map<String, ByteArray>,
    private val maintenant: () -> Long = System::currentTimeMillis,
) {
    /** Null tant qu'aucune clé de couple n'existe. */
    suspend fun chiffrer(ecrit: Boolean, expediteur: String, destinataire: String): ByteArray? {
        val (idCle, cle) = cles().minByOrNull { it.key }?.toPair() ?: return null
        val nonce = ByteArray(TAILLE_NONCE).also(aleatoire::nextBytes)
        val clair = ByteBuffer.allocate(9).put(if (ecrit) ECRIT else ARRET).putLong(maintenant()).array()
        val chiffre = Cipher.getInstance(ALGO).run {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(cle, "AES"), GCMParameterSpec(128, nonce))
            updateAAD(associees(expediteur, destinataire))
            doFinal(clair)
        }
        val id = idCle.toByteArray(Charsets.UTF_8)
        return ByteBuffer.allocate(2 + id.size + TAILLE_NONCE + chiffre.size)
            .put(VERSION).put(id.size.toByte()).put(id).put(nonce).put(chiffre).array()
    }

    /** Vrai pour « écrit », faux pour « a arrêté », null si illisible, altéré ou trop vieux. */
    suspend fun dechiffrer(octets: ByteArray, expediteur: String, destinataire: String): Boolean? = runCatching {
        val tampon = ByteBuffer.wrap(octets)
        require(tampon.get() == VERSION)
        val id = ByteArray(tampon.get().toInt() and 0xFF).also(tampon::get).toString(Charsets.UTF_8)
        val cle = cles()[id] ?: return null
        val nonce = ByteArray(TAILLE_NONCE).also(tampon::get)
        val chiffre = ByteArray(tampon.remaining()).also(tampon::get)
        val clair = Cipher.getInstance(ALGO).run {
            init(Cipher.DECRYPT_MODE, SecretKeySpec(cle, "AES"), GCMParameterSpec(128, nonce))
            updateAAD(associees(expediteur, destinataire))
            doFinal(chiffre)
        }
        val lu = ByteBuffer.wrap(clair)
        val etat = lu.get()
        val le = lu.getLong()
        if (kotlin.math.abs(maintenant() - le) > FRAICHEUR_MS) return null
        when (etat) {
            ECRIT -> true
            ARRET -> false
            else -> null
        }
    }.getOrNull()

    private fun associees(expediteur: String, destinataire: String) =
        "cocooning-ecriture-v1|$espace|$expediteur|$destinataire".toByteArray(Charsets.UTF_8)

    companion object {
        /** Au-delà, un éphémère est jeté : il a traîné ou il est rejoué. */
        const val FRAICHEUR_MS = 30_000L
        private const val VERSION: Byte = 1
        private const val ECRIT: Byte = 1
        private const val ARRET: Byte = 0
        private const val TAILLE_NONCE = 12
        private const val ALGO = "AES/GCM/NoPadding"
        private val aleatoire = SecureRandom()
    }
}

/**
 * Le rythme de l'indicateur, sans réseau ni chiffrement : [envoyer] reçoit vrai (« écrit ») au
 * plus une fois toutes les [rappelMs] pendant la frappe, puis faux après [silenceMs] sans frappe,
 * à l'envoi ou au départ. À la réception, [partenaireEcrit] s'éteint seul après [affichageMs]
 * sans nouvelle, au cas où le « a arrêté » se perde.
 */
class IndicateurEcriture(
    private val portee: CoroutineScope,
    private val envoyer: suspend (ecrit: Boolean) -> Unit,
    private val maintenant: () -> Long = System::currentTimeMillis,
    private val rappelMs: Long = 4_000,
    private val silenceMs: Long = 5_000,
    private val affichageMs: Long = 7_000,
) : EcritureConversation {
    private val _partenaireEcrit = MutableStateFlow(false)
    override val partenaireEcrit: StateFlow<Boolean> = _partenaireEcrit.asStateFlow()

    private var dernierEnvoi = Long.MIN_VALUE / 2
    private var annonce = false
    private var silence: Job? = null
    private var extinction: Job? = null

    @Synchronized
    override fun saisieModifiee(texte: String) {
        if (texte.isBlank()) return arret()
        val t = maintenant()
        if (!annonce || t - dernierEnvoi >= rappelMs) {
            annonce = true
            dernierEnvoi = t
            portee.launch { envoyer(true) }
        }
        silence?.cancel()
        silence = portee.launch {
            delay(silenceMs)
            arret()
        }
    }

    @Synchronized
    override fun arret() {
        silence?.cancel()
        silence = null
        if (!annonce) return
        annonce = false
        portee.launch { envoyer(false) }
    }

    /** Un éphémère déchiffré est arrivé du partenaire. */
    @Synchronized
    fun recu(ecrit: Boolean) {
        extinction?.cancel()
        _partenaireEcrit.value = ecrit
        if (ecrit) {
            extinction = portee.launch {
                delay(affichageMs)
                _partenaireEcrit.value = false
            }
        }
    }
}
