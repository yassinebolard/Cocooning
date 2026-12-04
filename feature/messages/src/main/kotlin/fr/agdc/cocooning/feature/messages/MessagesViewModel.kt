package fr.agdc.cocooning.feature.messages

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import android.net.Uri
import fr.agdc.cocooning.core.medias.MediaPrepare
import fr.agdc.cocooning.core.medias.PreparateurMedias
import fr.agdc.cocooning.core.messagerie.domaine.ContenuMessage
import fr.agdc.cocooning.core.messagerie.domaine.ErreurMessagerie
import fr.agdc.cocooning.core.messagerie.domaine.TypeMedia
import fr.agdc.cocooning.protocole.api.GifApi
import java.io.File
import java.time.Instant
import fr.agdc.cocooning.core.messagerie.domaine.IdMembre
import fr.agdc.cocooning.core.messagerie.domaine.IdMessage
import fr.agdc.cocooning.core.messagerie.domaine.Message
import fr.agdc.cocooning.core.messagerie.domaine.ReglesMessages
import fr.agdc.cocooning.core.reseau.EcritureConversation
import fr.agdc.cocooning.core.reseau.ErreurReseau
import fr.agdc.cocooning.core.reseau.EtatInscription
import fr.agdc.cocooning.core.reseau.ServiceMessagerie
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import fr.agdc.cocooning.core.messagerie.donnees.ResultatMessagerie

/** Ce que montre l'onglet Messages. */
sealed interface MessagesUiState {
    data object Chargement : MessagesUiState

    /**
     * Pas encore d'espace : créer le sien ou rejoindre avec un code.
     *
     * @param enCours une demande part vers le serveur.
     * @param erreur texte à afficher sous le formulaire.
     */
    data class Inscription(val enCours: Boolean = false, val erreur: String? = null) : MessagesUiState

    /** Une sauvegarde a été restaurée sur ce téléphone : il faut le reconnecter. */
    data class Reprise(val enCours: Boolean = false, val erreur: String? = null) : MessagesUiState

    /**
     * @param invitation code à donner au partenaire, tant qu'il n'a pas encore rejoint.
     * @param horsLigne la dernière synchronisation n'a pas pu joindre le serveur.
     * @param telephoneChange le partenaire a changé de téléphone : code de sécurité à comparer.
     *   Lu dans le compte, il survit à la fermeture de l'appli et aux synchronisations faites
     *   en arrière-plan.
     * @param debutNonLus premier message non lu à l'ouverture de la conversation, où poser le
     *   repère « nouveaux messages ». Figé pour toute l'ouverture : les messages passent à lus
     *   dès qu'ils sont affichés, le repère reste pour montrer d'où reprendre la lecture.
     * @param nombreNonLus nombre de non lus à l'ouverture, affiché sur le repère.
     */
    data class Conversation(
        val messages: List<Message> = emptyList(),
        val saisie: String = "",
        val invitation: String? = null,
        val horsLigne: Boolean = false,
        val telephoneChange: Boolean = false,
        /** Pourquoi le dernier texte n'a pas pu être enregistré ; il est rendu à la saisie. */
        val erreurEnvoi: String? = null,
        val debutNonLus: IdMessage? = null,
        val nombreNonLus: Int = 0,
        /** Médias en cours de compression et de chiffrement avant leur envoi. */
        val preparations: Int = 0,
        /** Recherche de GIF ouverte (EF-MSG-04), nulle sinon. */
        val gifs: RechercheGif? = null,
        /** Le partenaire est en train d'écrire (EF-MSG-07). */
        val partenaireEcrit: Boolean = false,
        /** Message cité par le prochain envoi (EF-MSG-08), nul sinon. */
        val repondreA: Message? = null,
        /** Ce téléphone, pour reconnaître mes réactions ; nul tant qu'il n'est pas lu. */
        val moi: IdMembre? = null,
        /** Recherche dans l'historique ouverte (EF-MSG-11), nulle sinon. */
        val recherche: RechercheMessages? = null,
        /** Mon message dont le texte est en cours de modification dans la saisie, nul sinon. */
        val enModification: Message? = null,
        /** Ce qui était dans la saisie avant de modifier un message, rendu en annulant. */
        val brouillon: String = "",
    ) : MessagesUiState

    /** @param resultats textes trouvés, du plus récent au plus ancien. */
    data class RechercheMessages(val mots: String = "", val resultats: List<Message> = emptyList())

    /**
     * @param suite page suivante à demander, nulle à la fin.
     * @param erreur pourquoi la recherche ne donne rien (hors ligne, désactivée).
     */
    data class RechercheGif(
        val mots: String = "",
        val resultats: List<GifApi> = emptyList(),
        val chargement: Boolean = false,
        val suite: String? = null,
        val erreur: String? = null,
    )
}

/**
 * Onglet Messages. Les messages s'enregistrent tout de suite sur le téléphone et partent à la
 * synchronisation suivante (EF-MSG-10) : à l'écriture, à l'ouverture, puis toutes les
 * [intervalleSynchro] millisecondes tant que l'écran est ouvert.
 */
class MessagesViewModel(
    private val service: ServiceMessagerie,
    private val intervalleSynchro: Long = 20_000,
    /** Compresse et chiffre un média choisi (photo, GIF, vidéo), sans toucher au réseau. */
    private val preparer: suspend (Uri) -> MediaPrepare = { MediaPrepare.Echec(null) },
    /** Chiffre une note vocale enregistrée (fichier en clair, durée, forme d'onde). */
    private val preparerVocal: suspend (File, Long, ByteArray?) -> MediaPrepare = { _, _, _ -> MediaPrepare.Echec(null) },
    /** Chiffre un GIF trouvé par la recherche. */
    private val preparerGif: suspend (ByteArray) -> MediaPrepare = { MediaPrepare.Echec(null) },
    /** « En train d'écrire » (EF-MSG-07), absent sans WebSocket (tests, aperçus). */
    private val ecriture: EcritureConversation? = null,
    /** Heure du téléphone, pour le délai de modification d'un message. */
    private val horloge: () -> Instant = Instant::now,
) : ViewModel() {

    private val _etat = MutableStateFlow<MessagesUiState>(MessagesUiState.Chargement)
    val etat: StateFlow<MessagesUiState> = _etat.asStateFlow()

    private var conversation: Job? = null
    private var boucle: Job? = null

    /** Messages dont l'accusé « lu » est déjà parti pendant cette ouverture de l'onglet. */
    private val accuses = mutableSetOf<IdMessage>()

    init {
        ecriture?.let { e ->
            viewModelScope.launch { e.partenaireEcrit.collect { ecrit -> majConversation { it.copy(partenaireEcrit = ecrit) } } }
        }
        viewModelScope.launch {
            _etat.value = when (service.etat()) {
                EtatInscription.NonInscrit -> MessagesUiState.Inscription()
                EtatInscription.AReprendre -> MessagesUiState.Reprise()
                EtatInscription.Inscrit -> {
                    ouvrirConversation(null)
                    return@launch
                }
            }
        }
    }

    fun creerEspace() = inscrire { service.creerEspace().first }

    fun rejoindre(code: String) {
        if (code.isBlank()) {
            _etat.value = MessagesUiState.Inscription(erreur = "Saisis le code reçu de ton partenaire.")
            return
        }
        inscrire {
            service.rejoindre(code)
            null
        }
    }

    fun reprendre() {
        _etat.value = MessagesUiState.Reprise(enCours = true)
        viewModelScope.launch {
            try {
                service.reprendre()
                ouvrirConversation(null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _etat.value = MessagesUiState.Reprise(erreur = texteErreur(e))
            }
        }
    }

    fun modifierSaisie(texte: String) {
        majConversation { it.copy(saisie = texte) }
        ecriture?.saisieModifiee(texte)
    }

    fun envoyer() {
        val actuel = _etat.value as? MessagesUiState.Conversation ?: return
        val texte = actuel.saisie
        if (texte.isBlank()) return
        actuel.enModification?.let {
            enregistrerModification(it, texte, actuel.brouillon)
            return
        }
        val citation = actuel.repondreA
        ecriture?.arret()
        majConversation { it.copy(saisie = "", erreurEnvoi = null, repondreA = null) }
        viewModelScope.launch {
            var resultat = service.ecrire(texte, citation?.id)
            // Le message cité a disparu entre-temps : on envoie sans la citation plutôt que rien.
            if ((resultat as? ResultatMessagerie.Refuse)?.erreur == ErreurMessagerie.CitationImpossible) {
                resultat = service.ecrire(texte)
            }
            if (resultat !is ResultatMessagerie.Fait) {
                // Rien n'est enregistré : on rend le texte pour ne pas le perdre.
                val raison = when ((resultat as? ResultatMessagerie.Refuse)?.erreur) {
                    ErreurMessagerie.AucunDestinataire -> "Ton partenaire n'a pas encore rejoint l'espace : donne-lui le code d'abord."
                    is ErreurMessagerie.TexteTropLong -> "Ce message est trop long."
                    else -> "Ce message n'a pas pu être enregistré. Réessaie."
                }
                majConversation { it.copy(saisie = texte, erreurEnvoi = raison, repondreA = citation) }
            }
            synchroniser()
        }
    }

    /** Photo, GIF ou vidéo choisi dans la galerie ou pris à l'instant (EF-MSG-03 à 05). */
    fun envoyerMedia(uri: Uri, apres: () -> Unit = {}) = envoyerPrepare(apres) { preparer(uri) }

    /** Note vocale enregistrée à l'appui long (EF-MSG-02). */
    fun envoyerVocal(fichier: File, dureeMs: Long, onde: ByteArray?) = envoyerPrepare { preparerVocal(fichier, dureeMs, onde) }

    // Recherche de GIF (EF-MSG-04) : seuls les mots tapés ici partent, par le serveur Cocooning.

    private var rechercheGif: Job? = null
    /** Derniers aperçus chargés (60 au plus), pour revenir en arrière dans la grille sans recharger. */
    private val apercus = object : LinkedHashMap<String, ByteArray>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ByteArray>?) = size > 60
    }

    fun ouvrirGifs() = majConversation { it.copy(gifs = MessagesUiState.RechercheGif()) }

    fun fermerGifs() {
        rechercheGif?.cancel()
        majConversation { it.copy(gifs = null) }
    }

    /** Recherche après une courte pause de frappe, pour ne pas envoyer chaque lettre. */
    fun chercherGifs(mots: String) {
        majConversation { it.copy(gifs = it.gifs?.copy(mots = mots, erreur = null)) }
        rechercheGif?.cancel()
        if (mots.isBlank()) {
            majConversation { it.copy(gifs = it.gifs?.copy(resultats = emptyList(), suite = null, chargement = false)) }
            return
        }
        rechercheGif = viewModelScope.launch {
            delay(DELAI_FRAPPE_GIF)
            chargerGifs(mots, null)
        }
    }

    /** Page suivante, en arrivant au bas de la grille. */
    fun plusDeGifs() {
        val g = (_etat.value as? MessagesUiState.Conversation)?.gifs ?: return
        if (g.chargement || g.suite == null || rechercheGif?.isActive == true) return
        rechercheGif = viewModelScope.launch { chargerGifs(g.mots, g.suite) }
    }

    private suspend fun chargerGifs(mots: String, suite: String?) {
        majConversation { it.copy(gifs = it.gifs?.copy(chargement = true)) }
        try {
            val page = service.rechercherGifs(mots, suite)
            majConversation {
                val g = it.gifs ?: return@majConversation it
                if (g.mots != mots) return@majConversation it
                val avant = if (suite == null) emptyList() else g.resultats
                it.copy(gifs = g.copy(resultats = (avant + page.gifs).distinctBy { r -> r.id }, suite = page.suite, chargement = false))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val texte = when {
                e is ErreurReseau.Http && e.statut == 404 -> "Recherche de GIF indisponible"
                e is ErreurReseau.HorsLigne -> "Hors ligne"
                else -> "Recherche indisponible"
            }
            majConversation { it.copy(gifs = it.gifs?.copy(chargement = false, erreur = texte)) }
        }
    }

    /** Aperçu animé d'un résultat, relayé par le serveur ; nul s'il ne vient pas. */
    suspend fun apercuGif(url: String): ByteArray? {
        synchronized(apercus) { apercus[url] }?.let { return it }
        return try {
            service.fichierGif(url).also { synchronized(apercus) { apercus[url] = it } }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    /** Le GIF choisi est téléchargé par le serveur, puis chiffré et envoyé comme une photo. */
    fun choisirGif(gif: GifApi) {
        fermerGifs()
        envoyerPrepare {
            val octets = try {
                service.fichierGif(gif.url)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return@envoyerPrepare MediaPrepare.Echec(e)
            }
            preparerGif(octets)
        }
    }

    // Recherche dans l'historique (EF-MSG-11) : tout se passe sur ce téléphone.

    fun ouvrirRecherche() = majConversation { it.copy(recherche = MessagesUiState.RechercheMessages()) }

    fun fermerRecherche() = majConversation { it.copy(recherche = null) }

    fun chercherMessages(mots: String) = majConversation {
        it.copy(recherche = MessagesUiState.RechercheMessages(mots, ReglesMessages.rechercher(it.messages, mots)))
    }

    /** Message court sous la saisie (vocal trop court, appareil photo refusé…). */
    fun signaler(texte: String?) = majConversation { it.copy(erreurEnvoi = texte) }

    private fun envoyerPrepare(apres: () -> Unit = {}, preparation: suspend () -> MediaPrepare) {
        val citation = (_etat.value as? MessagesUiState.Conversation)?.repondreA
        majConversation { it.copy(preparations = it.preparations + 1, erreurEnvoi = null, repondreA = null) }
        viewModelScope.launch {
            val prepare = try {
                preparation()
            } finally {
                apres()
                majConversation { it.copy(preparations = (it.preparations - 1).coerceAtLeast(0)) }
            }
            val raison = when (prepare) {
                is MediaPrepare.TropGros -> texteTropGros(prepare.type)
                is MediaPrepare.Echec -> if (prepare.videoNonConvertie) TEXTE_VIDEO_NON_CONVERTIE else "Ce fichier n'a pas pu être préparé."
                is MediaPrepare.Pret -> when (
                    val resultat = try {
                        service.envoyerMedia(prepare.piece, citation?.id).let {
                            if ((it as? ResultatMessagerie.Refuse)?.erreur == ErreurMessagerie.CitationImpossible) {
                                service.envoyerMedia(prepare.piece)
                            } else {
                                it
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // Jamais de plantage pour un média : le message reste à envoyer.
                        ResultatMessagerie.Echec(e)
                    }
                ) {
                    is ResultatMessagerie.Fait -> null
                    is ResultatMessagerie.Refuse -> when (resultat.erreur) {
                        ErreurMessagerie.AucunDestinataire -> "Ton partenaire n'a pas encore rejoint l'espace : donne-lui le code d'abord."
                        ErreurMessagerie.MediaTropGros -> texteTropGros(prepare.piece.type)
                        else -> "Ce média n'a pas pu être enregistré."
                    }
                    is ResultatMessagerie.Echec -> "Ce média n'a pas pu être enregistré."
                }
            }
            if (raison != null) majConversation { it.copy(erreurEnvoi = raison) }
            synchroniser()
        }
    }

    // Modification d'un texte envoyé

    /** Met le texte de mon message dans la saisie ; l'envoi suivant le remplacera. */
    fun commencerModification(message: Message) {
        val corps = (message.contenu as? ContenuMessage.Texte)?.corps ?: return
        if (!ReglesMessages.peutModifier(message, (_etat.value as? MessagesUiState.Conversation)?.moi, horloge())) {
            signaler("Ce message ne peut plus être modifié.")
            return
        }
        majConversation {
            it.copy(
                enModification = message,
                // Une modification en remplace une autre sans perdre le brouillon du départ.
                brouillon = if (it.enModification != null) it.brouillon else it.saisie,
                saisie = corps,
                repondreA = null,
                erreurEnvoi = null,
            )
        }
    }

    fun annulerModification() = majConversation {
        if (it.enModification == null) it else it.copy(enModification = null, saisie = it.brouillon, brouillon = "")
    }

    private fun enregistrerModification(message: Message, texte: String, brouillon: String) {
        ecriture?.arret()
        majConversation { it.copy(enModification = null, saisie = brouillon, brouillon = "", erreurEnvoi = null) }
        viewModelScope.launch {
            val resultat = service.modifier(message.id, texte)
            if (resultat !is ResultatMessagerie.Fait) {
                val raison = when ((resultat as? ResultatMessagerie.Refuse)?.erreur) {
                    ErreurMessagerie.ModificationImpossible -> "Ce message ne peut plus être modifié."
                    ErreurMessagerie.DejaSupprime -> "Ce message a été supprimé."
                    is ErreurMessagerie.TexteTropLong -> "Ce message est trop long."
                    else -> "La modification n'a pas pu être enregistrée."
                }
                majConversation { it.copy(enModification = message, brouillon = brouillon, saisie = texte, erreurEnvoi = raison) }
                return@launch
            }
            synchroniser()
        }
    }

    // Réponses citées et réactions (EF-MSG-08)

    /** Le prochain message citera [message]. */
    fun citer(message: Message) {
        if (message.contenu == null || message.supprimePourTous) return
        annulerModification()
        majConversation { it.copy(repondreA = message) }
    }

    /**
     * Double tap : pose ma réaction rapide, ou la retire si c'est déjà elle (comme la toucher dans
     * le menu). Rien sur un message supprimé.
     */
    fun reactionRapide(message: Message, emoji: String) {
        if (message.contenu == null || message.supprimePourTous) return
        val moi = (_etat.value as? MessagesUiState.Conversation)?.moi
        val actuelle = moi?.let { m -> message.reactions.firstOrNull { it.membre == m }?.emoji }
        reagir(message, if (actuelle == emoji) null else emoji)
    }

    fun annulerCitation() = majConversation { it.copy(repondreA = null) }

    /** Pose, change ou retire (emoji nul) ma réaction ; elle part à la synchronisation suivante. */
    fun reagir(message: Message, emoji: String?) {
        viewModelScope.launch {
            if (service.reagir(message.id, emoji) is ResultatMessagerie.Fait) synchroniser() else signaler("Réaction impossible")
        }
    }

    /** Supprime de ce téléphone seulement (EF-MSG-09). */
    fun supprimerPourMoi(message: Message) {
        viewModelScope.launch {
            if (service.supprimerPourMoi(message.id) !is ResultatMessagerie.Fait) signaler("Suppression impossible")
        }
    }

    /** Supprime un de mes messages pour les deux (EF-MSG-09) ; l'autre téléphone l'efface à sa réception. */
    fun supprimerPourTous(message: Message) {
        viewModelScope.launch {
            if (service.supprimerPourTous(message.id) !is ResultatMessagerie.Fait) {
                signaler("Suppression impossible")
                return@launch
            }
            synchroniser()
        }
    }

    fun reessayer(id: IdMessage) {
        viewModelScope.launch {
            service.reessayer(id)
            synchroniser()
        }
    }

    /**
     * Les messages reçus affichés à l'écran sont « lus » : ils sortent tout de suite des non lus
     * de ce téléphone, puis l'accusé « lu » part pour l'auteur (EF-MSG-07).
     */
    fun messagesAffiches(messages: List<Message>) {
        val aMarquer = messages.filter(ReglesMessages::estNonLu)
        if (aMarquer.isNotEmpty()) viewModelScope.launch { service.marquerLus(aMarquer) }
        val nonLus = messages.filter { !it.sortant && !it.supprimePourTous && it.id !in accuses }
        if (nonLus.isEmpty()) return
        accuses += nonLus.map { it.id }
        viewModelScope.launch {
            // Hors ligne : on les oublie pour réessayer au prochain affichage.
            runCatching { service.accuserLecture(nonLus) }.onFailure { accuses -= nonLus.map { m -> m.id }.toSet() }
        }
    }

    /** L'alerte « nouveau téléphone » est mise de côté ; le code reste à comparer plus tard. */
    fun ignorerChangementTelephone() {
        majConversation { it.copy(telephoneChange = false) }
        viewModelScope.launch { runCatching { service.ignorerChangements() } }
    }

    /** Relit l'état du code de sécurité, par exemple au retour de l'écran de comparaison. */
    fun rafraichirCode() {
        viewModelScope.launch { lireChangementCode() }
    }

    private suspend fun lireChangementCode() {
        val change = try {
            service.codeAChange()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return
        }
        majConversation { it.copy(telephoneChange = change) }
    }

    fun synchroniserMaintenant() {
        viewModelScope.launch { synchroniser() }
    }

    private suspend fun synchroniser() {
        try {
            service.synchroniser()
            majConversation { it.copy(horsLigne = false) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ErreurReseau) {
            majConversation { it.copy(horsLigne = true) }
        }
        lireChangementCode()
    }

    private fun inscrire(action: suspend () -> String?) {
        _etat.value = MessagesUiState.Inscription(enCours = true)
        viewModelScope.launch {
            try {
                ouvrirConversation(action())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _etat.value = MessagesUiState.Inscription(erreur = texteErreur(e))
            }
        }
    }

    private fun ouvrirConversation(invitation: String?) {
        _etat.value = MessagesUiState.Conversation(invitation = invitation)
        viewModelScope.launch {
            val moi = runCatching { service.moi() }.getOrNull()
            majConversation { it.copy(moi = moi) }
        }
        conversation?.cancel()
        conversation = viewModelScope.launch {
            var repereFige = false
            service.conversation().collect { messages ->
                majConversation {
                    // Le code n'a plus d'utilité dès que le partenaire a écrit.
                    val maj = it.copy(
                        messages = messages,
                        invitation = it.invitation.takeIf { _ -> messages.none { m -> !m.sortant } },
                        recherche = it.recherche?.let { r -> r.copy(resultats = ReglesMessages.rechercher(messages, r.mots)) },
                        // Le message cité vient d'être supprimé : la citation tombe.
                        repondreA = it.repondreA?.let { c -> messages.firstOrNull { m -> m.id == c.id }?.takeIf { m -> !m.supprimePourTous } },
                    ).let { m ->
                        // Le message en cours de modification a été supprimé : on rend le brouillon.
                        val modifie = m.enModification ?: return@let m
                        if (messages.any { x -> x.id == modifie.id && !x.supprimePourTous }) m
                        else m.copy(enModification = null, saisie = m.brouillon, brouillon = "")
                    }
                    if (repereFige || messages.isEmpty()) {
                        maj
                    } else {
                        repereFige = true
                        maj.copy(
                            debutNonLus = ReglesMessages.premierNonLu(messages)?.id,
                            nombreNonLus = ReglesMessages.compterNonLus(messages),
                        )
                    }
                }
            }
        }
        boucle?.cancel()
        boucle = viewModelScope.launch {
            while (isActive) {
                synchroniser()
                delay(intervalleSynchro)
            }
        }
    }

    override fun onCleared() {
        ecriture?.arret()
    }

    private fun majConversation(transformation: (MessagesUiState.Conversation) -> MessagesUiState.Conversation) =
        _etat.update { if (it is MessagesUiState.Conversation) transformation(it) else it }

    private fun texteErreur(e: Exception): String = when {
        e is ErreurReseau.HorsLigne -> "Connexion impossible. Réessaie."
        e is ErreurReseau.Http && e.erreur?.code == "invitation_invalide" -> "Ce code est inconnu ou a expiré. Demande un nouveau code."
        e is ErreurReseau.Http && e.erreur?.code == "espace_complet" -> "Cet espace a déjà ses deux membres."
        e is ErreurReseau.Http && e.erreur?.code == "recuperation_refusee" ->
            "Cette sauvegarde ne permet plus de reconnecter le téléphone. Une sauvegarde plus récente a peut-être été restaurée ailleurs."
        else -> "Quelque chose n'a pas marché. Réessaie dans un instant."
    }

    companion object {
        private const val DELAI_FRAPPE_GIF = 400L

        /** Vidéo que le téléphone n'a pas su convertir en H.264 (lisible sur tous les téléphones). */
        const val TEXTE_VIDEO_NON_CONVERTIE = "Cette vidéo n'a pas pu être convertie."

        /** EF-MSG-06 : la limite en clair, après compression (cahier, section 10). */
        fun texteTropGros(type: TypeMedia): String = when (type) {
            TypeMedia.Image -> "Photo trop lourde : 10 Mo au plus."
            TypeMedia.Gif -> "GIF trop lourd : 15 Mo au plus."
            TypeMedia.Video -> "Vidéo trop longue : 100 Mo au plus, environ 5 minutes."
            TypeMedia.Vocal -> "Note vocale trop longue : 15 minutes au plus."
        }

        fun fabrique(
            service: ServiceMessagerie,
            medias: PreparateurMedias? = null,
            ecriture: EcritureConversation? = null,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                if (medias == null) {
                    MessagesViewModel(service, ecriture = ecriture)
                } else {
                    MessagesViewModel(
                        service,
                        preparer = medias::preparer,
                        preparerVocal = medias::preparerVocal,
                        preparerGif = medias::preparerGif,
                        ecriture = ecriture,
                    )
                }
            }
        }
    }
}
