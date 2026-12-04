package fr.agdc.cocooning.di

import fr.agdc.cocooning.core.medias.LecteurMedias
import fr.agdc.cocooning.core.medias.PreparateurMedias
import fr.agdc.cocooning.core.medias.transcription.TranscripteurVocal
import fr.agdc.cocooning.core.transcription.WhisperLocal
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import fr.agdc.cocooning.core.cycle.donnees.CycleRepository
import fr.agdc.cocooning.core.cycle.donnees.CycleRepositoryLocal
import fr.agdc.cocooning.core.cycle.domaine.CalculateurCycle
import fr.agdc.cocooning.core.cycle.domaine.ReglesPrevues
import fr.agdc.cocooning.core.messagerie.donnees.EvenementRecu
import fr.agdc.cocooning.core.cycle.donnees.room.BaseCycle
import fr.agdc.cocooning.core.cycle.donnees.room.JournalCycleRoom
import fr.agdc.cocooning.core.cycle.donnees.JournalCycle
import fr.agdc.cocooning.core.cycle.rappel.RappelQuestionnaire
import fr.agdc.cocooning.core.cycle.donnees.room.SourceCyclesRoom
import fr.agdc.cocooning.core.notes.donnees.NotesRepository
import fr.agdc.cocooning.core.notes.domaine.ChangementNote
import fr.agdc.cocooning.core.notes.donnees.NotesRepositoryLocal
import fr.agdc.cocooning.core.notes.donnees.room.BaseNotes
import fr.agdc.cocooning.core.notes.donnees.room.SourceNotesRoom
import fr.agdc.cocooning.feature.accueil.ApercuNote
import fr.agdc.cocooning.feature.accueil.ApercuEvenement
import fr.agdc.cocooning.core.agenda.MagasinReglagesAgenda
import fr.agdc.cocooning.core.agenda.domaine.Occurrences
import fr.agdc.cocooning.core.agenda.donnees.AgendaRepository
import fr.agdc.cocooning.core.agenda.donnees.AgendaRepositoryLocal
import fr.agdc.cocooning.core.agenda.donnees.room.BaseAgenda
import fr.agdc.cocooning.core.agenda.donnees.room.SourceAgendaRoom
import fr.agdc.cocooning.core.agenda.rappels.RappelsAgenda
import fr.agdc.cocooning.core.agenda.telephone.AgendaTelephone
import fr.agdc.cocooning.feature.calendrier.DependancesCalendrier
import fr.agdc.cocooning.feature.calendrier.Membre
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import java.time.LocalDateTime
import fr.agdc.cocooning.feature.notes.DependancesNotes
import fr.agdc.cocooning.core.securite.PreferencesChiffrees
import fr.agdc.cocooning.core.securite.sauvegarde.TemoinSecret
import fr.agdc.cocooning.feature.verrou.CleBiometrie
import fr.agdc.cocooning.feature.verrou.MagasinVerrouPreferences
import fr.agdc.cocooning.feature.verrou.TextesVerrou
import fr.agdc.cocooning.feature.verrou.Verrou
import fr.agdc.cocooning.feature.verrou.domaine.ResultatSaisie
import fr.agdc.cocooning.feature.donnees.DonneesPersonnelles
import fr.agdc.cocooning.feature.donnees.VerificationCode
import fr.agdc.cocooning.core.securite.sauvegarde.SauvegardeCocooning
import fr.agdc.cocooning.feature.accueil.AccueilRepository
import fr.agdc.cocooning.feature.accueil.AccueilRepositoryLocal
import fr.agdc.cocooning.feature.cycle.DependancesCycle
import fr.agdc.cocooning.feature.cycle.PartageBesoins
import fr.agdc.cocooning.feature.cycle.DependancesPartageCycle
import fr.agdc.cocooning.core.cycle.donnees.joursCalendrier
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import fr.agdc.cocooning.feature.sauvegarde.CoffreCocooning
import fr.agdc.cocooning.feature.sauvegarde.DependancesSauvegarde
import fr.agdc.cocooning.feature.sauvegarde.FichiersAndroid
import fr.agdc.cocooning.feature.sauvegarde.SuiviSauvegardePreferences
import fr.agdc.cocooning.BuildConfig
import fr.agdc.cocooning.core.chiffrement.MoteurSignal
import fr.agdc.cocooning.core.chiffrement.room.BaseSignal
import fr.agdc.cocooning.core.chiffrement.room.StockageSignalRoom
import fr.agdc.cocooning.core.messagerie.domaine.IdMembre
import fr.agdc.cocooning.core.messagerie.donnees.MessagerieRepository
import fr.agdc.cocooning.core.messagerie.donnees.MessagerieRepositoryLocal
import fr.agdc.cocooning.core.messagerie.donnees.room.BaseMessagerie
import fr.agdc.cocooning.core.messagerie.donnees.room.SourceMessagesRoom
import fr.agdc.cocooning.core.messagerie.donnees.room.SourceTranscriptionsRoom
import fr.agdc.cocooning.core.reseau.ApiKtor
import fr.agdc.cocooning.core.reseau.CleAppareilKeystore
import fr.agdc.cocooning.core.reseau.MagasinCompteChiffre
import fr.agdc.cocooning.core.reseau.ServiceMessagerie
import fr.agdc.cocooning.core.reseau.ServiceMessagerieReseau
import fr.agdc.cocooning.core.reseau.Synchroniseur
import fr.agdc.cocooning.core.reseau.EtatInscription
import fr.agdc.cocooning.core.reseau.RapportSynchro
import fr.agdc.cocooning.core.reseau.ReactionRecue
import fr.agdc.cocooning.core.synchro.ConfigSynchro
import fr.agdc.cocooning.core.synchro.OptionsFirebase
import fr.agdc.cocooning.core.synchro.SourceSynchro
import fr.agdc.cocooning.core.synchro.ApercuMessages
import fr.agdc.cocooning.feature.configuration.DependancesConfiguration
import fr.agdc.cocooning.feature.configuration.VerificateurSosAndroid
import fr.agdc.cocooning.core.synchro.Synchronisation
import fr.agdc.cocooning.protocole.api.ReveilApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.withLock
import fr.agdc.cocooning.core.profil.EcranVerrouille
import fr.agdc.cocooning.core.profil.NotificationsVerrou
import fr.agdc.cocooning.core.profil.EcransCycle
import fr.agdc.cocooning.core.profil.changerMaHumeur
import fr.agdc.cocooning.core.profil.EnvoiHumeur
import fr.agdc.cocooning.core.profil.EtatProfils
import fr.agdc.cocooning.core.profil.MagasinProfils
import fr.agdc.cocooning.core.profil.MagasinProfilsSurnommes
import fr.agdc.cocooning.core.profil.Sexe
import fr.agdc.cocooning.core.profil.MagasinProfilsPreferences
import fr.agdc.cocooning.core.profil.PhotosProfils
import fr.agdc.cocooning.core.profil.PhotosProfilsPreferences
import fr.agdc.cocooning.core.profil.ModeCycle
import fr.agdc.cocooning.core.synchro.NotificationsSynchro
import fr.agdc.cocooning.feature.accueil.ProfilAccueil
import fr.agdc.cocooning.feature.humeur.DependancesHumeur
import fr.agdc.cocooning.feature.parcours.DependancesParcours
import java.time.Instant
import java.time.ZoneId
import fr.agdc.cocooning.feature.sos.CentraleSos
import fr.agdc.cocooning.feature.sos.MagasinSos
import fr.agdc.cocooning.feature.sos.PrenomsSos
import fr.agdc.cocooning.feature.sos.TransportSos
import fr.agdc.cocooning.protocole.contenu.ContenuClair

/**
 * Injection de dépendances à la main : un seul objet, créé par [fr.agdc.cocooning.CocooningApplication],
 * qui fournit les dépôts aux ViewModel. Le cycle est stocké sur le téléphone (Room chiffré par SQLCipher) ; le reste
 * est encore fictif. Il sera remplacé par Hilt (ou complété) quand les autres données arriveront.
 */
class ConteneurApp(context: Context) {
    private val appContext = context.applicationContext

    private val baseCycle: BaseCycle by lazy { BaseCycle.creer(appContext) }
    private val baseNotes: BaseNotes by lazy { BaseNotes.creer(appContext) }
    private val baseAgenda: BaseAgenda by lazy { BaseAgenda.creer(appContext) }

    /**
     * Préférences de l'application, chiffrées (ENF-SEC-04). Aucune ancienne SharedPreferences à
     * migrer à ce jour : `osmdroid.xml` appartient à la bibliothèque de carte et reste en clair.
     * Une préférence en clair ajoutée par erreur se migre en ajoutant son nom à la liste.
     */
    val preferences: DataStore<Preferences> by lazy {
        PreferencesChiffrees.ouvrir(appContext, NOM_PREFERENCES, anciennesPreferences = emptyList())
    }

    /**
     * Sauvegarde pour le changement de téléphone (EF-CPT-08). L'accès à la base reste paresseux :
     * au premier lancement, la restauration remplace le fichier avant que Room ne l'ouvre.
     */
    private val sauvegarde: SauvegardeCocooning by lazy {
        SauvegardeCocooning(
            appContext,
            // Jamais BaseSignal : les clés de messagerie ne quittent pas le téléphone (ADR 0003).
            bases = mapOf(
                BaseCycle.NOM to { BaseCycle.pourSauvegarde(baseCycle)() },
                BaseMessagerie.NOM to { BaseMessagerie.pourSauvegarde(baseMessagerie)() },
                BaseNotes.NOM to { BaseNotes.pourSauvegarde(baseNotes)() },
                BaseAgenda.NOM to { BaseAgenda.pourSauvegarde(baseAgenda)() },
            ),
            preferences = mapOf(NOM_PREFERENCES to preferences),
        )
    }

    /** Ce dont les écrans de sauvegarde ont besoin. */
    val dependancesSauvegarde: DependancesSauvegarde by lazy {
        val suivi = SuiviSauvegardePreferences(
            preferences,
            // Une installation mise à jour qui a déjà des données ne revoit pas l'accueil.
            donneesDejaPresentes = { appContext.getDatabasePath(BaseCycle.NOM).exists() },
        )
        DependancesSauvegarde(
            coffre = CoffreCocooning(sauvegarde),
            fichiers = FichiersAndroid(appContext),
            suivi = suivi,
            // Sauvegarde quotidienne et transfert par QR code (EF-CPT-08 et 09).
            serveur = ServeurSauvegardeApp(api, { synchroniseur }) { messagerieReseau.etat() == EtatInscription.Inscrit },
            suiviAuto = suivi,
        )
    }

    /** API du serveur Cocooning ; les appels authentifiés passent par le [synchroniseur]. */
    private val api by lazy {
        ApiKtor.pour(BuildConfig.SERVEUR) { android.util.Log.w("Cocooning", "Serveur injoignable", it) }
    }

    private val baseMessagerie: BaseMessagerie by lazy { BaseMessagerie.creer(appContext) }
    private val baseSignal: BaseSignal by lazy { BaseSignal.creer(appContext) }
    private val compte by lazy { MagasinCompteChiffre(preferences) }

    /** Dépôt des messages, créé une fois le membre connu (après l'inscription). */
    private var depotMessages: MessagerieRepository? = null

    /**
     * Médias de la messagerie, toujours chiffrés (ENF-SEC-03). Dans le dossier « sans
     * sauvegarde » d'Android : jamais copiés dans le nuage de Google, et hors de la sauvegarde
     * EF-CPT-08 (trop lourds ; choix du 30/11/2026).
     */
    private val dossierMedias by lazy { java.io.File(appContext.noBackupFilesDir, "medias") }

    /** Compression et chiffrement des photos, GIF, vidéos et notes vocales avant envoi. */
    val preparateurMedias by lazy { PreparateurMedias(appContext, dossierMedias) }

    /**
     * Médias des notes (images, dessins, vocaux), chiffrés, hors sauvegarde comme ceux des
     * messages : le serveur les garde tant qu'une note les cite, un téléphone restauré les
     * retélécharge (ADR 0006).
     */
    private val mediasNotes by lazy {
        fr.agdc.cocooning.core.notes.medias.MediasNotes(java.io.File(appContext.noBackupFilesDir, "medias-notes"), ServeurMediasSynchroniseur(synchroniseur))
    }

    private val imagesNotes by lazy {
        ImagesNotesApp(PreparateurMedias(appContext, java.io.File(appContext.noBackupFilesDir, "medias-notes")), mediasNotes) { synchronisation.demanderSynchro() }
    }

    private val vocauxNotes by lazy {
        VocauxNotesApp(
            context = appContext,
            dossier = java.io.File(appContext.noBackupFilesDir, "medias-notes"),
            medias = mediasNotes,
            moteur = { son -> whisper.transcrire(son) },
            transcriptionPossible = { whisper.disponible },
            demanderSynchro = { synchronisation.demanderSynchro() },
        )
    }

    /** Affichage et lecture des médias, déchiffrés en mémoire ou au fil de la lecture. */
    val lecteurMedias by lazy { LecteurMedias(appContext, dossierMedias) }

    /**
     * Texte des notes vocales, tiré sur ce téléphone par Whisper (aucun envoi), gardé dans la
     * base chiffrée de la messagerie et effacé avec le message.
     */
    /** Un seul moteur Whisper pour la messagerie et les notes : son modèle pèse plusieurs centaines de Mo. */
    private val whisper by lazy { WhisperLocal(appContext) }

    val transcripteur by lazy {
        TranscripteurVocal(
            dossier = dossierMedias,
            moteur = { son -> whisper.transcrire(son) },
            source = SourceTranscriptionsRoom(baseMessagerie),
            estDisponible = { whisper.disponible },
        )
    }

    private val synchroniseur: Synchroniseur by lazy {
        Synchroniseur(
            api = api,
            cle = CleAppareilKeystore(),
            compte = compte,
            moteur = MoteurSignal(StockageSignalRoom(baseSignal)),
            fournirDepot = ::depot,
            surClesCouple = { cles, _ -> trousseau.ajouter(cles) },
            surDonneesMembre = { evenement ->
                when (evenement) {
                    is EvenementRecu.ResumeCycle -> synchroCycle.recevoir(evenement)
                    is EvenementRecu.Sos -> sos.recevoir(evenement.auteur.valeur, evenement.sos, evenement.le)
                    else -> synchroProfils.recevoir(evenement)
                }
            },
            dossierMedias = dossierMedias,
        )
    }

    /**
     * Le S.O.S (cahier, section 6) : alertes, positions et accusés passent par la messagerie
     * Signal, en messages urgents ; le serveur ne lit ni l'alerte ni la position.
     */
    val sos: CentraleSos by lazy {
        CentraleSos(
            context = appContext,
            magasin = MagasinSos(preferences),
            transport = object : TransportSos {
                override suspend fun envoyer(sos: ContenuClair.Sos, pour: Set<String>?): Boolean =
                    messagerieReseau.etat() == EtatInscription.Inscrit && synchroniseur.envoyerSos(sos, pour) != null

                override suspend fun relever() {
                    if (messagerieReseau.etat() == EtatInscription.Inscrit) synchronisation.synchroniserMaintenant()
                }
            },
            prenoms = object : PrenomsSos {
                override fun moi(): String = etatProfils.value.moi?.prenom.orEmpty()
                override fun de(membre: String): String? = etatProfils.value.autres[membre]?.prenom
                override fun partenaire(): String = etatProfils.value.autres.values.firstOrNull()?.prenom ?: PARTENAIRE_INCONNU_MAJ
            },
        )
    }

    /**
     * Verrou de l'appli (EF-CPT-01 et 07). Son code ne peut pas être celui d'annulation du S.O.S,
     * qui doit rester secret : le code du verrou se tape devant d'autres personnes.
     */
    val verrou: Verrou by lazy {
        Verrou(
            magasin = MagasinVerrouPreferences(preferences),
            cle = CleBiometrie(),
            portee = portee,
            // Un redémarrage du téléphone verrouille toujours l'appli.
            numeroDemarrage = {
                android.provider.Settings.Global.getInt(appContext.contentResolver, android.provider.Settings.Global.BOOT_COUNT, -1)
            },
            estCodeAnnulation = { code ->
                val temoin = sos.etat.value.reglages.temoinCode
                temoin != null && TemoinSecret.verifier(code, temoin, TemoinSecret.Usage.CodeAnnulationSos)
            },
        )
    }

    /** Prénoms, sexes et humeurs des membres (EF-ONB, EF-NTF-08), dans les préférences chiffrées. */
    val profils: MagasinProfils by lazy { MagasinProfilsPreferences(preferences) }

    /**
     * Les mêmes profils, l'autre membre nommé par son surnom quand ce téléphone lui en a donné un :
     * pour tout ce qui s'affiche (écrans, notifications). Les envois restent sur [profils].
     */
    val profilsAffiches: MagasinProfils by lazy { MagasinProfilsSurnommes(profils) }

    /** Photos de profil (EF-CPT-05), la mienne et celles des autres membres. */
    val photosProfils: PhotosProfils by lazy { PhotosProfilsPreferences(preferences) }

    /**
     * Dernier état connu des profils, pour les lectures sans attente (auteur d'une note, S.O.S),
     * surnoms appliqués : seulement pour l'affichage.
     */
    val etatProfils: StateFlow<EtatProfils> by lazy {
        profilsAffiches.etat.stateIn(portee, SharingStarted.Eagerly, EtatProfils())
    }

    private val synchroProfils by lazy {
        SynchroProfilsApp(synchroniseur, profils, photosProfils, notifier = ::notifierHumeur)
    }

    /** Vrai pendant la plage « ne pas déranger Cocooning » (EF-NTF-05). Le S.O.S ne la consulte jamais. */
    private suspend fun silencieux(): Boolean {
        val heure = LocalTime.now()
        return profils.lire().notifications.silence.couvre(heure.hour * 60 + heure.minute)
    }

    private val notificationsNotes = NotificationsNotes()

    /**
     * Notes changées par l'autre membre (EF-NTF-04) : une notification qui les résume, sauf si
     * l'appli est à l'écran ou si les notes sont coupées dans Réglages > Notifications.
     */
    private suspend fun notifierNotes(changements: List<ChangementNote>) {
        if (changements.isEmpty()) return
        val etat = profilsAffiches.lire()
        if (!etat.notifications.notes || synchronisation.auPremierPlan) return
        val texte = notificationsNotes.ajouter(changements) { etat.autres[it]?.prenom ?: PARTENAIRE_INCONNU_MAJ }
        if (texte == null) {
            NotificationsSynchro.effacerNotes(appContext)
        } else {
            NotificationsSynchro.notesModifiees(appContext, texte, silencieux(), ecranVerrouille())
        }
    }

    /** L'onglet Notes est ouvert : sa notification n'a plus lieu d'être. */
    fun notesVues() {
        notificationsNotes.oublier()
        NotificationsSynchro.effacerNotes(appContext)
    }

    /**
     * Ce que les notifications montrent sur l'écran verrouillé (EF-NTF-06). Appelée avant chaque
     * notification : attend aussi les réglages du verrou de l'appli, qui peut tout rendre neutre.
     */
    private suspend fun ecranVerrouille(): EcranVerrouille {
        verrou.pret()
        return profils.lire().notifications.ecranVerrouille
    }

    /**
     * Tant que le verrou de l'appli demande son code, les notifications ne montrent rien de
     * personnel, même téléphone déverrouillé. Le code tapé, elles montrent de nouveau leur contenu.
     */
    fun brancherVerrouNotifications() {
        NotificationsVerrou.appliVerrouillee = verrou::exigeraitCode
        portee.launch {
            verrou.etat.map { it.charge && it.verrouille }.distinctUntilChanged().collect {
                NotificationsVerrou.rattraper(appContext)
            }
        }
    }

    private val alarmeCycle by lazy { AlarmeCycle(appContext) }

    /** Réveil à l'heure d'envoi des alertes du cycle : sans réseau, avec ce qui est déjà reçu. */
    suspend fun surAlarmeCycle() {
        synchroCycle.verifierAlertes()
        planifierAlarmeCycle(profils.lire())
    }

    private fun planifierAlarmeCycle(etat: EtatProfils) =
        alarmeCycle.planifier(etat.notifications.heureCycle.takeIf { etat.moi?.sexe == Sexe.Homme && etat.resumesCycle.isNotEmpty() })

    /**
     * Garde l'alarme de l'heure d'envoi à jour, et affiche aussitôt ce qui n'attend plus quand
     * l'heure ou les alertes changent. Appelé une fois, au démarrage de l'appli.
     */
    fun demarrerAlertesCycle() {
        portee.launch {
            profils.etat
                .distinctUntilChanged { a, b ->
                    a.moi?.sexe == b.moi?.sexe && a.resumesCycle == b.resumesCycle &&
                        a.alertesCycle == b.alertesCycle && a.notifications.heureCycle == b.notifications.heureCycle
                }
                .collectLatest { etat ->
                    runCatching {
                        planifierAlarmeCycle(etat)
                        if (etat.moi?.sexe == Sexe.Homme) synchroCycle.verifierAlertes()
                    }.onFailure { android.util.Log.w("Cocooning", "Alertes du cycle impossibles", it) }
                }
        }
    }

    private suspend fun notifierHumeur(membre: String, envoi: EnvoiHumeur?) {
        val profil = profilsAffiches.lire().autres[membre]
        if (envoi == null || !envoi.actif(Instant.now(), ZoneId.systemDefault())) {
            NotificationsSynchro.effacerHumeur(appContext, membre)
        } else if (profils.lire().notifications.humeur) {
            // Seulement si l'humeur n'est pas coupée dans Réglages > Notifications ; la carte de l'accueil reste dans tous les cas (EF-NTF-10).
            NotificationsSynchro.humeurRecue(appContext, membre, envoi.resume(profil?.prenom ?: PARTENAIRE_INCONNU_MAJ, profil?.sexe), silencieux(), ecranVerrouille())
        }
    }

    /** Résumé filtré du cycle vers monsieur (EF-CYC-12), notifications de phase (EF-NTF-01 et 03). */
    private val synchroCycle by lazy {
        SynchroCycleApp(
            envoyer = { membres, resume -> synchroniseur.envoyerResumeCycle(membres, resume) },
            appareilsDe = { synchroniseur.appareilsDesAutres(it) },
            magasin = profilsAffiches,
            etatCycle = { jour -> CalculateurCycle.etat(cycle.historique().first(), cycle.parametres().first(), jour) },
            projetBebe = { cycle.parametres().first().projetBebe },
            notifier = { notification ->
                when (notification) {
                    is NotificationCycle.Phase -> NotificationsSynchro.cycleRecu(appContext, notification.membre, notification.texte, false, silencieux(), ecranVerrouille())
                    is NotificationCycle.AvantRegles -> NotificationsSynchro.cycleRecu(appContext, notification.membre, notification.texte, true, silencieux(), ecranVerrouille())
                    is NotificationCycle.Effacer -> NotificationsSynchro.effacerCycle(appContext, notification.membre)
                }
            },
        )
    }

    /**
     * Prénom de l'autre membre (le premier, en V1 il n'y en a qu'un), ou « ton partenaire » tant
     * que son profil n'est pas arrivé.
     */
    val prenomPartenaire: Flow<String> by lazy {
        etatProfils.map { it.autres.values.firstOrNull()?.prenom ?: PARTENAIRE_INCONNU }.distinctUntilChanged()
    }

    /** Ce dont le parcours du premier lancement a besoin. */
    val dependancesParcours: DependancesParcours by lazy {
        DependancesParcours(
            profils = profils,
            messagerie = messagerie,
            inviter = { synchroniseur.inviter().let { it.code to it.expireLe } },
            demanderSynchro = { synchronisation.demanderSynchro() },
            terminer = { dependancesSauvegarde.suivi.terminerPremierLancement() },
        )
    }

    /** Configuration guidée et Réglages (EF-ONB-11 à 19). */
    val dependancesConfiguration: DependancesConfiguration by lazy {
        DependancesConfiguration(
            // Surnoms appliqués : « Ce que Mon cœur voit », « Partage de Mon cœur ».
            profils = profilsAffiches,
            sauvegardeFaite = dependancesSauvegarde.suivi.dernierExport.map { it != null }.distinctUntilChanged(),
            sos = VerificateurSosAndroid(appContext),
            portee = portee,
            resumeVerrou = verrou.etat.map { TextesVerrou.resume(it.reglages) }.distinctUntilChanged(),
        )
    }

    val dependancesHumeur: DependancesHumeur by lazy {
        DependancesHumeur(profils = profilsAffiches, demanderSynchro = { synchronisation.demanderSynchro() })
    }

    /** Clés de couple des notes partagées (ENF-SEC-01), dans les préférences chiffrées. */
    private val trousseau by lazy { TrousseauPreferences(preferences) }

    /** « En train d'écrire » (EF-MSG-07), par la WebSocket, chiffré par la clé de couple. */
    val ecriture by lazy { EcritureApp(portee, synchroniseur, synchronisation, trousseau) }

    private val synchroNotes by lazy {
        SynchroNotesApp(synchroniseur, trousseau, notesLocales, mediasNotes, espace = {
            compte.lire()?.also { membreLocal = it.membre }?.espace
        })
    }

    private val verrouDepot = kotlinx.coroutines.sync.Mutex()

    private suspend fun depot(): MessagerieRepository = verrouDepot.withLock {
        depotMessages ?: run {
            val membre = compte.lire() ?: error("Téléphone pas encore inscrit")
            MessagerieRepositoryLocal(SourceMessagesRoom(baseMessagerie), IdMembre(membre.membre)).also { depotMessages = it }
        }
    }

    private val messagerieReseau: ServiceMessagerie by lazy { ServiceMessagerieReseau(synchroniseur, compte, ::depot) }

    /** Augmente à chaque inscription : la pastille relit alors les non lus du nouveau compte. */
    private val inscriptions = MutableStateFlow(0)

    /** Messagerie chiffrée de bout en bout avec le serveur Cocooning (ADR 0003 et 0004). */
    val messagerie: ServiceMessagerie by lazy {
        ServiceMessagerieSynchronisee(messagerieReseau, onInscrit = { inscriptions.update { it + 1 } }) { synchronisation }
    }

    /**
     * La messagerie à jour appli fermée : WorkManager, réveil FCM ou ntfy, WebSocket au premier
     * plan. Réglages dans config/cocooning.properties (ENF-CONF-01).
     */
    val synchronisation: Synchronisation by lazy {
        Synchronisation(
            context = appContext,
            source = object : SourceSynchro {
                override suspend fun inscrit() = messagerieReseau.etat() == EtatInscription.Inscrit
                override suspend fun synchroniser(): RapportSynchro {
                    // Déverrouillage pas encore reçu (appli en arrière-plan) : les notifications neutres montrent leur contenu.
                    // Délai du verrou de l'appli écoulé entre-temps : elles redeviennent toutes neutres.
                    verrou.pret()
                    NotificationsVerrou.rattraper(appContext)
                    val rapport = synchroniseur.synchroniser()
                    // Les notes ne bloquent jamais la messagerie : un échec sera repris à la prochaine relève.
                    try {
                        synchroNotes.synchroniser()?.let { notifierNotes(it.changements) }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        android.util.Log.w("Cocooning", "Synchro des notes impossible", e)
                    }
                    try {
                        synchroAgenda.synchroniser()
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        android.util.Log.w("Cocooning", "Synchro du calendrier impossible", e)
                    }
                    // Après un redémarrage du téléphone, la première synchro repose l'alarme des rappels.
                    runCatching { rappelsAgenda.verifier() }
                    try {
                        synchroProfils.synchroniser()
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        android.util.Log.w("Cocooning", "Envoi du profil ou de l'humeur impossible", e)
                    }
                    try {
                        synchroCycle.synchroniser()
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        android.util.Log.w("Cocooning", "Partage du cycle impossible", e)
                    }
                    return rapport
                }
                override suspend fun enregistrerReveil(reveil: ReveilApi) = synchroniseur.changerReveil(reveil)
                override suspend fun jeton(): String = synchroniseur.jetonTempsReel()
                override suspend fun notifierMessages(): Boolean = profils.lire().notifications.messages
                override suspend fun silencieux(): Boolean = this@ConteneurApp.silencieux()
                override suspend fun ecranVerrouille(): EcranVerrouille = this@ConteneurApp.ecranVerrouille()
                override suspend fun apercuMessages(): ApercuMessages? {
                    val conversation = synchroniseur.conversation() ?: return null
                    return ApercuNotification.construire(depot(), conversation, profilsAffiches.lire(), photosProfils)
                }
                override suspend fun notifierReactions(): Boolean = profils.lire().notifications.reactions
                override suspend fun apercuReaction(reaction: ReactionRecue): ApercuMessages? =
                    ApercuNotification.reaction(reaction, profilsAffiches.lire(), photosProfils)
            },
            config = ConfigSynchro(
                adresseServeur = BuildConfig.SERVEUR,
                adresseNtfy = BuildConfig.NTFY,
                firebase = OptionsFirebase(
                    cleApi = BuildConfig.FIREBASE_CLE_API,
                    idAppli = BuildConfig.FIREBASE_ID_APPLI,
                    idProjet = BuildConfig.FIREBASE_ID_PROJET,
                    idExpediteur = BuildConfig.FIREBASE_ID_EXPEDITEUR,
                ),
            ),
            preferences = preferences,
            journal = { texte, erreur -> android.util.Log.i("Cocooning", texte, erreur) },
        )
    }

    /** Chaque saisie demande une synchro : le résumé partagé (EF-CYC-12) suit sans attendre la relève. */
    val cycle: CycleRepository by lazy {
        CycleRepositoryApresSaisie(CycleRepositoryLocal(SourceCyclesRoom(baseCycle))) {
            if (etatProfils.value.partageCycle.actif) synchronisation.demanderSynchro()
        }
    }

    /** Membre de ce téléphone, lu une fois ; « moi » tant que le téléphone n'est pas inscrit. */
    @Volatile private var membreLocal: String? = null
    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Notes partagées (EF-NOT), rangées sur ce téléphone et synchronisées par le serveur,
     * chiffrées par la clé de couple (docs/notes-synchro.md, option A). Chaque écriture demande
     * une synchro au plus tôt.
     */
    private val notesLocales: NotesRepositoryLocal by lazy {
        portee.launch { membreLocal = runCatching { compte.lire()?.membre }.getOrNull() }
        NotesRepositoryLocal(
            SourceNotesRoom(baseNotes),
            auteur = { membreLocal ?: AUTEUR_LOCAL },
            apresEcriture = { synchronisation.demanderSynchro() },
        )
    }

    val notes: NotesRepository get() = notesLocales

    // Calendrier commun (EF-CAL-01 à 05)

    /** Réglages du calendrier propres à ce téléphone (copie, agendas importés, rappels). */
    private val reglagesAgenda by lazy { MagasinReglagesAgenda(preferences) }

    private val agendaTelephone by lazy { AgendaTelephone(appContext) }

    /** Change à chaque autorisation ou réglage de la copie : relance la recopie dans l'agenda du téléphone. */
    private val copieRelancee = MutableStateFlow(0)

    /**
     * Évènements rangés sur ce téléphone, partagés par le serveur sous la clé de couple
     * (docs/calendrier.md). Chaque écriture demande une synchro au plus tôt.
     */
    private val agendaLocal: AgendaRepositoryLocal by lazy {
        portee.launch { membreLocal = runCatching { compte.lire()?.membre }.getOrNull() }
        AgendaRepositoryLocal(
            SourceAgendaRoom(baseAgenda),
            auteur = { membreLocal ?: AUTEUR_LOCAL },
            apresEcriture = { synchronisation.demanderSynchro() },
        )
    }

    val agenda: AgendaRepository get() = agendaLocal

    private val synchroAgenda by lazy {
        SynchroAgendaApp(synchroniseur, trousseau, agendaLocal, espace = {
            compte.lire()?.also { membreLocal = it.membre }?.espace
        })
    }

    /** Rappels des évènements qui concernent ce membre (EF-CAL-02). */
    val rappelsAgenda: RappelsAgenda by lazy {
        RappelsAgenda(
            appContext,
            reglagesAgenda,
            evenements = { agendaLocal.evenements().first() },
            membre = { membreLocal ?: runCatching { compte.lire()?.membre }.getOrNull() ?: AUTEUR_LOCAL },
            affiches = { profils.lire().notifications.calendrier },
            silencieux = ::silencieux,
            ecranVerrouille = ::ecranVerrouille,
        )
    }

    /** L'autre membre, pour « Pour qui » et les libellés (le premier : en V1 il n'y en a qu'un). */
    private val partenaireAgenda: Flow<Membre?> by lazy {
        etatProfils.map { etat -> etat.autres.entries.firstOrNull()?.let { Membre(it.key, it.value.prenom) } }.distinctUntilChanged()
    }

    val dependancesCalendrier: DependancesCalendrier by lazy {
        DependancesCalendrier(
            depot = agenda,
            reglages = reglagesAgenda,
            telephone = agendaTelephone,
            moi = { membreLocal ?: AUTEUR_LOCAL },
            partenaire = partenaireAgenda,
            jours = jours,
            copieChangee = { copieRelancee.update { it + 1 } },
            cycleDisponible = suitSonCycle,
            reglesPrevues = reglesPrevues,
            reglesPartagees = reglesPartagees,
        )
    }

    /** Vrai sur le téléphone qui suit son propre cycle (madame). */
    private val suitSonCycle: Flow<Boolean> by lazy { modeCycle.map { it == ModeCycle.SuiviPersonnel }.distinctUntilChanged() }

    /**
     * Prochaines règles prévues (EF-CAL-06), calculées sur ce téléphone. Vide chez monsieur : sa
     * base du cycle n'est jamais ouverte.
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val reglesPrevues: Flow<List<ClosedRange<LocalDate>>> by lazy {
        suitSonCycle.flatMapLatest { suit ->
            if (!suit) {
                kotlinx.coroutines.flow.flowOf(emptyList())
            } else {
                combine(cycle.historique(), cycle.parametres(), jours) { historique, parametres, jour ->
                    ReglesPrevues.periodes(CalculateurCycle.etat(historique, parametres, jour), jour)
                }
            }
        }.distinctUntilChanged()
    }

    /**
     * Règles prévues qu'une partenaire partage pour l'agenda de monsieur (EF-CAL-06, accord à part
     * dans EF-CYC-12). Tirées du résumé reçu : vides chez madame et dès qu'elle coupe.
     */
    private val reglesPartagees: Flow<List<ClosedRange<LocalDate>>> by lazy {
        etatProfils.map(ReglesAgendaPartagees::recues).distinctUntilChanged()
    }

    /**
     * Copie dans l'agenda « Cocooning » du téléphone (EF-CAL-03) et rappels, tenus à jour à chaque
     * changement du calendrier ou des réglages. Appelé une fois, au démarrage de l'appli.
     */
    @OptIn(kotlinx.coroutines.FlowPreview::class)
    fun demarrerCalendrier() {
        rappelsAgenda.creerCanal()
        portee.launch {
            val regles = combine(suitSonCycle, reglesPrevues, reglesPartagees) { suit, propres, partagees -> Triple(suit, propres, partagees) }
            combine(agendaLocal.evenements(), reglagesAgenda.reglages, copieRelancee, regles) { evenements, reglages, _, (suit, propres, partagees) ->
                // Règles prévues (EF-CAL-06) : seulement dans cet agenda local, jamais en ligne.
                // Chez monsieur, celles que madame partage : retirées dès qu'elle coupe ce partage.
                val cycleCopie = ReglesAgendaPartagees.aCopier(reglages, suit, propres, partagees, ZoneId.systemDefault())
                Triple(evenements, reglages, cycleCopie)
            }
                .debounce(500)
                .collectLatest { (evenements, reglages, cycleCopie) ->
                    if (reglages.copieTelephone) agendaTelephone.recopier(evenements + cycleCopie) else agendaTelephone.retirerCopie()
                    runCatching { rappelsAgenda.verifier() }.onFailure { android.util.Log.w("Cocooning", "Rappels impossibles", it) }
                }
        }
    }

    /**
     * Prochain évènement à venir ou en cours, pour la carte de l'accueil : Cocooning et agendas du
     * téléphone choisis, dans les 30 jours. Nul s'il n'y en a pas : la carte disparaît.
     */
    private val prochainEvenement: Flow<ApercuEvenement?> by lazy {
        val minutes = kotlinx.coroutines.flow.flow {
            while (true) {
                emit(Unit)
                kotlinx.coroutines.delay(60_000)
            }
        }
        combine(agendaLocal.evenements(), reglagesAgenda.reglages, minutes) { evenements, reglages, _ ->
            val zone = ZoneId.systemDefault()
            val maintenant = LocalDateTime.now(zone)
            val fin = maintenant.toLocalDate().plusDays(30).atStartOfDay()
            val occurrences = Occurrences.entre(evenements, maintenant, fin, zone) +
                agendaTelephone.occurrences(reglages.agendasImportes, maintenant, fin, zone)
            occurrences.filter { it.fin > maintenant }.minWithOrNull(compareBy({ it.debut }, { !it.journee }))?.let { occ ->
                ApercuEvenement(
                    titre = occ.titre,
                    jour = maxOf(occ.debut.toLocalDate(), maintenant.toLocalDate()),
                    heure = occ.debut.toLocalTime().takeUnless { occ.journee || occ.debut.toLocalDate() < maintenant.toLocalDate() },
                    lieu = occ.lieu.takeIf { it.isNotBlank() },
                )
            }
        }.distinctUntilChanged().flowOn(Dispatchers.IO)
    }

    val dependancesNotes: DependancesNotes by lazy {
        DependancesNotes(
            reglages = ReglagesNotesPreferences(preferences),
            images = imagesNotes,
            vocaux = vocauxNotes,
            garde = GardeNotesApp(verrou),
            depot = notes,
            nomAuteur = { auteur ->
                if (auteur == AUTEUR_LOCAL || auteur == membreLocal) "toi"
                else etatProfils.value.autres[auteur]?.prenom ?: PARTENAIRE_INCONNU
            },
        )
    }

    /** Ce que l'onglet Cycle montre à ce téléphone, selon les sexes (EF-ONB-07 et 08). */
    val modeCycle: Flow<ModeCycle> by lazy {
        etatProfils.map { EcransCycle.mode(it.moi, it.autres) }.distinctUntilChanged()
    }

    val accueil: AccueilRepository by lazy {
        AccueilRepositoryLocal(
            // Jamais ouverte pour un homme : sa base du cycle n'est même pas créée (EF-ONB-07).
            { cycle },
            profil = etatProfils.map { etat ->
                ProfilAccueil(
                    prenom = etat.moi?.prenom.orEmpty(),
                    prenomPartenaire = etat.autres.values.firstOrNull()?.prenom ?: PARTENAIRE_INCONNU,
                    suitSonCycle = EcransCycle.mode(etat.moi, etat.autres) == ModeCycle.SuiviPersonnel,
                    partage = if (etat.moi?.sexe == Sexe.Homme) cartePartageCycle(etat) else null,
                )
            }.distinctUntilChanged(),
            notesEpinglees = notes.notes().map { liste ->
                liste.filter { it.epinglee }.map { note ->
                    ApercuNote(
                        id = note.id,
                        titre = note.titre.ifBlank { "Sans titre" },
                        extrait = note.texte.ifBlank { note.cases.joinToString(", ") { it.texte } },
                    )
                }
            },
            nonLus = messagesNonLus,
            avecCalendrier = fr.agdc.cocooning.navigation.OngletsPrincipaux.CALENDRIER_PRET,
            prochainEvenement = prochainEvenement,
        )
    }

    /** Questionnaire quotidien et ses réglages (EF-CYC-05 à 08), dans la base chiffrée du cycle. */
    val journalCycle: JournalCycle by lazy { JournalCycleRoom(baseCycle) }

    val dependancesCycle: DependancesCycle by lazy {
        DependancesCycle(
            cycle,
            journal = journalCycle,
            // Besoins du jour envoyés par le même chemin que l'écran « Comment je me sens » (EF-NTF-08).
            partage = PartageBesoins(
                partenaire = etatProfils.map { it.autres.values.firstOrNull()?.prenom }.distinctUntilChanged(),
                envoyer = { envoi ->
                    profils.changerMaHumeur(envoi)
                    synchronisation.demanderSynchro()
                },
            ),
        )
    }

    /** Rappel du questionnaire, seulement sur le téléphone d'une femme qui suit son cycle. */
    val rappelQuestionnaire: RappelQuestionnaire by lazy {
        RappelQuestionnaire(
            appContext,
            journalCycle,
            // Muet aussi quand madame a mis son suivi en pause (EF-CYC-14).
            actif = { modeCycle.first() == ModeCycle.SuiviPersonnel && cycle.parametres().first().pause == null },
            silencieux = ::silencieux,
            ecranVerrouille = ::ecranVerrouille,
        )
    }

    /** Demande d'ouverture du questionnaire du jour, venue de la notification de rappel. */
    val ouvrirQuestionnaire = MutableStateFlow(false)

    /** Adresse d'un fichier .ics ouvert depuis une autre appli, en attente d'aperçu (EF-CAL-07). */
    val ouvrirIcs = MutableStateFlow<String?>(null)

    /** Raccourci de l'icône « Nouvelle note » ou « Nouvelle liste » : la note est créée puis ouverte. */
    val creationRapideNote = MutableStateFlow<fr.agdc.cocooning.feature.notes.CreationRapide?>(null)

    /**
     * Pose le rappel selon les réglages, et retire la notification quand le jour est rempli ou passé.
     * Rien n'est ouvert tant que ce téléphone ne suit pas de cycle (pas de base du cycle chez un homme).
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun demarrerQuestionnaire() {
        portee.launch {
            modeCycle
                .flatMapLatest { mode ->
                    if (mode != ModeCycle.SuiviPersonnel) {
                        flowOf(null)
                    } else {
                        combine(journalCycle.reglages(), jours.flatMapLatest { journalCycle.journee(it) }, ::Pair)
                    }
                }
                .collectLatest { etat ->
                    val (reglages, jour) = etat ?: return@collectLatest
                    runCatching {
                        rappelQuestionnaire.creerCanal()
                        rappelQuestionnaire.planifier(reglages)
                        if (jour != null && (jour.remplie || jour.passee)) rappelQuestionnaire.annuler()
                    }.onFailure { android.util.Log.w("Cocooning", "Rappel du questionnaire impossible", it) }
                }
        }
    }

    /** Date du jour réémise à minuit, sans ouvrir la base du cycle. */
    val jours: Flow<LocalDate> by lazy { joursCalendrier(Clock.systemDefaultZone()) }

    val dependancesPartageCycle: DependancesPartageCycle by lazy {
        DependancesPartageCycle(dependancesCycle, profilsAffiches, demanderSynchro = { synchronisation.demanderSynchro() })
    }

    /**
     * Nombre de messages non lus, affiché en pastille sur l'onglet Messages. Lu dans la base des
     * messages ; 0 tant que le téléphone n'est pas inscrit.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val messagesNonLus: Flow<Int> by lazy { inscriptions.flatMapLatest { messagerie.nonLus() } }

    /**
     * Droits sur les données (ENF-RGPD-03) : voir, exporter, effacer. Les bases ne sont ouvertes
     * que si leur fichier existe, pour ne pas en créer une vide chez monsieur.
     */
    val donnees: DonneesPersonnelles by lazy {
        DonneesApp(
            context = appContext,
            bases = mapOf(
                BaseMessagerie.NOM to { baseMessagerie.openHelper.readableDatabase },
                BaseNotes.NOM to { baseNotes.openHelper.readableDatabase },
                BaseAgenda.NOM to { baseAgenda.openHelper.readableDatabase },
                BaseCycle.NOM to { baseCycle.openHelper.readableDatabase },
            ),
            nomBaseCycle = BaseCycle.NOM,
            dossierMedias = dossierMedias,
            profils = { profils.lire() },
            modifierProfils = { profils.modifier(it) },
            photos = photosProfils,
            inscrit = { compte.lire() != null },
            mesDonneesServeur = { synchroniseur.mesDonnees() },
            effacerCompteServeur = { synchroniseur.effacerCompte() },
            sosEnCours = { sos.etat.value.let { it.emissionEnCours || it.recues.any { r -> !r.terminee(System.currentTimeMillis()) } } },
            verifierCodeVerrou = { code ->
                when (val r = verrou.essayerCode(code)) {
                    ResultatSaisie.Bon -> VerificationCode.Bon
                    is ResultatSaisie.Faux -> VerificationCode.Faux(r.essaisLibres)
                    is ResultatSaisie.Attendre -> VerificationCode.Attendre(r.millisecondes)
                }
            },
            viderCycle = { baseCycle.clearAllTables() },
            apresCycleEfface = {
                runCatching { rappelQuestionnaire.annuler() }
                synchronisation.demanderSynchro()
            },
            retirerAgendaTelephone = { agendaTelephone.retirerCopie() },
            cycleEffacable = etatProfils.map { EcransCycle.mode(it.moi, it.autres) == ModeCycle.SuiviPersonnel }.distinctUntilChanged(),
            codeExige = verrou.etat.map { it.reglages.actif }.distinctUntilChanged(),
            partenaire = etatProfils.map { p -> p.autres.values.firstOrNull()?.prenom }.distinctUntilChanged(),
        )
    }

    private companion object {
        const val NOM_PREFERENCES = "cocooning_preferences"
        const val AUTEUR_LOCAL = "moi"
        const val PARTENAIRE_INCONNU = "ton partenaire"
        const val PARTENAIRE_INCONNU_MAJ = "Ton partenaire"
    }
}
