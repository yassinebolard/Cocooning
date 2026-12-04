package fr.agdc.cocooning.core.synchro

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import fr.agdc.cocooning.core.reseau.ClientTempsReel
import fr.agdc.cocooning.core.reseau.ErreurReseau
import fr.agdc.cocooning.core.reseau.RapportSynchro
import fr.agdc.cocooning.core.reseau.ReactionRecue
import fr.agdc.cocooning.protocole.api.ReveilApi
import fr.agdc.cocooning.protocole.api.TypeReveil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * La messagerie à jour, appli ouverte ou fermée (ADR 0003, sections 7 et 8).
 *
 * - Appli au premier plan : WebSocket ouverte, relève dès que le serveur annonce « nouveaux ».
 * - Appli fermée : le serveur réveille le téléphone par FCM, ou par ntfy sans Google ; le réveil
 *   lance une relève WorkManager, qui affiche ensuite « Nouveau message ».
 * - Dans tous les cas : relève toutes les 15 minutes par WorkManager, et envoi de la file
 *   d'attente au retour du réseau.
 *
 * Une seule instance, créée par l'objet Application ([HoteSynchro]) ; [demarrer] dans son onCreate.
 */
class Synchronisation(
    context: Context,
    private val source: SourceSynchro,
    private val config: ConfigSynchro,
    private val preferences: DataStore<Preferences>,
    private val journal: (String, Throwable?) -> Unit = { _, _ -> },
) {
    private val appContext = context.applicationContext
    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val voieFcm = VoieFcm(appContext, config.firebase)
    internal val voieNtfy = VoieNtfy(config.adresseNtfy, preferences)
    private val tempsReel = ClientTempsReel(config.adresseServeur, source::jeton, journal = { journal("WebSocket coupée", it) })
    private val verrouReveil = Mutex()

    /** Une relève à la fois : le travail WorkManager, la WebSocket et un réveil FCM peuvent arriver ensemble. */
    private val verrouExecution = Mutex()

    private val _ephemeres = MutableSharedFlow<Pair<String, ByteArray>>(extraBufferCapacity = 8)

    /** Éphémères reçus par la WebSocket (appareil expéditeur, contenu chiffré), jamais gardés. */
    val ephemeres: SharedFlow<Pair<String, ByteArray>> = _ephemeres.asSharedFlow()

    /** Envoie un éphémère chiffré si la WebSocket est ouverte ; sinon il est perdu, c'est voulu. */
    suspend fun envoyerEphemere(destinataire: String, contenu: ByteArray): Boolean =
        tempsReel.envoyerEphemere(destinataire, contenu)

    @Volatile private var premierPlan = false

    /** Vrai quand l'appli est à l'écran : les nouveautés s'y voient, sans notification. */
    val auPremierPlan: Boolean get() = premierPlan
    @Volatile private var relanceDemandee = false
    private var ecoute: Job? = null

    /** À appeler une fois, dans Application.onCreate (fil principal). */
    fun demarrer() {
        NotificationsSynchro.creerCanaux(appContext)
        PlanSynchro.planifierPeriodique(appContext)
        ProcessLifecycleOwner.get().lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) = auPremierPlan()
                override fun onStop(owner: LifecycleOwner) = enArrierePlan()
            },
        )
        portee.launch { preparerReveil() }
    }

    /**
     * Choisit la voie de réveil et la donne au serveur. Au démarrage, après une inscription, et
     * quand Firebase renouvelle le jeton. Le serveur n'est prévenu que si la voie a changé depuis
     * le dernier envoi réussi, si ce dernier date de plus d'un jour (le serveur a pu l'oublier),
     * ou si [forcer] ; un envoi raté est refait à la relève suivante.
     */
    suspend fun preparerReveil(forcer: Boolean = false) = verrouReveil.withLock {
        if (!source.inscrit()) return@withLock
        val choix = choisirReveil(listOf(voieFcm, voieNtfy))
        preferences.edit { it[VOIE_ACTIVE] = choix.type.name }
        if (choix.type == TypeReveil.Ntfy) {
            if (premierPlan) ServiceEcouteNtfy.demarrer(appContext)
        } else {
            ServiceEcouteNtfy.arreter(appContext)
        }
        val maintenant = System.currentTimeMillis()
        if (!forcer && !reveilARenvoyer(preferences.data.first()[REVEIL_ENREGISTRE], choix, maintenant)) return@withLock
        try {
            source.enregistrerReveil(ReveilApi(choix.type, choix.cible))
            preferences.edit { it[REVEIL_ENREGISTRE] = choix.enregistrement(maintenant) }
            journal("Réveil par ${choix.type}", null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Sans cela, le serveur garderait l'ancienne voie jusqu'au prochain démarrage de l'appli,
            // qui peut ne jamais venir tant que le service ntfy garde le processus en vie.
            preferences.edit { it.remove(REVEIL_ENREGISTRE) }
            journal("Réveil non enregistré", e)
        }
    }

    /** Après la création ou l'arrivée dans un espace, ou la reprise après restauration. */
    fun apresInscription() {
        portee.launch {
            preparerReveil(forcer = true)
            if (premierPlan) ouvrirTempsReel()
        }
    }

    /** Firebase a donné un nouveau jeton : le serveur doit le connaître. */
    fun nouveauJetonFcm() {
        portee.launch { preparerReveil() }
    }

    /**
     * Un réveil (FCM, ntfy) est arrivé, ou un message vient d'être écrit : relève et envoi au plus
     * tôt, dès que le réseau est là, même si l'appli est fermée entre-temps.
     */
    fun demanderSynchro() {
        relanceDemandee = true
        PlanSynchro.maintenant(appContext)
    }

    /** Vrai si le téléphone doit écouter ntfy (voie retenue au dernier choix). */
    internal suspend fun ecouteNtfyVoulue(): Boolean =
        voieNtfy.configuree && preferences.data.first()[VOIE_ACTIVE] == TypeReveil.Ntfy.name

    /**
     * Relève et envoie, puis recommence si un réveil est arrivé pendant ce temps. Affiche
     * « Nouveau message » si l'appli n'est pas à l'écran. Appelé par [TravailSynchro].
     */
    internal suspend fun executer(): RapportSynchro? = verrouExecution.withLock { executerSeul() }

    /**
     * Relève tout de suite, dans le fil de l'appelant : pour un réveil FCM, dont la fenêtre de
     * quelques secondes permet de démarrer la sonnerie d'un S.O.S (EF-SOS-05), et pour les
     * accusés d'une alerte en cours. En cas d'échec, le travail WorkManager prend le relais.
     *
     * @return vrai si la relève a abouti.
     */
    suspend fun synchroniserMaintenant(): Boolean = try {
        executer()
        true
    } catch (e: CancellationException) {
        demanderSynchro()
        throw e
    } catch (e: Exception) {
        journal("Relève immédiate impossible", e)
        demanderSynchro()
        false
    }

    private suspend fun executerSeul(): RapportSynchro? {
        if (!source.inscrit()) return null
        var recus = 0
        var modifies = 0
        var reveilPerime = false
        val reactions = mutableListOf<ReactionRecue>()
        var dernier: RapportSynchro
        do {
            relanceDemandee = false
            dernier = source.synchroniser()
            recus += dernier.recus
            modifies += dernier.modifies
            reveilPerime = reveilPerime || dernier.reveilPerime
            reactions += dernier.reactions
        } while (relanceDemandee)
        if (recus > 0 && !premierPlan && source.notifierMessages()) {
            val apercu = runCatching { source.apercuMessages() }.getOrNull()
            NotificationsSynchro.nouveauxMessages(appContext, recus, apercu, source.silencieux(), source.ecranVerrouille())
        } else if (modifies > 0 && !premierPlan && source.notifierMessages()) {
            // Un texte modifié ou supprimé : la notification encore affichée ne doit pas garder l'ancien.
            val apercu = runCatching { source.apercuMessages() }.getOrNull()
            NotificationsSynchro.textesModifies(appContext, apercu, source.ecranVerrouille())
        }
        notifierReactions(reactions)
        if (reveilPerime) {
            // Google a refusé notre jeton FCM : le SDK le garde pourtant en cache. Sans jeton neuf,
            // plus aucun réveil n'arriverait appli fermée.
            journal("Jeton FCM refusé par Google : renouvellement", null)
            voieFcm.renouveler()
            preparerReveil(forcer = true)
        } else if (preferences.data.first()[REVEIL_ENREGISTRE] == null) {
            // Le serveur répond : c'est le moment de lui redonner une voie de réveil qu'il n'a pas reçue.
            preparerReveil()
        }
        return dernier.copy(recus = recus, modifies = modifies, reactions = reactions)
    }

    /**
     * « Alex a réagi ❤️ à votre message » pour chaque message touché, appli fermée ou en arrière-plan
     * seulement. Seule la dernière réaction d'un membre à un message compte ; retirée, sa
     * notification disparaît.
     */
    private suspend fun notifierReactions(reactions: List<ReactionRecue>) {
        if (reactions.isEmpty()) return
        val dernieres = reactions.associateBy { it.message.id to it.membre }.values
        val notifier = !premierPlan && source.notifierReactions()
        for (reaction in dernieres) {
            val cle = reaction.message.id.valeur + reaction.membre.valeur
            val emoji = reaction.emoji
            if (emoji == null) {
                NotificationsSynchro.effacerReaction(appContext, cle)
                continue
            }
            if (!notifier) continue
            val apercu = runCatching { source.apercuReaction(reaction) }.getOrNull() ?: continue
            NotificationsSynchro.reactionRecue(appContext, cle, emoji, apercu, source.silencieux(), source.ecranVerrouille())
        }
    }

    private fun auPremierPlan() {
        premierPlan = true
        NotificationsSynchro.effacerMessages(appContext)
        NotificationsSynchro.effacerReactions(appContext)
        ouvrirTempsReel()
        portee.launch { if (ecouteNtfyVoulue()) ServiceEcouteNtfy.demarrer(appContext) }
    }

    private fun enArrierePlan() {
        premierPlan = false
        ecoute?.cancel()
        ecoute = null
    }

    private fun ouvrirTempsReel() {
        ecoute?.cancel()
        ecoute = portee.launch {
            if (!source.inscrit()) return@launch
            // À chaque ouverture : rattraper ce qui est arrivé pendant la coupure.
            tempsReel.ecouter(
                surOuverture = ::synchroniserIci,
                surNouveaux = ::synchroniserIci,
                surEphemere = { appareil, contenu -> _ephemeres.tryEmit(appareil to contenu) },
            )
        }
    }

    private suspend fun synchroniserIci() {
        try {
            executer()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ErreurReseau) {
            // Le travail WorkManager prendra le relais au retour du réseau.
            demanderSynchro()
        } catch (e: Exception) {
            journal("Synchronisation impossible", e)
        }
    }

    private companion object {
        val VOIE_ACTIVE = stringPreferencesKey("synchro_voie_active")

        /** Dernière voie reçue par le serveur et sa date, absente si l'envoi a échoué. */
        val REVEIL_ENREGISTRE = stringPreferencesKey("synchro_reveil_enregistre")
    }
}
