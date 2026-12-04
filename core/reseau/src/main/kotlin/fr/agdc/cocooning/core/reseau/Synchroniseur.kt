package fr.agdc.cocooning.core.reseau

import fr.agdc.cocooning.core.chiffrement.AdresseAppareil
import fr.agdc.cocooning.core.chiffrement.ChangementIdentite
import fr.agdc.cocooning.core.chiffrement.EnveloppeChiffree
import fr.agdc.cocooning.core.chiffrement.ExceptionChiffrement
import fr.agdc.cocooning.core.chiffrement.MoteurSignal
import fr.agdc.cocooning.core.chiffrement.PaquetDestinataire
import fr.agdc.cocooning.core.chiffrement.PreClePublique
import fr.agdc.cocooning.core.chiffrement.TypeEnveloppe
import fr.agdc.cocooning.core.messagerie.domaine.ContenuMessage
import fr.agdc.cocooning.core.messagerie.domaine.EtatEnvoi
import fr.agdc.cocooning.core.messagerie.domaine.EtatPieceJointe
import fr.agdc.cocooning.core.messagerie.domaine.PieceJointe
import fr.agdc.cocooning.core.messagerie.domaine.IdConversation
import fr.agdc.cocooning.core.messagerie.domaine.IdMembre
import fr.agdc.cocooning.core.messagerie.domaine.IdMessage
import fr.agdc.cocooning.core.messagerie.domaine.Message
import fr.agdc.cocooning.core.messagerie.domaine.TypeAccuse
import fr.agdc.cocooning.core.messagerie.domaine.TypeOperation
import fr.agdc.cocooning.core.messagerie.donnees.CleCouple
import fr.agdc.cocooning.core.messagerie.donnees.EvenementRecu
import fr.agdc.cocooning.core.messagerie.donnees.FormatMessages
import fr.agdc.cocooning.core.messagerie.donnees.MessagerieRepository
import fr.agdc.cocooning.core.messagerie.donnees.ResultatMessagerie
import fr.agdc.cocooning.core.messagerie.donnees.appliquer
import fr.agdc.cocooning.protocole.api.MediaCree
import fr.agdc.cocooning.protocole.api.EtatMedia
import fr.agdc.cocooning.protocole.api.DonneesServeur
import fr.agdc.cocooning.protocole.api.ContenuSigne
import fr.agdc.cocooning.protocole.api.CreationEspace
import fr.agdc.cocooning.protocole.api.DemandeJeton
import fr.agdc.cocooning.protocole.api.CheminsApi
import fr.agdc.cocooning.protocole.api.DepotNote
import fr.agdc.cocooning.protocole.api.EnvoiAppareil
import fr.agdc.cocooning.protocole.api.EnvoiMessage
import fr.agdc.cocooning.protocole.api.EspaceApi
import fr.agdc.cocooning.protocole.api.Inscription
import fr.agdc.cocooning.protocole.api.Invitation
import fr.agdc.cocooning.protocole.api.NoteDeposee
import fr.agdc.cocooning.protocole.api.PaquetApi
import fr.agdc.cocooning.protocole.api.PreCleApi
import fr.agdc.cocooning.protocole.api.PublicationClesApi
import fr.agdc.cocooning.protocole.api.RejoindreEspace
import fr.agdc.cocooning.protocole.api.ReleveNotes
import fr.agdc.cocooning.protocole.api.RemplacerAppareil
import fr.agdc.cocooning.protocole.api.EtatTransfert
import fr.agdc.cocooning.protocole.api.SauvegardeDeposee
import fr.agdc.cocooning.protocole.api.TransfertCree
import fr.agdc.cocooning.protocole.api.ResultatsGifs
import fr.agdc.cocooning.protocole.api.ReveilApi
import fr.agdc.cocooning.protocole.api.TypeEnveloppeApi
import fr.agdc.cocooning.protocole.contenu.ContenuClair
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Clock
import java.util.UUID
import kotlin.coroutines.CoroutineContext

/** Voir [Synchroniseur.destinationsEphemeres]. */
data class DestinationsEphemeres(val espace: String, val moi: String, val partenaires: Set<String>)

/**
 * Un autre membre a réagi à un de mes messages, ou a retiré sa réaction ([emoji] nul). Lu après
 * déchiffrement : la notification se construit sur le téléphone, le serveur n'en sait rien.
 *
 * @param message mon message, tel qu'il est maintenant (réactions comprises).
 */
data class ReactionRecue(val membre: IdMembre, val message: Message, val emoji: String?)

/** Bilan d'une synchronisation, pour l'écran et le journal. */
data class RapportSynchro(
    val envoyes: Int = 0,
    val enEchec: Int = 0,
    val recus: Int = 0,
    /** Membres dont le téléphone a changé : afficher « le code de sécurité a changé ». */
    val identitesChangees: Set<IdMembre> = emptySet(),
    /** Le serveur ne peut plus réveiller ce téléphone par FCM : redonner un jeton neuf. */
    val reveilPerime: Boolean = false,
    /** Messages reçus modifiés ou supprimés par leur auteur : l'aperçu de la notification est à refaire. */
    val modifies: Int = 0,
    /** Réactions des autres membres à mes messages, dans l'ordre d'arrivée. */
    val reactions: List<ReactionRecue> = emptyList(),
)

/**
 * Le transport de la messagerie (ADR 0003, section 7 ; ADR 0004) : relie le dépôt local, le
 * chiffrement Signal et le serveur. Il ne garde aucun état propre : la file d'attente est dans
 * le dépôt (messages « en attente »), les clés dans le moteur, l'inscription dans [compte].
 *
 * Toutes les opérations réseau sont sérialisées ; à appeler hors du fil principal
 * ([contexte] par défaut : Dispatchers.IO, à cause des appels bloquants du moteur Signal).
 */
class Synchroniseur(
    private val api: ApiCocooning,
    private val cle: CleAppareil,
    private val compte: MagasinCompte,
    private val moteur: MoteurSignal,
    /** Le dépôt dépend du membre, connu seulement après l'inscription : il est fourni à la demande. */
    private val fournirDepot: suspend () -> MessagerieRepository,
    private val horloge: Clock = Clock.systemUTC(),
    private val contexte: CoroutineContext = Dispatchers.IO,
    /** Clés de couple reçues de l'autre membre (ENF-SEC-01), pour les notes partagées. */
    private val surClesCouple: suspend (List<CleCouple>, IdMembre) -> Unit = { _, _ -> },
    /**
     * Profil, humeur, résumé du cycle ou alerte S.O.S reçu d'un autre membre (EF-ONB-05, EF-NTF-08,
     * EF-CYC-12, EF-SOS), rangé par l'appli. Appelé pendant la relève, verrou tenu : ne jamais
     * rappeler le synchroniseur depuis ce rappel, mais lancer l'envoi à côté.
     */
    private val surDonneesMembre: suspend (EvenementRecu) -> Unit = {},
    /**
     * Dossier des médias chiffrés de l'appli (ADR 0003, section 5). Les fichiers y restent
     * chiffrés ; nul pour un téléphone sans médias (tests).
     */
    private val dossierMedias: File? = null,
) {
    private suspend fun depot(): MessagerieRepository = fournirDepot()
    private val verrou = Mutex()
    private var jeton: Pair<String, Long>? = null

    /** L'unique conversation d'un espace en V1 porte l'identifiant de l'espace. */
    suspend fun conversation(): IdConversation? = compte.lire()?.let { IdConversation(it.espace) }

    suspend fun moi(): IdMembre? = compte.lire()?.let { IdMembre(it.membre) }

    /**
     * Pour un éphémère (« en train d'écrire ») : l'espace, ce téléphone et les appareils déjà vus
     * des autres membres. Lu sur le téléphone seulement, sans appel au serveur ; null hors espace.
     */
    suspend fun destinationsEphemeres(): DestinationsEphemeres? {
        val lu = compte.lire() ?: return null
        val autres = compte.appareilsConnus().filterKeys { it != lu.membre }.values.flatten().filter { it != lu.appareil }
        return DestinationsEphemeres(lu.espace, lu.appareil, autres.toSet())
    }

    // Inscription

    /** Premier membre : crée l'espace et renvoie le code à donner à l'autre (EF-CPT-02). */
    suspend fun creerEspace(): Invitation = operation {
        val secret = nouveauSecret()
        val inscription = api.creerEspace(CreationEspace(cle.creer(), sha256(secret)))
        terminerInscription(inscription, secret)
        checkNotNull(inscription.invitation) { "Le serveur n'a pas donné de code d'invitation" }
    }

    /** Second membre : rejoint l'espace avec le code (EF-CPT-03). */
    suspend fun rejoindre(code: String) = operation {
        val secret = nouveauSecret()
        terminerInscription(api.rejoindre(RejoindreEspace(code.trim(), cle.creer(), sha256(secret))), secret)
    }

    /**
     * Après une restauration (EF-CPT-09) : le compte vient de la sauvegarde, mais la clé du
     * Keystore et l'identité Signal sont neuves. Le secret de récupération fait reprendre la place
     * de l'ancien téléphone, puis un nouveau secret est tiré.
     */
    suspend fun reprendreApresRestauration() = operation {
        val ancien = checkNotNull(compte.lire()) { "Aucun compte à reprendre" }
        cle.supprimer()
        val secret = nouveauSecret()
        val inscription = api.remplacer(
            RemplacerAppareil(ancien.membre, ancien.secretRecuperation, cle.creer(), sha256(secret)),
        )
        terminerInscription(inscription, secret)
    }

    /** Vrai si ce téléphone a un compte mais plus sa clé d'appareil (sauvegarde restaurée). */
    suspend fun doitReprendre(): Boolean = compte.lire() != null && !cle.existe()

    private suspend fun terminerInscription(inscription: Inscription, secret: ByteArray) {
        compte.ecrire(Compte(inscription.espace, inscription.membre, inscription.appareil, inscription.numero, secret))
        jeton = null
        withContext(contexte) { moteur.initialiser() }
        publier()
    }

    /** Code d'invitation de plus (V2 : inviter un autre membre). */
    suspend fun inviter(): Invitation = operation { authentifie { api.inviter(it) } }

    suspend fun espace(): EspaceApi = operation { authentifie { api.espace(it) } }

    /**
     * Les autres membres de l'espace, destinataires d'un message. Lus sur le serveur quand il
     * répond, sinon pris parmi les appareils déjà vus : on peut écrire hors ligne.
     */
    suspend fun partenaires(): List<IdMembre> = operation {
        val moi = checkNotNull(compte.lire()) { "Téléphone pas encore inscrit" }.membre
        val enLigne = try {
            val espace = authentifie { api.espace(it) }
            val changees = mutableSetOf<IdMembre>()
            espace.membres.filter { it.id != moi }.onEach { m ->
                if (m.appareils.isNotEmpty()) noterAppareils(IdMembre(m.id), m.appareils.map { it.id }, remplacer = true, changees)
            }.map { IdMembre(it.id) }.also { noterCodesChanges(changees) }
        } catch (e: ErreurReseau.HorsLigne) {
            null
        }
        enLigne ?: compte.appareilsConnus().keys.filter { it != moi }.map(::IdMembre)
    }

    // Réveil et temps réel

    /** Dit au serveur comment réveiller ce téléphone quand du courrier arrive (ENF-EVO-03). */
    suspend fun changerReveil(reveil: ReveilApi) = operation { authentifie { api.reveil(it, reveil) } }

    /** Jeton d'accès valable, pour ouvrir la WebSocket du temps réel. */
    suspend fun jetonTempsReel(): String = operation { jetonValable() }

    // Droits sur les données (ENF-RGPD-03)

    /** Ce que le serveur garde sur ce membre ; nul si le téléphone n'a pas de compte. */
    suspend fun mesDonnees(): DonneesServeur? = operation {
        if (compte.lire() == null) null else authentifie { api.mesDonnees(it) }
    }

    /**
     * Efface le compte sur le serveur. Après, ce téléphone n'y a plus accès : l'appli efface
     * aussitôt ses propres données. Rien n'est fait sans compte.
     */
    suspend fun effacerCompte() = operation {
        if (compte.lire() != null) authentifie { api.effacerCompte(it) }
        jeton = null
    }

    // Sauvegarde et transfert (EF-CPT-08 et 09)

    /**
     * Envoie la sauvegarde chiffrée du jour. Le jeton est pris sous le verrou, l'envoi se fait
     * hors du verrou : quelques mégaoctets ne doivent pas retenir la messagerie.
     */
    suspend fun deposerSauvegarde(localisateur: ByteArray, fichier: ByteArray): SauvegardeDeposee =
        horsVerrou { api.deposerSauvegarde(it, localisateur, fichier) }

    /** Dépose un transfert pour le nouveau téléphone ; son identifiant va dans le QR code. */
    suspend fun creerTransfert(fichier: ByteArray): TransfertCree = horsVerrou { api.creerTransfert(it, fichier) }

    suspend fun etatTransfert(id: String): EtatTransfert = horsVerrou { api.etatTransfert(it, id) }

    private suspend fun <T> horsVerrou(appel: suspend (String) -> T): T = try {
        appel(operation { jetonValable() })
    } catch (e: ErreurReseau.Http) {
        if (e.statut != 401) throw e
        appel(operation { jeton = null; jetonValable() })
    }

    // Clés

    /** Publie les clés Signal si le moteur en a de nouvelles (première fois, renouvellement, recharge). */
    suspend fun publierCles() = operation { publier() }

    private suspend fun publier() {
        val publication = withContext(contexte) { moteur.clesAPublier() } ?: return
        authentifie {
            api.publierCles(
                it,
                PublicationClesApi(
                    idEnregistrement = publication.idEnregistrement,
                    identite = publication.identite,
                    preCleSignee = publication.preCleSignee.versApi(),
                    preCleKyber = publication.preCleKyber.versApi(),
                    preClesUniques = publication.preClesUniques.map { cle -> cle.versApi() },
                ),
            )
        }
    }

    // Synchronisation

    /**
     * Dépose les médias en attente, envoie la file d'attente, relève la boîte, publie les clés si
     * besoin, puis télécharge les médias reçus.
     *
     * Les médias passent hors du verrou des messages : une vidéo de 100 Mo qui monte lentement ne
     * retarde jamais une alerte S.O.S ni un accusé.
     */
    suspend fun synchroniser(): RapportSynchro {
        deposerMedias()
        val rapport = operation {
            val envoi = envoyerEnAttente()
            noterCodesChanges(envoi.identitesChangees)
            noterCodesChanges(envoyerOperations())
            val releve = relever()
            noterCodesChanges(releve.identitesChangees)
            publier()
            RapportSynchro(
                envoi.envoyes, envoi.enEchec, releve.recus, envoi.identitesChangees + releve.identitesChangees,
                releve.reveilPerime, releve.modifies, releve.reactions,
            )
        }
        telechargerMedias()
        return rapport
    }

    // Médias (EF-MSG-02 à 06, ENF-SEC-03)

    /** Recherche de GIF par le serveur (EF-MSG-04), hors du verrou : rien à voir avec la file. */
    suspend fun rechercherGifs(mots: String, suite: String?): ResultatsGifs =
        authentifie { api.rechercherGifs(it, mots, suite) }

    /** Fichier d'un GIF trouvé, relayé par le serveur. */
    suspend fun fichierGif(url: String): ByteArray = authentifie { api.fichierGif(it, url) }

    private val verrouMedias = Mutex()

    /**
     * Dépose sur le serveur, par morceaux, les médias des messages en attente. Reprend là où un
     * envoi coupé s'était arrêté. Un média refusé (trop gros, serveur plein) met son message en
     * échec ; une coupure laisse tout en l'état pour la prochaine fois.
     */
    suspend fun deposerMedias() {
        val dossier = dossierMedias ?: return
        if (compte.lire() == null) return
        verrouMedias.withLock {
            for (message in depot().piecesDansEtat(EtatPieceJointe.ATeleverser)) {
                if (!message.sortant || message.etatEnvoi != EtatEnvoi.EnAttente) continue
                val piece = (message.contenu as? ContenuMessage.Media)?.piece ?: continue
                try {
                    val id = deposerFichier(message.id, piece, File(dossier, piece.fichier))
                    depot().modifierPiece(message.id, EtatPieceJointe.Prete, id)
                } catch (e: ErreurReseau.Http) {
                    // 413 trop gros, 507 serveur plein (section 10) : l'utilisateur doit le voir.
                    if (e.statut >= 500 && e.statut != 507) return
                    depot().marquerEchec(message.id)
                } catch (e: ErreurReseau.HorsLigne) {
                    return
                } catch (e: java.io.IOException) {
                    // Fichier local disparu : ce message ne partira jamais.
                    depot().marquerEchec(message.id)
                }
            }
        }
    }

    private suspend fun deposerFichier(message: IdMessage, piece: PieceJointe, fichier: File): String {
        if (!fichier.isFile || fichier.length() != piece.taille) throw java.io.IOException("Média local absent ou abîmé")
        var id = piece.idServeur
        var etat = id?.let { existant ->
            try {
                authentifie { api.etatMedia(it, existant) }
            } catch (e: ErreurReseau.Http) {
                // Envoi abandonné puis purgé par le serveur : on recommence.
                if (e.statut != 404) throw e
                null
            }
        }
        if (etat == null) {
            val cree = authentifie { api.creerMedia(it, piece.taille) }
            id = cree.id
            // Retenu tout de suite : une coupure reprendra ce dépôt au lieu d'en créer un autre.
            depot().modifierPiece(message, EtatPieceJointe.ATeleverser, cree.id)
            etat = authentifie { api.etatMedia(it, cree.id) }
        }
        val idServeur = checkNotNull(id)
        if (!etat.termine) {
            val nombre = ((piece.taille + etat.tailleMorceau - 1) / etat.tailleMorceau).toInt()
            RandomAccessFile(fichier, "r").use { acces ->
                for (numero in 0 until nombre) {
                    if (numero in etat.morceauxRecus) continue
                    val debut = numero.toLong() * etat.tailleMorceau
                    val octets = ByteArray(minOf(etat.tailleMorceau.toLong(), piece.taille - debut).toInt())
                    withContext(contexte) {
                        acces.seek(debut)
                        acces.readFully(octets)
                    }
                    authentifie { api.envoyerMorceau(it, idServeur, numero, octets) }
                }
            }
            authentifie { api.terminerMedia(it, idServeur) }
        }
        return idServeur
    }

    /**
     * Télécharge les médias reçus, vérifie leur empreinte et les garde chiffrés sur le téléphone.
     * Un média purgé du serveur ou falsifié devient indisponible ; une coupure reprend plus tard
     * au morceau près.
     */
    suspend fun telechargerMedias() {
        val dossier = dossierMedias ?: return
        if (compte.lire() == null) return
        verrouMedias.withLock {
            for (message in depot().piecesDansEtat(EtatPieceJointe.ATelecharger)) {
                val piece = (message.contenu as? ContenuMessage.Media)?.piece ?: continue
                val idServeur = piece.idServeur
                val etat = try {
                    if (idServeur == null) EtatPieceJointe.Indisponible else telecharger(idServeur, piece, dossier)
                } catch (e: ErreurReseau.Http) {
                    if (e.statut >= 500) return
                    if (e.statut == 404) EtatPieceJointe.Indisponible else continue
                } catch (e: ErreurReseau.HorsLigne) {
                    return
                }
                if (etat != EtatPieceJointe.ATelecharger) depot().modifierPiece(message.id, etat)
                if (etat == EtatPieceJointe.Prete && idServeur != null) {
                    runCatching { authentifie { api.mediaRecu(it, idServeur) } }
                }
            }
            menageMedias(dossier)
        }
    }

    private suspend fun telecharger(idServeur: String, piece: PieceJointe, dossier: File): EtatPieceJointe {
        val etat = authentifie { api.etatMedia(it, idServeur) }
        if (!etat.termine) return EtatPieceJointe.ATelecharger
        if (etat.taille != piece.taille) return EtatPieceJointe.Indisponible
        dossier.mkdirs()
        val partiel = File(dossier, piece.fichier + SUFFIXE_PARTIEL)
        val nombre = ((piece.taille + etat.tailleMorceau - 1) / etat.tailleMorceau).toInt()
        // Reprise : seuls les morceaux entiers déjà écrits comptent.
        val dejaLus = if (partiel.isFile) (partiel.length() / etat.tailleMorceau).toInt().coerceAtMost(nombre) else 0
        RandomAccessFile(partiel, "rw").use { acces ->
            withContext(contexte) { acces.setLength(dejaLus.toLong() * etat.tailleMorceau) }
            for (numero in dejaLus until nombre) {
                val octets = authentifie { api.telechargerMorceau(it, idServeur, numero) }
                val attendu = minOf(etat.tailleMorceau.toLong(), piece.taille - numero.toLong() * etat.tailleMorceau)
                if (octets.size.toLong() != attendu) {
                    partiel.delete()
                    return EtatPieceJointe.Indisponible
                }
                withContext(contexte) {
                    acces.seek(numero.toLong() * etat.tailleMorceau)
                    acces.write(octets)
                }
            }
        }
        val empreinte = withContext(contexte) {
            val sha = MessageDigest.getInstance("SHA-256")
            partiel.inputStream().use { entree ->
                val tampon = ByteArray(64 * 1024)
                while (true) {
                    val n = entree.read(tampon)
                    if (n < 0) break
                    sha.update(tampon, 0, n)
                }
            }
            sha.digest()
        }
        if (!MessageDigest.isEqual(empreinte, piece.empreinte)) {
            partiel.delete()
            return EtatPieceJointe.Indisponible
        }
        val final = File(dossier, piece.fichier)
        if (!partiel.renameTo(final)) {
            partiel.copyTo(final, overwrite = true)
            partiel.delete()
        }
        return EtatPieceJointe.Prete
    }

    /**
     * Efface les fichiers qu'aucun message n'utilise plus (message supprimé). Un fichier de moins
     * d'une heure est laissé : il peut être en train d'être préparé pour un envoi.
     */
    private suspend fun menageMedias(dossier: File) {
        val utilises = depot().fichiersUtilises()
        val limite = horloge.millis() - DELAI_MENAGE_MS
        dossier.listFiles()?.forEach { fichier ->
            val nom = fichier.name.removeSuffix(SUFFIXE_PARTIEL)
            if (nom !in utilises && fichier.lastModified() < limite) fichier.delete()
        }
    }

    /**
     * Envoie chaque message en attente à tous les appareils de ses destinataires (EF-MSG-10).
     * Une coupure réseau arrête la file sans rien perdre : les messages restent en attente.
     */
    private suspend fun envoyerEnAttente(): RapportSynchro {
        // Un média part seulement une fois son fichier déposé sur le serveur.
        val enAttente = depot().aEnvoyer().filter {
            (it.contenu as? ContenuMessage.Media)?.piece?.let { p -> p.etat == EtatPieceJointe.Prete && p.idServeur != null } ?: true
        }
        if (enAttente.isEmpty()) return RapportSynchro()
        var espace = authentifie { api.espace(it) }
        var envoyes = 0
        var enEchec = 0
        val changees = mutableSetOf<IdMembre>()
        for (message in enAttente) {
            val destinataires = message.accuses.map { it.destinataire }
            val octets = FormatMessages.sortant(message)
            val resultat = try {
                deposer(message.id, destinataires, octets, espace, changees)
            } catch (e: ErreurReseau.Http) {
                when {
                    // Serveur en difficulté : le message reste en attente, on arrête la file.
                    e.statut >= 500 -> throw e
                    e.erreur?.code == "appareils_incoherents" -> {
                        // Un téléphone a été remplacé : on relit l'espace et on réessaie une fois.
                        espace = authentifie { api.espace(it) }
                        try {
                            deposer(message.id, destinataires, octets, espace, changees)
                        } catch (e: ErreurReseau.Http) {
                            if (e.statut >= 500) throw e
                            false
                        }
                    }
                    else -> false
                }
            } catch (e: ExceptionChiffrement) {
                false
            }
            if (resultat) {
                depot().marquerEnvoye(message.id)
                envoyes++
            } else {
                depot().marquerEchec(message.id)
                enEchec++
            }
        }
        return RapportSynchro(envoyes = envoyes, enEchec = enEchec, identitesChangees = changees)
    }

    /**
     * Envoie les réactions, suppressions et modifications en attente (EF-MSG-08, 09) aux autres membres. Une
     * coupure arrête la file sans rien perdre ; un refus définitif retire l'opération, pour qu'elle
     * ne bloque pas les suivantes.
     */
    private suspend fun envoyerOperations(): Set<IdMembre> {
        val operations = depot().operationsAEnvoyer()
        if (operations.isEmpty()) return emptySet()
        val moi = checkNotNull(compte.lire()).membre
        val espace = authentifie { api.espace(it) }
        val autres = espace.membres.filter { it.id != moi && it.appareils.isNotEmpty() }.map { IdMembre(it.id) }
        if (autres.isEmpty()) return emptySet()
        val changees = mutableSetOf<IdMembre>()
        for (op in operations) {
            val octets = when (op.type) {
                TypeOperation.Reaction -> FormatMessages.reaction(op.id, op.conversation, op.cible, op.emoji, op.creeLe)
                TypeOperation.Suppression -> FormatMessages.suppression(op.id, op.conversation, op.cible, op.creeLe)
                TypeOperation.Modification -> FormatMessages.modification(op.id, op.conversation, op.cible, op.texte.orEmpty(), op.creeLe)
            }
            val fini = try {
                deposer(op.id, autres, octets, espace, changees)
                true
            } catch (e: ErreurReseau.Http) {
                if (e.statut >= 500) throw e
                true
            } catch (e: ExceptionChiffrement) {
                true
            }
            if (fini) depot().operationEnvoyee(op.id)
        }
        return changees
    }

    /** Chiffre [octets] pour chaque appareil des [destinataires] et dépose le tout d'un coup. */
    private suspend fun deposer(
        id: IdMessage,
        destinataires: List<IdMembre>,
        octets: ByteArray,
        espace: EspaceApi,
        changees: MutableSet<IdMembre>,
        urgent: Boolean = false,
    ): Boolean {
        val envois = mutableListOf<EnvoiAppareil>()
        for (membre in destinataires) {
            val appareils = espace.membres.firstOrNull { it.id == membre.valeur }?.appareils.orEmpty()
            noterAppareils(membre, appareils.map { it.id }, remplacer = true, changees)
            val sansSession = appareils.filterNot { withContext(contexte) { moteur.aUneSession(adresse(it.id, it.numero)) } }
            if (sansSession.isNotEmpty()) {
                val paquets = authentifie { api.paquets(it, membre.valeur) }.paquets
                for (paquet in paquets.filter { p -> sansSession.any { it.id == p.appareil } }) {
                    val changement = withContext(contexte) {
                        moteur.ouvrirSession(adresse(paquet.appareil, paquet.numero), paquet.versChiffrement())
                    }
                    if (changement == ChangementIdentite.Changee) changees += membre
                }
            }
            for (appareil in appareils) {
                val enveloppe = withContext(contexte) { moteur.chiffrer(adresse(appareil.id, appareil.numero), octets) }
                envois += EnvoiAppareil(appareil.id, enveloppe.type.versApi(), enveloppe.octets)
            }
        }
        if (envois.isEmpty()) return false
        authentifie { api.envoyer(it, EnvoiMessage(id.valeur, envois, urgent)) }
        return true
    }

    private class Releve(
        val recus: Int,
        val identitesChangees: Set<IdMembre>,
        val reveilPerime: Boolean,
        val modifies: Int,
        val reactions: List<ReactionRecue>,
    )

    /**
     * Relève la boîte, déchiffre, range chaque événement dans le dépôt, puis acquitte. Un message
     * illisible (falsifié, ou chiffré pour un ancien téléphone) est acquitté et ignoré ; un
     * message en double aussi. Les nouveaux textes reçoivent un accusé « reçu » (EF-MSG-07).
     */
    private suspend fun relever(): Releve {
        val moi = IdMembre(checkNotNull(compte.lire()).membre)
        var apres = 0L
        var recus = 0
        var modifies = 0
        val reactions = mutableListOf<ReactionRecue>()
        val changees = mutableSetOf<IdMembre>()
        val aAccuser = mutableMapOf<Pair<IdConversation, IdMembre>, MutableList<IdMessage>>()
        var reveilPerime = false
        do {
            val releve = authentifie { api.relever(it, apres, LOT_RELEVE) }
            reveilPerime = reveilPerime || releve.reveilPerime
            val traites = mutableListOf<Long>()
            for (recu in releve.messages) {
                val auteur = IdMembre(recu.expediteurMembre)
                val dechiffre = try {
                    withContext(contexte) {
                        moteur.dechiffrer(
                            adresse(recu.expediteurAppareil, recu.expediteurNumero),
                            EnveloppeChiffree(recu.type.versChiffrement(), recu.contenu),
                        )
                    }
                } catch (e: ExceptionChiffrement) {
                    null
                }
                if (dechiffre != null) {
                    if (dechiffre.identite == ChangementIdentite.Changee) changees += auteur
                    noterAppareils(auteur, listOf(recu.expediteurAppareil), remplacer = false, changees)
                    val evenement = FormatMessages.lire(dechiffre.clair, auteur)
                    if (evenement is EvenementRecu.ClesCouple) surClesCouple(evenement.cles, auteur)
                    val donneesMembre = evenement is EvenementRecu.Profil || evenement is EvenementRecu.Humeur ||
                        evenement is EvenementRecu.ResumeCycle || evenement is EvenementRecu.Sos
                    if (donneesMembre && auteur != moi) {
                        surDonneesMembre(evenement)
                    }
                    val resultats = depot().appliquer(evenement)
                    if (evenement is EvenementRecu.NouveauMessage && resultats.all { it is ResultatMessagerie.Fait }) {
                        recus++
                        val cle = evenement.message.conversation to auteur
                        aAccuser.getOrPut(cle) { mutableListOf() } += evenement.message.id
                    }
                    val retouche = evenement is EvenementRecu.Modification || evenement is EvenementRecu.Suppression
                    if (retouche && resultats.all { it is ResultatMessagerie.Fait }) modifies++
                    if (evenement is EvenementRecu.Reaction && auteur != moi) {
                        reactionAMonMessage(evenement, moi, resultats)?.let { reactions += it }
                    }
                }
                // Les erreurs du stockage local remontent avant l'acquittement : rien n'est perdu.
                traites += recu.seq
                apres = recu.seq
            }
            if (traites.isNotEmpty()) authentifie { api.acquitter(it, traites) }
        } while (releve.suite)

        // Accusés « reçu », au mieux : s'ils échouent, l'auteur verra « envoyé » jusqu'au « lu ».
        if (aAccuser.isNotEmpty()) {
            val espace = authentifie { api.espace(it) }
            for ((cleAccuse, ids) in aAccuser) {
                val (conversation, auteur) = cleAccuse
                if (auteur == moi) continue
                val contenu = FormatMessages.accuse(nouvelId(), conversation, TypeAccuse.Recu, ids, horloge.instant())
                runCatching { deposer(nouvelId(), listOf(auteur), contenu, espace, changees) }
            }
        }
        return Releve(recus, changees, reveilPerime, modifies, reactions)
    }

    /** La réaction vise un de mes messages encore visible : elle mérite une notification. */
    private fun reactionAMonMessage(evenement: EvenementRecu.Reaction, moi: IdMembre, resultats: List<ResultatMessagerie>): ReactionRecue? {
        val message = (resultats.singleOrNull() as? ResultatMessagerie.Fait)?.message ?: return null
        if (message.auteur != moi || message.masque || message.supprimePourTous || message.contenu == null) return null
        return ReactionRecue(evenement.membre, message, evenement.emoji)
    }

    /** Accusé « lu » pour les messages affichés à l'écran (EF-MSG-07). */
    suspend fun accuserLecture(messages: List<Message>) = operation {
        val moi = IdMembre(checkNotNull(compte.lire()).membre)
        val parAuteur = messages.filter { !it.sortant && it.auteur != moi && it.contenu != null }
            .groupBy { it.conversation to it.auteur }
        if (parAuteur.isEmpty()) return@operation
        val espace = authentifie { api.espace(it) }
        val changees = mutableSetOf<IdMembre>()
        for ((cleAccuse, liste) in parAuteur) {
            val (conversation, auteur) = cleAccuse
            val contenu = FormatMessages.accuse(nouvelId(), conversation, TypeAccuse.Lu, liste.map { it.id }, horloge.instant())
            deposer(nouvelId(), listOf(auteur), contenu, espace, changees)
        }
        noterCodesChanges(changees)
    }

    // Données partagées : notes (ENF-SEC-01, docs/notes-synchro.md)

    /**
     * Envoie le trousseau des clés de couple à l'autre membre, chiffré par Signal. Faux tant que
     * personne n'a rejoint l'espace : il faudra réessayer.
     */
    suspend fun envoyerClesCouple(cles: List<CleCouple>): Boolean {
        if (cles.isEmpty()) return false
        return diffuser { id, conversation -> FormatMessages.clesCouple(id, conversation, cles, horloge.instant()) } != null
    }

    // Profils et humeurs (EF-ONB-05, EF-NTF-08)

    /**
     * Envoie le profil de ce téléphone à tous les autres membres. Renvoie les appareils atteints,
     * ou nul tant que personne n'a rejoint l'espace : l'appli recommence quand un appareil apparaît.
     */
    suspend fun envoyerProfil(
        prenom: String,
        sexe: ContenuClair.Sexe,
        couleur: String? = null,
        photo: ByteArray? = null,
    ): Set<String>? =
        diffuser { id, conversation -> FormatMessages.profil(id, conversation, prenom, sexe, horloge.instant(), couleur, photo) }

    /** Envoie les besoins du jour et l'humeur, ou leur retrait ; nul si personne n'a été atteint. */
    suspend fun envoyerHumeur(humeur: ContenuClair.Humeur): Set<String>? =
        diffuser { id, conversation -> FormatMessages.humeur(id, conversation, humeur, horloge.instant()) }

    /**
     * Envoie le résumé du cycle (EF-CYC-12) aux seuls [membres] nommés, jamais aux autres : le
     * serveur ne connaît pas les sexes, c'est l'appli qui choisit. Nul si aucun n'a été atteint.
     */
    suspend fun envoyerResumeCycle(membres: Set<String>, resume: ContenuClair.ResumeCycle): Set<String>? =
        diffuser(pour = membres) { id, conversation -> FormatMessages.resumeCycle(id, conversation, resume, horloge.instant()) }

    // S.O.S (EF-SOS-03 à 10)

    /**
     * Envoie un temps d'une alerte S.O.S, en message urgent : le serveur réveille les destinataires
     * même s'ils semblent connectés. [pour] limite l'envoi à certains membres (l'accusé d'une
     * alerte ne part qu'à son émetteur). Nul si personne n'a été atteint.
     */
    suspend fun envoyerSos(sos: ContenuClair.Sos, pour: Set<String>? = null): Set<String>? =
        diffuser(pour = pour, urgent = true) { id, conversation -> FormatMessages.sos(id, conversation, sos, horloge.instant()) }

    /**
     * Chiffre le contenu fabriqué par [contenu] pour tous les appareils des autres membres (ou des
     * seuls membres [pour]) et le dépose. Renvoie les identifiants de ces appareils, ou nul s'il n'y en a aucun.
     */
    private suspend fun diffuser(
        pour: Set<String>? = null,
        urgent: Boolean = false,
        contenu: (IdMessage, IdConversation) -> ByteArray,
    ): Set<String>? = operation {
        val compteLu = checkNotNull(compte.lire()) { "Téléphone pas encore inscrit" }
        val espace = authentifie { api.espace(it) }
        val autres = espace.membres.filter {
            it.id != compteLu.membre && it.appareils.isNotEmpty() && (pour == null || it.id in pour)
        }
        if (autres.isEmpty()) return@operation null
        val changees = mutableSetOf<IdMembre>()
        val octets = contenu(nouvelId(), IdConversation(compteLu.espace))
        val depose = deposer(nouvelId(), autres.map { IdMembre(it.id) }, octets, espace, changees, urgent)
        noterCodesChanges(changees)
        if (depose) autres.flatMap { m -> m.appareils.map { it.id } }.toSet() else null
    }

    /**
     * Appareils actifs des autres membres (ou des seuls membres [de]), lus sur le serveur ; vide
     * tant que personne n'a rejoint.
     */
    /**
     * Les autres membres encore dans l'espace, lus sur le serveur. Un membre parti (compte
     * effacé, ENF-RGPD-03) est oublié : ses appareils ne sont plus des destinataires.
     */
    suspend fun autresMembres(): Set<String> = operation {
        val moi = checkNotNull(compte.lire()) { "Téléphone pas encore inscrit" }.membre
        val presents = authentifie { api.espace(it) }.membres.map { it.id }.toSet()
        val connus = compte.appareilsConnus()
        val restants = connus.filterKeys { it in presents || it == moi }
        if (restants.size != connus.size) compte.ecrireAppareilsConnus(restants)
        presents - moi
    }

    suspend fun appareilsDesAutres(de: Set<String>? = null): Set<String> = operation {
        val moi = checkNotNull(compte.lire()) { "Téléphone pas encore inscrit" }.membre
        authentifie { api.espace(it) }.membres.filter { it.id != moi && (de == null || it.id in de) }
            .flatMap { m -> m.appareils.map { it.id } }.toSet()
    }

    /**
     * Versions de notes (ou d'évènements, avec [chemin] = [CheminsApi.AGENDA]) déposées après le
     * numéro [depuis], chiffrées par la clé de couple.
     */
    suspend fun releverNotes(depuis: Long, chemin: String = CheminsApi.NOTES): ReleveNotes =
        operation { authentifie { api.releverNotes(it, depuis, LOT_RELEVE, chemin) } }

    /** Dépose une version chiffrée ; une version dépassée lève [ErreurReseau.Http] 409 `version_depassee`. */
    suspend fun deposerNote(id: String, base: Long, contenu: ByteArray, chemin: String = CheminsApi.NOTES): NoteDeposee =
        operation { authentifie { api.deposerNote(it, id, DepotNote(base, contenu), chemin) } }

    // Médias des notes (ADR 0006) : persistants, identifiant choisi par le téléphone

    suspend fun creerMediaNote(id: String, taille: Long): MediaCree =
        operation { authentifie { api.creerMedia(it, taille, persistant = true, id = id) } }

    suspend fun etatMediaNote(id: String): EtatMedia = operation { authentifie { api.etatMedia(it, id) } }

    suspend fun envoyerMorceauNote(id: String, numero: Int, octets: ByteArray): EtatMedia =
        operation { authentifie { api.envoyerMorceau(it, id, numero, octets) } }

    suspend fun terminerMediaNote(id: String): EtatMedia = operation { authentifie { api.terminerMedia(it, id) } }

    suspend fun telechargerMorceauNote(id: String, numero: Int): ByteArray =
        operation { authentifie { api.telechargerMorceau(it, id, numero) } }

    suspend fun supprimerMediaNote(id: String) = operation { authentifie { api.supprimerMedia(it, id) } }

    // Code de sécurité (EF-CPT-04, EF-CPT-09)

    /**
     * Code de sécurité avec le partenaire, ou nul tant que personne n'a rejoint l'espace. En
     * ligne, le téléphone actif du partenaire est lu sur le serveur, et sa clé d'identité prise
     * dans son paquet de clés si aucun message n'a encore été échangé avec lui. Hors ligne, le
     * code vient de la clé déjà retenue.
     */
    suspend fun codeSecurite(): CodeSecuritePartenaire? = operation {
        val moi = checkNotNull(compte.lire()) { "Téléphone pas encore inscrit" }.membre
        val changees = mutableSetOf<IdMembre>()
        val enLigne = try {
            authentifie { api.espace(it) }
        } catch (e: ErreurReseau.HorsLigne) {
            null
        }
        val partenaire: String
        val identite: ByteArray?
        if (enLigne != null) {
            val membre = enLigne.membres.firstOrNull { it.id != moi } ?: return@operation null
            partenaire = membre.id
            val appareil = membre.appareils.firstOrNull()
            if (appareil != null) noterAppareils(IdMembre(partenaire), membre.appareils.map { it.id }, remplacer = true, changees)
            identite = appareil?.let { identiteAppareil(IdMembre(partenaire), it.id, it.numero, changees) }
        } else {
            partenaire = compte.appareilsConnus().keys.firstOrNull { it != moi } ?: return@operation null
            // Plusieurs téléphones connus aux clés différentes : impossible de savoir lequel est le bon.
            identite = compte.appareilsConnus()[partenaire].orEmpty()
                .mapNotNull { withContext(contexte) { moteur.identiteDistante(it) } }
                .distinctBy { it.toList() }.singleOrNull()
        }
        noterCodesChanges(changees)
        CodeSecuritePartenaire(
            membre = IdMembre(partenaire),
            chiffres = identite?.let { withContext(contexte) { moteur.codeSecurite(moi, partenaire, it).chiffres } },
            verification = compte.verifications()[partenaire] ?: VerificationCode.NonVerifie,
            horsLigne = enLigne == null,
        )
    }

    /** Les deux téléphones affichent le même code : le partenaire est vérifié. */
    suspend fun confirmerCode(membre: IdMembre) = operation { compte.ecrireVerification(membre.valeur, VerificationCode.Verifie) }

    /** Le changement de téléphone a été vu ; le code reste à comparer quand ce sera possible. */
    suspend fun ignorerChangement(membre: IdMembre) = operation {
        if (compte.verifications()[membre.valeur] == VerificationCode.Change) {
            compte.ecrireVerification(membre.valeur, VerificationCode.NonVerifie)
        }
    }

    /** Membres dont le code a changé depuis la dernière fois que l'utilisateur l'a vu. */
    suspend fun codesChanges(): Set<IdMembre> = operation {
        compte.verifications().filterValues { it == VerificationCode.Change }.keys.map(::IdMembre).toSet()
    }

    /** Clé d'identité du téléphone [appareil] de [membre], en ouvrant la session si besoin. */
    private suspend fun identiteAppareil(membre: IdMembre, appareil: String, numero: Int, changees: MutableSet<IdMembre>): ByteArray? {
        withContext(contexte) { moteur.identiteDistante(appareil, numero) }?.let { return it }
        val paquet = authentifie { api.paquets(it, membre.valeur) }.paquets.firstOrNull { it.appareil == appareil } ?: return null
        val changement = withContext(contexte) { moteur.ouvrirSession(adresse(paquet.appareil, paquet.numero), paquet.versChiffrement()) }
        if (changement == ChangementIdentite.Changee) changees += membre
        return withContext(contexte) { moteur.identiteDistante(appareil, numero) }
    }

    /** Un nouveau code pour [membres] : il faudra le comparer de nouveau, même s'il était vérifié. */
    private suspend fun noterCodesChanges(membres: Set<IdMembre>) {
        for (membre in membres) compte.ecrireVerification(membre.valeur, VerificationCode.Change)
    }

    // Authentification

    /** Exécute [appel] avec un jeton valable ; s'il est refusé, en redemande un et réessaie une fois. */
    private suspend fun <T> authentifie(appel: suspend (String) -> T): T = try {
        appel(jetonValable())
    } catch (e: ErreurReseau.Http) {
        if (e.statut != 401) throw e
        jeton = null
        appel(jetonValable())
    }

    private suspend fun jetonValable(): String {
        jeton?.let { (valeur, expire) -> if (expire - MARGE_JETON > horloge.millis()) return valeur }
        val appareil = checkNotNull(compte.lire()) { "Téléphone pas encore inscrit" }.appareil
        val defi = api.defi(appareil).defi
        val signature = withContext(contexte) { cle.signer(ContenuSigne.pour(appareil, defi)) }
        val nouveau = api.jeton(DemandeJeton(appareil, defi, signature))
        jeton = nouveau.jeton to nouveau.expireLe
        return nouveau.jeton
    }

    private suspend fun <T> operation(bloc: suspend () -> T): T = verrou.withLock { bloc() }

    /**
     * Chaque téléphone est une adresse Signal distincte, nommée par son identifiant serveur : un
     * nouveau téléphone n'hérite jamais de la session de l'ancien.
     */
    private fun adresse(appareil: String, numero: Int) = AdresseAppareil(appareil, numero)

    /**
     * Retient les appareils vus pour [membre]. Un appareil nouveau pour un membre déjà connu,
     * c'est un téléphone remplacé : le code de sécurité a changé (EF-CPT-09).
     */
    private suspend fun noterAppareils(
        membre: IdMembre,
        ids: Collection<String>,
        remplacer: Boolean,
        changees: MutableSet<IdMembre>,
    ) {
        if (ids.isEmpty()) return
        val connus = compte.appareilsConnus()
        val anciens = connus[membre.valeur].orEmpty()
        val nouveaux = ids.toSet() - anciens
        if (anciens.isNotEmpty() && nouveaux.isNotEmpty()) changees += membre
        val apres = if (remplacer) ids.toSet() else anciens + ids
        if (apres != anciens) compte.ecrireAppareilsConnus(connus + (membre.valeur to apres))
    }

    private fun nouvelId() = IdMessage(UUID.randomUUID().toString())

    companion object {
        private const val LOT_RELEVE = 100
        private const val MARGE_JETON = 60_000L
        private const val SUFFIXE_PARTIEL = ".part"
        private const val DELAI_MENAGE_MS = 60 * 60 * 1000L
        private val aleatoire = SecureRandom()

        private fun nouveauSecret() = ByteArray(32).also(aleatoire::nextBytes)
        private fun sha256(octets: ByteArray) = MessageDigest.getInstance("SHA-256").digest(octets)
    }
}

private fun PreClePublique.versApi() = PreCleApi(id, cle, signature)

private fun PreCleApi.versChiffrement() = PreClePublique(id, cle, signature)

private fun PaquetApi.versChiffrement() = PaquetDestinataire(
    idEnregistrement = idEnregistrement,
    appareil = numero,
    identite = identite,
    preCleSignee = preCleSignee.versChiffrement(),
    preCleKyber = preCleKyber.versChiffrement(),
    preCleUnique = preCleUnique?.versChiffrement(),
)

private fun TypeEnveloppe.versApi() = when (this) {
    TypeEnveloppe.OuvertureSession -> TypeEnveloppeApi.OuvertureSession
    TypeEnveloppe.Message -> TypeEnveloppeApi.Message
}

private fun TypeEnveloppeApi.versChiffrement() = when (this) {
    TypeEnveloppeApi.OuvertureSession -> TypeEnveloppe.OuvertureSession
    TypeEnveloppeApi.Message -> TypeEnveloppe.Message
}
