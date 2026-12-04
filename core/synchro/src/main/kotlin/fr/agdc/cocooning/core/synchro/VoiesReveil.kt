package fr.agdc.cocooning.core.synchro

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import fr.agdc.cocooning.protocole.api.TypeReveil
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.security.SecureRandom
import java.util.Base64
import kotlin.coroutines.resume

/**
 * Une façon pour le serveur de réveiller ce téléphone (ENF-EVO-03). Le réveil ne porte rien :
 * le téléphone relève lui-même sa boîte et déchiffre (ENF-SEC-07).
 */
interface VoieReveil {
    val type: TypeReveil

    /** L'adresse à donner au serveur, ou null si la voie n'est pas utilisable sur ce téléphone. */
    suspend fun cible(): String?
}

/** La voie retenue : la première utilisable dans l'ordre donné (FCM d'abord, ntfy ensuite). */
data class ReveilChoisi(val type: TypeReveil, val cible: String) {
    /** Ce que le serveur doit connaître : s'il n'a pas changé, inutile de le renvoyer à chaque réveil. */
    fun empreinte(): String = "${type.name}:$cible"

    /** Ce qui est gardé après un envoi réussi : l'empreinte et la date de l'envoi. */
    fun enregistrement(quand: Long): String = "$quand|${empreinte()}"
}

/** Une journée : au-delà, la voie est redonnée au serveur même inchangée, au cas où il l'aurait perdue. */
const val VALIDITE_REVEIL = 24 * 60 * 60 * 1000L

/**
 * Vrai si [choix] doit être envoyé au serveur, d'après le dernier [enregistrement] réussi (null si
 * aucun, ou si le dernier envoi a échoué).
 */
fun reveilARenvoyer(enregistrement: String?, choix: ReveilChoisi, maintenant: Long): Boolean {
    val quand = enregistrement?.substringBefore('|')?.toLongOrNull() ?: return true
    if (enregistrement.substringAfter('|') != choix.empreinte()) return true
    return maintenant - quand !in 0 until VALIDITE_REVEIL
}

suspend fun choisirReveil(voies: List<VoieReveil>): ReveilChoisi {
    for (voie in voies) {
        val cible = voie.cible()
        if (!cible.isNullOrBlank()) return ReveilChoisi(voie.type, cible)
    }
    return ReveilChoisi(TypeReveil.Aucun, "")
}

/**
 * Voie principale : Firebase Cloud Messaging, initialisé à la main (sans google-services.json).
 * Inutilisable sans identifiants Firebase, ou sur un téléphone sans services Google (/e/OS) :
 * le jeton n'arrive pas et la voie suivante prend le relais.
 */
class VoieFcm(private val context: Context, private val options: OptionsFirebase) : VoieReveil {
    override val type = TypeReveil.Fcm

    override suspend fun cible(): String? {
        if (!options.complet) return null
        return try {
            initialiser()
            withTimeoutOrNull(DELAI_JETON) { FirebaseMessaging.getInstance().token.attendre() }
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Jette le jeton gardé par Firebase : Google ne le connaît plus, mais le SDK le redonnerait
     * tel quel. Le prochain [cible] en obtient un neuf.
     */
    suspend fun renouveler() {
        if (!options.complet) return
        try {
            initialiser()
            withTimeoutOrNull(DELAI_JETON) { FirebaseMessaging.getInstance().deleteToken().attendre() }
        } catch (e: Exception) {
            // Sans services Google : rien à jeter, la voie suivante prendra le relais.
        }
    }

    private fun initialiser() {
        if (FirebaseApp.getApps(context).isNotEmpty()) return
        FirebaseApp.initializeApp(
            context,
            FirebaseOptions.Builder()
                .setApiKey(options.cleApi)
                .setApplicationId(options.idAppli)
                .setProjectId(options.idProjet)
                .setGcmSenderId(options.idExpediteur)
                .build(),
        )
        // Le jeton se renouvelle seul ensuite ; RecepteurFcm le renvoie au serveur.
        FirebaseMessaging.getInstance().isAutoInitEnabled = true
    }

    private companion object {
        const val DELAI_JETON = 20_000L
    }
}

private suspend fun <T> Task<T>.attendre(): T? = suspendCancellableCoroutine { suite ->
    addOnCompleteListener { tache -> suite.resume(if (tache.isSuccessful) tache.result else null) }
}

/**
 * Voie sans Google : un sujet ntfy propre à ce téléphone, long et aléatoire, écouté par
 * [ServiceEcouteNtfy]. Le sujet est rangé dans les préférences chiffrées.
 */
class VoieNtfy(private val adresse: String, private val preferences: DataStore<Preferences>) : VoieReveil {
    override val type = TypeReveil.Ntfy

    val configuree: Boolean get() = adresse.isNotBlank()
    val serveur: String get() = adresse.trimEnd('/')

    override suspend fun cible(): String? = if (configuree) sujet() else null

    suspend fun sujet(): String {
        preferences.data.first()[SUJET]?.let { return it }
        val nouveau = nouveauSujet()
        preferences.edit { if (it[SUJET] == null) it[SUJET] = nouveau }
        return checkNotNull(preferences.data.first()[SUJET])
    }

    companion object {
        private val SUJET = stringPreferencesKey("synchro_sujet_ntfy")
        private val aleatoire = SecureRandom()

        /** « cocooning- » et 32 caractères aléatoires (192 bits), dans l'alphabet des sujets ntfy. */
        fun nouveauSujet(): String {
            val octets = ByteArray(24).also(aleatoire::nextBytes)
            return "cocooning-" + Base64.getUrlEncoder().withoutPadding().encodeToString(octets)
        }
    }
}
