package fr.agdc.cocooning.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.core.net.toUri
import androidx.compose.foundation.layout.Column
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import fr.agdc.cocooning.di.ConteneurApp
import fr.agdc.cocooning.feature.calendrier.AgendaTelephoneCle
import fr.agdc.cocooning.feature.calendrier.AgendaTelephoneRoute
import fr.agdc.cocooning.feature.calendrier.AgendaTelephoneViewModel
import fr.agdc.cocooning.feature.calendrier.CalendrierCle
import fr.agdc.cocooning.feature.calendrier.CalendrierRoute
import fr.agdc.cocooning.feature.calendrier.CalendrierViewModel
import fr.agdc.cocooning.feature.calendrier.EvenementCle
import fr.agdc.cocooning.feature.calendrier.ExportIcsCle
import fr.agdc.cocooning.feature.calendrier.ExportIcsRoute
import fr.agdc.cocooning.feature.calendrier.ExportIcsViewModel
import fr.agdc.cocooning.feature.calendrier.ImportIcsCle
import fr.agdc.cocooning.feature.calendrier.ImportIcsRoute
import fr.agdc.cocooning.feature.calendrier.ImportIcsViewModel
import fr.agdc.cocooning.feature.calendrier.EvenementRoute
import fr.agdc.cocooning.feature.calendrier.EvenementViewModel
import fr.agdc.cocooning.navigation.MessagesCle
import fr.agdc.cocooning.navigation.NavigationPrincipale
import fr.agdc.cocooning.navigation.OngletsPrincipaux
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoNavigationBar
import fr.agdc.cocooning.designsystem.components.CocoSnackbarHost
import fr.agdc.cocooning.designsystem.components.SosButton
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import fr.agdc.cocooning.designsystem.components.CocoButton
import androidx.compose.ui.platform.LocalContext
import fr.agdc.cocooning.BuildConfig
import fr.agdc.cocooning.feature.accueil.AccueilCle
import fr.agdc.cocooning.feature.apropos.AProposCle
import fr.agdc.cocooning.feature.donnees.ConfidentialiteCle
import fr.agdc.cocooning.feature.donnees.EcranConfidentialite
import fr.agdc.cocooning.feature.donnees.EcranConsentementCycle
import fr.agdc.cocooning.feature.donnees.EffacementCle
import fr.agdc.cocooning.feature.donnees.EffacementRoute
import fr.agdc.cocooning.feature.donnees.EffacementViewModel
import fr.agdc.cocooning.feature.donnees.MesDonneesCle
import fr.agdc.cocooning.feature.donnees.MesDonneesRoute
import fr.agdc.cocooning.feature.donnees.MesDonneesViewModel
import fr.agdc.cocooning.feature.donnees.TextesEffacement
import fr.agdc.cocooning.feature.apropos.AProposRoute
import fr.agdc.cocooning.feature.apropos.TexteLicenceCle
import fr.agdc.cocooning.feature.apropos.TexteLicenceRoute
import fr.agdc.cocooning.feature.accueil.AccueilRoute
import fr.agdc.cocooning.feature.accueil.AccueilViewModel
import fr.agdc.cocooning.feature.accueil.ActionsAccueil
import fr.agdc.cocooning.feature.cycle.ActionsCycle
import fr.agdc.cocooning.feature.cycle.AjoutReglesCle
import fr.agdc.cocooning.feature.cycle.ConfigurationRoute
import fr.agdc.cocooning.feature.cycle.ConfigurationViewModel
import fr.agdc.cocooning.feature.cycle.CorrectionCycleCle
import fr.agdc.cocooning.feature.cycle.CorrectionRoute
import fr.agdc.cocooning.feature.cycle.CorrectionViewModel
import fr.agdc.cocooning.feature.cycle.CycleCle
import fr.agdc.cocooning.feature.cycle.CalendrierCycleCle
import fr.agdc.cocooning.feature.cycle.ExportCycleCle
import fr.agdc.cocooning.feature.cycle.ExportCycleRoute
import fr.agdc.cocooning.feature.cycle.ExportCycleViewModel
import fr.agdc.cocooning.feature.cycle.GraphiquesCycleCle
import fr.agdc.cocooning.feature.cycle.HistoriqueCycleCle
import fr.agdc.cocooning.feature.cycle.HistoriqueCycleRoute
import fr.agdc.cocooning.feature.cycle.GraphiquesCycleRoute
import fr.agdc.cocooning.feature.cycle.GraphiquesCycleViewModel
import fr.agdc.cocooning.feature.cycle.CalendrierCycleRoute
import fr.agdc.cocooning.feature.cycle.CalendrierCycleViewModel
import fr.agdc.cocooning.feature.cycle.QuestionnaireCle
import fr.agdc.cocooning.feature.cycle.QuestionnaireRoute
import fr.agdc.cocooning.feature.cycle.QuestionnaireViewModel
import fr.agdc.cocooning.feature.cycle.ReglagesQuestionnaireCle
import fr.agdc.cocooning.feature.cycle.ReglagesQuestionnaireRoute
import fr.agdc.cocooning.feature.cycle.ReglagesQuestionnaireViewModel
import fr.agdc.cocooning.feature.cycle.CycleRoute
import fr.agdc.cocooning.feature.cycle.CycleViewModel
import fr.agdc.cocooning.feature.cycle.ReglagesCycleCle
import fr.agdc.cocooning.feature.messages.CodeSecuriteCle
import fr.agdc.cocooning.feature.messages.CodeSecuriteRoute
import fr.agdc.cocooning.feature.messages.CodeSecuriteViewModel
import fr.agdc.cocooning.feature.messages.MessagesRoute
import fr.agdc.cocooning.feature.notes.EditionNoteViewModel
import fr.agdc.cocooning.feature.notes.ListeNotesViewModel
import fr.agdc.cocooning.feature.notes.CreationRapide
import fr.agdc.cocooning.feature.notes.NoteCle
import fr.agdc.cocooning.feature.notes.NoteRoute
import fr.agdc.cocooning.feature.notes.NotesCle
import fr.agdc.cocooning.feature.notes.NotesRoute
import fr.agdc.cocooning.feature.messages.MessagesViewModel
import fr.agdc.cocooning.feature.sauvegarde.ExportRoute
import fr.agdc.cocooning.feature.sauvegarde.ExportViewModel
import fr.agdc.cocooning.feature.sauvegarde.RappelSauvegardeRoute
import fr.agdc.cocooning.feature.sauvegarde.RappelViewModel
import fr.agdc.cocooning.feature.sauvegarde.SauvegardeCle
import fr.agdc.cocooning.feature.sauvegarde.ExportFichierCle
import fr.agdc.cocooning.feature.sauvegarde.ModePhrase
import fr.agdc.cocooning.feature.sauvegarde.PhraseSauvegardeCle
import fr.agdc.cocooning.feature.sauvegarde.SauvegardeRoute
import fr.agdc.cocooning.feature.sauvegarde.SauvegardeViewModel
import fr.agdc.cocooning.feature.sauvegarde.TransfertCle
import fr.agdc.cocooning.feature.sauvegarde.TransfertRoute
import fr.agdc.cocooning.feature.sauvegarde.TransfertViewModel
import kotlinx.coroutines.launch
import androidx.compose.runtime.LaunchedEffect
import fr.agdc.cocooning.core.profil.EcransCycle
import fr.agdc.cocooning.core.profil.ModeCycle
import fr.agdc.cocooning.core.profil.ProtectionCaptures
import fr.agdc.cocooning.core.cycle.export.FichiersExport
import fr.agdc.cocooning.designsystem.EcranProtege
import fr.agdc.cocooning.feature.cycle.PartageCycleCle
import fr.agdc.cocooning.feature.cycle.PartageCycleRoute
import fr.agdc.cocooning.feature.cycle.PartageCycleViewModel
import fr.agdc.cocooning.feature.cycle.ResumePartageRoute
import fr.agdc.cocooning.feature.cycle.ResumesRecusViewModel
import fr.agdc.cocooning.feature.humeur.CartesHumeurRoute
import fr.agdc.cocooning.feature.humeur.CartesHumeurViewModel
import fr.agdc.cocooning.feature.humeur.EnvoiHumeurRoute
import fr.agdc.cocooning.feature.humeur.EnvoiHumeurViewModel
import fr.agdc.cocooning.feature.humeur.HumeurCle
import fr.agdc.cocooning.feature.configuration.ActionsReglages
import fr.agdc.cocooning.feature.configuration.PartenaireCle
import fr.agdc.cocooning.feature.configuration.PartenaireRoute
import fr.agdc.cocooning.feature.configuration.PartenaireViewModel
import fr.agdc.cocooning.feature.configuration.partenaireDe
import fr.agdc.cocooning.feature.configuration.CartesConfigurationRoute
import fr.agdc.cocooning.feature.configuration.ConfigurationGuideeCle
import fr.agdc.cocooning.feature.configuration.ConfigurationGuideeRoute
import fr.agdc.cocooning.feature.configuration.ConfigurationGuideeViewModel
import fr.agdc.cocooning.feature.configuration.FinConfiguration
import fr.agdc.cocooning.feature.configuration.NotificationsCle
import fr.agdc.cocooning.feature.configuration.NotificationsRoute
import fr.agdc.cocooning.feature.configuration.CapturesReglagesCle
import fr.agdc.cocooning.feature.configuration.CapturesReglagesRoute
import fr.agdc.cocooning.feature.configuration.MessagesReglagesCle
import fr.agdc.cocooning.feature.configuration.MessagesReglagesRoute
import fr.agdc.cocooning.feature.configuration.ReglagesCle
import fr.agdc.cocooning.feature.configuration.ProfilCle
import fr.agdc.cocooning.feature.configuration.ProfilRoute
import fr.agdc.cocooning.feature.configuration.ProfilViewModel
import fr.agdc.cocooning.feature.configuration.ReglagesRoute
import fr.agdc.cocooning.feature.configuration.ReglagesViewModel
import fr.agdc.cocooning.feature.configuration.SosReglagesCle
import fr.agdc.cocooning.feature.sos.journal.JournalSosCle
import fr.agdc.cocooning.feature.sos.journal.JournalSosRoute
import fr.agdc.cocooning.feature.configuration.SosReglagesRoute
import fr.agdc.cocooning.feature.configuration.VerrouReglagesCle
import fr.agdc.cocooning.feature.configuration.VerrouReglagesRoute
import fr.agdc.cocooning.feature.verrou.ReglagesVerrouContenu
import fr.agdc.cocooning.feature.verrou.TextesVerrou
import fr.agdc.cocooning.feature.sos.ReglagesSosContenu
import fr.agdc.cocooning.feature.sos.CodeAnnulationSos
import fr.agdc.cocooning.feature.sos.ContactPartenaireSos
import fr.agdc.cocooning.feature.sos.AlerteEmiseActivity
import fr.agdc.cocooning.feature.sos.CartesSosEnCours

/**
 * Coquille de l'application : barre de navigation, bouton S.O.S flottant, messages éphémères et
 * affichage de l'écran du dessus de la pile.
 *
 * Le bouton S.O.S flotte au-dessus de la barre sur l'accueil seulement (EF-SOS-01, choix de
 * Yassine du 2026-11-29) : il disparaît dès qu'un autre onglet ou un écran de détail est ouvert.
 * La réception d'une alerte, elle, ne dépend jamais de l'écran ouvert : l'écran d'alerte reçue
 * (EF-SOS-05) passe par une notification plein écran et sa propre activité (`AlerteRecueActivity`
 * de :feature:sos), hors de cette pile ; l'alerte envoyée a la sienne aussi (`AlerteEmiseActivity`).
 */
@Composable
fun CocooningApp(conteneur: ConteneurApp, ouvrirCycle: Boolean = false, onIntroduction: () -> Unit = {}) {
    val pile = rememberNavBackStack(OngletsPrincipaux.depart)
    val profils by conteneur.etatProfils.collectAsStateWithLifecycle()
    val modeCycle = EcransCycle.mode(profils.moi, profils.autres)
    // Pas d'onglet Cycle sans cycle à suivre ni à voir (EF-ONB-07 et 08).
    val avecCycle = EcransCycle.ongletVisible(modeCycle)
    // Écrans qui montrent des données du cycle : captures bloquées selon le réglage (ENF-SEC-08).
    val cycleProtege = ProtectionCaptures.cycleProtege(modeCycle, profils.captures)
    val navigation = remember(pile, avecCycle) { NavigationPrincipale(pile, OngletsPrincipaux.visibles(avecCycle)) }
    val nonLus by conteneur.messagesNonLus.collectAsStateWithLifecycle(initialValue = 0)
    val destinations = OngletsPrincipaux.destinations(nonLus, avecCycle)
    val prenomPartenaire by conteneur.prenomPartenaire.collectAsStateWithLifecycle(initialValue = "ton partenaire")
    val verrou by conteneur.verrou.etat.collectAsStateWithLifecycle()

    LaunchedEffect(avecCycle) {
        if (!avecCycle && CycleCle in pile) navigation.ouvrirOnglet(OngletsPrincipaux.depart)
    }
    // Fin du parcours d'une femme : droit à la saisie du cycle (EF-ONB-07).
    // Une seule fois : l'appli recomposée après le verrou ne doit pas y retourner.
    var cycleOuvert by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (ouvrirCycle && avecCycle && !cycleOuvert) navigation.ouvrirOnglet(CycleCle)
        cycleOuvert = true
    }

    val messages = remember { SnackbarHostState() }
    val portee = rememberCoroutineScope()
    val annoncer: (String) -> Unit = { texte ->
        portee.launch {
            messages.currentSnackbarData?.dismiss()
            messages.showSnackbar(texte)
        }
    }

    // Le S.O.S n'apparaît que lorsque l'accueil est l'écran du dessus de la pile.
    val sosVisible = navigation.surAccueil
    val sos by conteneur.sos.etat.collectAsStateWithLifecycle()
    val contexte = LocalContext.current

    // L'accueil laisse aussi sous son contenu la hauteur réelle du bouton S.O.S, qui grandit avec le
    // texte. Les marges elles-mêmes dépendent de la barre flottante : voir le contenu du Scaffold.
    var hauteurSos by remember { mutableIntStateOf(0) }
    val densite = LocalDensity.current
    // Clavier ouvert : la barre reste en bas, cachée par lui ; on la rend invisible pour TalkBack.
    val clavierOuvert = WindowInsets.ime.getBottom(densite) > 0
    // Fond de l'écran affiché quand il n'est pas celui du thème (note colorée) : le fondu de la
    // barre en prend la couleur.
    var fondEcran by remember { mutableStateOf<androidx.compose.ui.graphics.Color?>(null) }

    val motion = CocooningTheme.motion
    val fondu: () -> ContentTransform = { fadeIn(motion.moyenne()) togetherWith fadeOut(motion.moyenne()) }

    val actionsAccueil = ActionsAccueil(
        onOuvrirMessages = { navigation.ouvrirOnglet(MessagesCle) },
        onOuvrirCycle = { if (avecCycle) navigation.ouvrirOnglet(CycleCle) },
        onOuvrirCalendrier = { navigation.ouvrirOnglet(CalendrierCle) },
        onOuvrirNotes = { navigation.ouvrirOnglet(NotesCle) },
        onAnnoncer = annoncer,
        onOuvrirReglages = { navigation.ouvrir(ReglagesCle) },
        accordCycle = modeCycle != ModeCycle.SuiviPersonnel || profils.consentementCycle != null,
    )
    val dependancesConfiguration = conteneur.dependancesConfiguration

    val dependancesSauvegarde = conteneur.dependancesSauvegarde
    val ouvrirSauvegarde = { navigation.ouvrir(SauvegardeCle) }

    val dependancesCycle = conteneur.dependancesCycle
    val actionsCycle = ActionsCycle(
        onCorriger = { id -> navigation.ouvrir(CorrectionCycleCle(id)) },
        onAjouter = { navigation.ouvrir(AjoutReglesCle) },
        onReglages = { navigation.ouvrir(ReglagesCycleCle) },
        onPartage = { navigation.ouvrir(PartageCycleCle) },
        onQuestionnaire = { navigation.ouvrir(QuestionnaireCle()) },
        onCalendrier = { navigation.ouvrir(CalendrierCycleCle) },
        onGraphiques = { navigation.ouvrir(GraphiquesCycleCle) },
        onHistorique = { navigation.ouvrir(HistoriqueCycleCle) },
        onExport = { navigation.ouvrir(ExportCycleCle) },
    )
    // Notification du rappel : questionnaire du jour par-dessus l'onglet Cycle (EF-CYC-06).
    val demandeQuestionnaire by conteneur.ouvrirQuestionnaire.collectAsStateWithLifecycle()
    LaunchedEffect(demandeQuestionnaire, modeCycle) {
        if (demandeQuestionnaire && modeCycle == ModeCycle.SuiviPersonnel) {
            conteneur.ouvrirQuestionnaire.value = false
            navigation.ouvrirOnglet(CycleCle)
            navigation.ouvrir(QuestionnaireCle())
        }
    }
    // Fichier .ics ouvert depuis une autre appli (EF-CAL-07) : aperçu par-dessus le calendrier.
    val demandeIcs by conteneur.ouvrirIcs.collectAsStateWithLifecycle()
    LaunchedEffect(demandeIcs) {
        demandeIcs?.let { adresse ->
            conteneur.ouvrirIcs.value = null
            navigation.ouvrirOnglet(CalendrierCle)
            navigation.ouvrir(ImportIcsCle(adresse))
        }
    }
    // Raccourci « Nouvelle note » ou « Nouvelle liste » de l'icône : la note est créée puis ouverte.
    val creationRapide by conteneur.creationRapideNote.collectAsStateWithLifecycle()
    LaunchedEffect(creationRapide) {
        val demande = creationRapide ?: return@LaunchedEffect
        conteneur.creationRapideNote.value = null
        val id = conteneur.notes.creer(dossier = null, liste = demande == CreationRapide.Liste)
        navigation.ouvrirOnglet(NotesCle)
        navigation.ouvrir(NoteCle(id))
    }
    val terminerCycle: (String) -> Unit = { annonce ->
        annoncer(annonce)
        navigation.retour()
    }

    Scaffold(
        bottomBar = {
            // Barre flottante : le Scaffold pose son contenu sur toute la hauteur, la barre et son
            // fondu par-dessus, et donne leur hauteur dans `marges.bottom`.
            CocoNavigationBar(
                destinations = destinations,
                selection = navigation.indexOngletCourant,
                onSelection = navigation::ouvrirOnglet,
                couleurFondu = fondEcran ?: androidx.compose.material3.MaterialTheme.colorScheme.background,
                modifier = if (clavierOuvert) Modifier.alpha(0f).clearAndSetSemantics {} else Modifier,
            )
        },
        floatingActionButton = {
            if (sosVisible && sos.emissionVisible) {
                // Une alerte montrée est déjà partie : le bouton rouvre son suivi. Une alerte cachée par
                // « Arrêter » ne se trahit pas : le S.O.S normal reste, et le déclencher la remontre.
                CocoButton(
                    texte = if (sos.emise?.test == true) "Essai S.O.S en cours" else "Alerte S.O.S en cours",
                    onClick = { AlerteEmiseActivity.ouvrir(contexte) },
                    icone = CocoIcons.Alerte,
                    modifier = Modifier.onSizeChanged { hauteurSos = it.height },
                )
            } else if (sosVisible) {
                SosButton(
                    nomPartenaire = prenomPartenaire,
                    // Fin du compte à rebours de 5 s : l'alerte part et son écran de suivi s'ouvre (EF-SOS-03).
                    onDeclenche = { conteneur.sos.declencher(test = false) },
                    modifier = Modifier.onSizeChanged { hauteurSos = it.height },
                    alignement = Alignment.End,
                )
            }
        },
        snackbarHost = { CocoSnackbarHost(messages) },
    ) { marges ->
        // Le contenu défile derrière la barre : pas de marge en bas pour NavDisplay, mais chaque
        // écran laisse sous son contenu (margeBas, en contentPadding ou dans la zone qui défile)
        // la hauteur de la barre, de son fondu et de la barre système, plus l'espace de base.
        // Les marges restent consommées : imePadding (messagerie, note) n'ajoute que ce que le
        // clavier dépasse de la barre, et le champ de saisie se pose juste au-dessus du clavier.
        val direction = LocalLayoutDirection.current
        val basBarre = marges.calculateBottomPadding()
        val margeBase = PaddingValues(bottom = basBarre + Dimens.Space4)
        val margeSos = PaddingValues(bottom = basBarre + with(densite) { hauteurSos.toDp() } + Dimens.Space4 * 2)
        NavDisplay(
            backStack = pile,
            onBack = { navigation.retour() },
            modifier = Modifier
                .padding(
                    start = marges.calculateStartPadding(direction),
                    top = marges.calculateTopPadding(),
                    end = marges.calculateEndPadding(direction),
                )
                .consumeWindowInsets(marges),
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
            transitionSpec = { fondu() },
            popTransitionSpec = { fondu() },
            predictivePopTransitionSpec = { fondu() },
            entryProvider = entryProvider {
                entry<AccueilCle> {
                    // La carte du cycle est sur l'accueil dès qu'il y a un cycle à suivre ou à voir.
                    EcranProtege(cycleProtege)
                    val vm: AccueilViewModel = viewModel(factory = AccueilViewModel.fabrique(conteneur.accueil))
                    AccueilRoute(
                        viewModel = vm,
                        actions = actionsAccueil,
                        margeBas = margeSos,
                        rappel = {
                            // Alerte en cours, envoyée ou reçue : son suivi se rouvre d'ici (cahier 6.10).
                            CartesSosEnCours(conteneur.sos)
                            // Configuration à terminer, S.O.S pas prêt (EF-ONB-16 et 17), puis le rappel de sauvegarde.
                            val reglages: ReglagesViewModel = viewModel(factory = ReglagesViewModel.fabrique(dependancesConfiguration))
                            CartesConfigurationRoute(
                                viewModel = reglages,
                                onReprendre = { navigation.ouvrir(ConfigurationGuideeCle()) },
                                onSos = { navigation.ouvrir(SosReglagesCle) },
                            )
                            val rappel: RappelViewModel = viewModel(factory = RappelViewModel.fabrique(dependancesSauvegarde))
                            RappelSauvegardeRoute(viewModel = rappel, onSauvegarder = ouvrirSauvegarde)
                        },
                        humeurs = {
                            val cartes: CartesHumeurViewModel = viewModel(factory = CartesHumeurViewModel.fabrique(conteneur.dependancesHumeur))
                            CartesHumeurRoute(viewModel = cartes, onPartager = { navigation.ouvrir(HumeurCle) })
                        },
                    )
                }
                // Réglages (EF-ONB-19) : la sauvegarde et À propos y ont déménagé du bas de l'accueil.
                entry<ReglagesCle> {
                    val vm: ReglagesViewModel = viewModel(factory = ReglagesViewModel.fabrique(dependancesConfiguration))
                    ReglagesRoute(
                        viewModel = vm,
                        actions = ActionsReglages(
                            onConfiguration = { depuisDebut -> navigation.ouvrir(ConfigurationGuideeCle(depuisDebut)) },
                            onNotifications = { navigation.ouvrir(NotificationsCle) },
                            onCycle = {
                                if (modeCycle == ModeCycle.SuiviPersonnel) navigation.ouvrir(PartageCycleCle) else navigation.ouvrirOnglet(CycleCle)
                            },
                            onSos = { navigation.ouvrir(SosReglagesCle) },
                            onVerrou = { navigation.ouvrir(VerrouReglagesCle) },
                            onCaptures = { navigation.ouvrir(CapturesReglagesCle) },
                            onMessages = { navigation.ouvrir(MessagesReglagesCle) },
                            onSauvegarde = ouvrirSauvegarde,
                            onDonnees = { navigation.ouvrir(MesDonneesCle) },
                            onAPropos = { navigation.ouvrir(AProposCle) },
                            onIntroduction = onIntroduction,
                            onRetour = { navigation.retour() },
                        ),
                        margeBas = margeBase,
                        valeurVerrou = TextesVerrou.resume(verrou.reglages),
                        ligneProfil = { LigneMonProfil(conteneur) { navigation.ouvrir(ProfilCle) } },
                        lignePartenaire = { LignePartenaire(conteneur) { navigation.ouvrir(PartenaireCle) } },
                    )
                }
                entry<PartenaireCle> {
                    // Le magasin réel : l'écran montre le prénom à côté du surnom.
                    val vm: PartenaireViewModel = viewModel(factory = PartenaireViewModel.fabrique(conteneur.profils, conteneur.photosProfils))
                    PartenaireRoute(viewModel = vm, onRetour = { navigation.retour() }, margeBas = margeBase)
                }
                entry<ProfilCle> {
                    val contexte = LocalContext.current
                    val vm: ProfilViewModel = viewModel(factory = ProfilViewModel.fabrique(conteneur.profils, conteneur.photosProfils, contexte))
                    ProfilRoute(viewModel = vm, onRetour = { navigation.retour() }, margeBas = margeBase)
                }
                entry<VerrouReglagesCle> {
                    VerrouReglagesRoute(onRetour = { navigation.retour() }, margeBas = margeBase) {
                        ReglagesVerrouContenu(conteneur.verrou)
                    }
                }
                entry<MessagesReglagesCle> {
                    val vm: ReglagesViewModel = viewModel(factory = ReglagesViewModel.fabrique(dependancesConfiguration))
                    MessagesReglagesRoute(viewModel = vm, onRetour = { navigation.retour() }, margeBas = margeBase)
                }
                entry<CapturesReglagesCle> {
                    val vm: ReglagesViewModel = viewModel(factory = ReglagesViewModel.fabrique(dependancesConfiguration))
                    CapturesReglagesRoute(viewModel = vm, onRetour = { navigation.retour() }, margeBas = margeBase)
                }
                entry<NotificationsCle> {
                    val vm: ReglagesViewModel = viewModel(factory = ReglagesViewModel.fabrique(dependancesConfiguration))
                    NotificationsRoute(
                        viewModel = vm,
                        onRetour = { navigation.retour() },
                        onSos = { navigation.ouvrir(SosReglagesCle) },
                        alertesCycle = { AlertesCycleIntegrees(conteneur) },
                        pointDuJour = { PointDuJourIntegre(conteneur) },
                        margeBas = margeBase,
                    )
                }
                entry<SosReglagesCle> {
                    val vm: ReglagesViewModel = viewModel(factory = ReglagesViewModel.fabrique(dependancesConfiguration))
                    SosReglagesRoute(
                        viewModel = vm,
                        verificateur = dependancesConfiguration.sos,
                        onRetour = { navigation.retour() },
                        margeBas = margeBase,
                        complements = { ReglagesSosContenu(conteneur.sos, onJournal = { navigation.ouvrir(JournalSosCle) }) },
                    )
                }
                entry<JournalSosCle> {
                    JournalSosRoute(centrale = conteneur.sos, onRetour = { navigation.retour() }, margeBas = margeBase)
                }
                entry<ConfigurationGuideeCle> { cle ->
                    val vm: ConfigurationGuideeViewModel =
                        viewModel(factory = ConfigurationGuideeViewModel.fabrique(dependancesConfiguration, depuisDebut = cle.depuisDebut))
                    ConfigurationGuideeRoute(
                        viewModel = vm,
                        verificateur = dependancesConfiguration.sos,
                        onFin = { fin ->
                            if (fin is FinConfiguration.Terminee) annoncer("C'est réglé. Tout se change dans Réglages.")
                            navigation.retour()
                        },
                        partageCycle = { PartageCycleIntegre(conteneur) },
                        alertesCycle = { AlertesCycleIntegrees(conteneur) },
                        contactSos = {
                            Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space4)) {
                                ContactPartenaireSos(conteneur.sos)
                                CodeAnnulationSos(conteneur.sos)
                            }
                        },
                        verrou = { ReglagesVerrouContenu(conteneur.verrou) },
                        sauvegarde = { termine ->
                            val export: ExportViewModel = viewModel(factory = ExportViewModel.fabrique(dependancesSauvegarde, ModePhrase.Automatique))
                            ExportRoute(viewModel = export, onTermine = termine, onRetour = termine, margeBas = margeBase)
                        },
                        margeBas = margeBase,
                    )
                }
                // Droits sur les données (ENF-RGPD-03 et 06).
                entry<MesDonneesCle> {
                    val vm: MesDonneesViewModel = viewModel(factory = MesDonneesViewModel.fabrique(conteneur.donnees))
                    MesDonneesRoute(
                        viewModel = vm,
                        onConfidentialite = { navigation.ouvrir(ConfidentialiteCle) },
                        onEffacer = { navigation.ouvrir(EffacementCle(it)) },
                        onRetour = { navigation.retour() },
                        onAnnoncer = annoncer,
                        margeBas = margeBase,
                    )
                }
                entry<ConfidentialiteCle> {
                    EcranConfidentialite(onRetour = { navigation.retour() }, margeBas = margeBase)
                }
                entry<EffacementCle> { cle ->
                    val vm: EffacementViewModel = viewModel(factory = EffacementViewModel.fabrique(conteneur.donnees, cle.quoi))
                    EffacementRoute(
                        viewModel = vm,
                        onRetour = { navigation.retour() },
                        onFait = {
                            annoncer(TextesEffacement.CYCLE_EFFACE)
                            navigation.retour()
                        },
                        margeBas = margeBase,
                    )
                }
                entry<AProposCle> {
                    AProposRoute(
                        version = BuildConfig.VERSION_NAME,
                        onOuvrirLicence = navigation::ouvrir,
                        onRetour = { navigation.retour() },
                        margeBas = margeBase,
                    )
                }
                entry<TexteLicenceCle> { cle ->
                    TexteLicenceRoute(cle = cle, onRetour = { navigation.retour() }, margeBas = margeBase)
                }
                entry<SauvegardeCle> {
                    val vm: SauvegardeViewModel = viewModel(factory = SauvegardeViewModel.fabrique(dependancesSauvegarde))
                    SauvegardeRoute(
                        viewModel = vm,
                        onPhrase = { navigation.ouvrir(PhraseSauvegardeCle) },
                        onExporterFichier = { navigation.ouvrir(ExportFichierCle) },
                        onNouveauTelephone = { navigation.ouvrir(TransfertCle) },
                        onRetour = { navigation.retour() },
                        margeBas = margeBase,
                    )
                }
                entry<PhraseSauvegardeCle> {
                    val vm: ExportViewModel = viewModel(factory = ExportViewModel.fabrique(dependancesSauvegarde, ModePhrase.Automatique))
                    ExportRoute(viewModel = vm, onTermine = { navigation.retour() }, onRetour = { navigation.retour() }, margeBas = margeBase)
                }
                entry<ExportFichierCle> {
                    val vm: ExportViewModel = viewModel(factory = ExportViewModel.fabrique(dependancesSauvegarde))
                    ExportRoute(viewModel = vm, onTermine = { navigation.retour() }, onRetour = { navigation.retour() }, margeBas = margeBase)
                }
                entry<TransfertCle> {
                    val vm: TransfertViewModel = viewModel(factory = TransfertViewModel.fabrique(dependancesSauvegarde))
                    TransfertRoute(viewModel = vm, onRetour = { navigation.retour() }, margeBas = margeBase)
                }
                entry<MessagesCle> {
                    val vm: MessagesViewModel = viewModel(factory = MessagesViewModel.fabrique(conteneur.messagerie, conteneur.preparateurMedias, conteneur.ecriture))
                    MessagesRoute(
                        viewModel = vm,
                        medias = conteneur.lecteurMedias,
                        prenomPartenaire = prenomPartenaire,
                        onAnnoncer = annoncer,
                        onCodeSecurite = { navigation.ouvrir(CodeSecuriteCle) },
                        onPartenaire = { navigation.ouvrir(PartenaireCle) },
                        margeBas = margeBase,
                        reactionRapide = profils.messagerie.reaction,
                        membres = apparenceMembres(conteneur, profils),
                        transcripteur = conteneur.transcripteur,
                    )
                }
                entry<CodeSecuriteCle> {
                    val vm: CodeSecuriteViewModel = viewModel(factory = CodeSecuriteViewModel.fabrique(conteneur.messagerie))
                    CodeSecuriteRoute(
                        viewModel = vm,
                        prenomPartenaire = prenomPartenaire,
                        onRetour = { navigation.retour() },
                        margeBas = margeBase,
                    )
                }
                entry<CycleCle> {
                    EcranProtege(cycleProtege)
                    when (modeCycle) {
                        is ModeCycle.ResumesPartages -> {
                            val vm: ResumesRecusViewModel =
                                viewModel(factory = ResumesRecusViewModel.fabrique(conteneur.profilsAffiches, conteneur.jours))
                            ResumePartageRoute(viewModel = vm, margeBas = margeBase)
                        }
                        // Accord explicite de madame avant tout suivi (ENF-RGPD-01).
                        ModeCycle.SuiviPersonnel if profils.consentementCycle == null -> EcranConsentementCycle(
                            onAccepter = {
                                portee.launch { conteneur.profils.modifier { it.copy(consentementCycle = System.currentTimeMillis()) } }
                            },
                            onPlusTard = { navigation.ouvrirOnglet(OngletsPrincipaux.depart) },
                            onConfidentialite = { navigation.ouvrir(ConfidentialiteCle) },
                            margeBas = margeBase,
                        )
                        else -> {
                            val vm: CycleViewModel = viewModel(factory = CycleViewModel.fabrique(dependancesCycle))
                            CycleRoute(
                                viewModel = vm,
                                configuration = { viewModel(factory = ConfigurationViewModel.fabrique(dependancesCycle)) },
                                actions = actionsCycle,
                                margeBas = margeBase,
                            )
                        }
                    }
                }
                entry<PartageCycleCle> {
                    EcranProtege(cycleProtege)
                    val vm: PartageCycleViewModel = viewModel(factory = PartageCycleViewModel.fabrique(conteneur.dependancesPartageCycle))
                    PartageCycleRoute(viewModel = vm, onRetour = { navigation.retour() }, margeBas = margeBase)
                }
                entry<HumeurCle> {
                    val vm: EnvoiHumeurViewModel = viewModel(factory = EnvoiHumeurViewModel.fabrique(conteneur.dependancesHumeur))
                    EnvoiHumeurRoute(
                        viewModel = vm,
                        onTermine = { annonce ->
                            annoncer(annonce)
                            navigation.retour()
                        },
                        onRetour = { navigation.retour() },
                        margeBas = margeBase,
                    )
                }
                entry<CorrectionCycleCle> { cle ->
                    EcranProtege(cycleProtege)
                    val vm: CorrectionViewModel =
                        viewModel(factory = CorrectionViewModel.fabrique(dependancesCycle, cle.cycleId))
                    CorrectionRoute(
                        viewModel = vm,
                        onTermine = terminerCycle,
                        onRetour = { navigation.retour() },
                        margeBas = margeBase,
                    )
                }
                entry<HistoriqueCycleCle> {
                    EcranProtege(cycleProtege)
                    val vm: CycleViewModel = viewModel(factory = CycleViewModel.fabrique(dependancesCycle))
                    HistoriqueCycleRoute(
                        viewModel = vm,
                        onCorriger = { id -> navigation.ouvrir(CorrectionCycleCle(id)) },
                        onAjouter = { navigation.ouvrir(AjoutReglesCle) },
                        onRetour = { navigation.retour() },
                        margeBas = margeBase,
                    )
                }
                entry<AjoutReglesCle> {
                    EcranProtege(cycleProtege)
                    val vm: CorrectionViewModel = viewModel(factory = CorrectionViewModel.fabrique(dependancesCycle, null))
                    CorrectionRoute(
                        viewModel = vm,
                        onTermine = terminerCycle,
                        onRetour = { navigation.retour() },
                        margeBas = margeBase,
                    )
                }
                entry<ReglagesCycleCle> {
                    EcranProtege(cycleProtege)
                    val vm: ConfigurationViewModel = viewModel(factory = ConfigurationViewModel.fabrique(dependancesCycle))
                    ConfigurationRoute(
                        viewModel = vm,
                        onTermine = { terminerCycle("C'est enregistré. Tes prévisions sont à jour.") },
                        onRetour = { navigation.retour() },
                        margeBas = margeBase,
                    )
                }
                entry<QuestionnaireCle> { cle ->
                    EcranProtege(cycleProtege)
                    val date = cle.date?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }
                    val vm: QuestionnaireViewModel = viewModel(factory = QuestionnaireViewModel.fabrique(dependancesCycle, date))
                    QuestionnaireRoute(
                        viewModel = vm,
                        onFermer = { navigation.retour() },
                        onReglages = { navigation.ouvrir(ReglagesQuestionnaireCle) },
                        margeBas = margeBase,
                    )
                }
                entry<ReglagesQuestionnaireCle> {
                    EcranProtege(cycleProtege)
                    val vm: ReglagesQuestionnaireViewModel = viewModel(factory = ReglagesQuestionnaireViewModel.fabrique(dependancesCycle))
                    ReglagesQuestionnaireRoute(viewModel = vm, onRetour = { navigation.retour() }, margeBas = margeBase)
                }
                entry<CalendrierCycleCle> {
                    EcranProtege(cycleProtege)
                    val vm: CalendrierCycleViewModel = viewModel(factory = CalendrierCycleViewModel.fabrique(dependancesCycle))
                    CalendrierCycleRoute(
                        viewModel = vm,
                        onJour = { jour -> navigation.ouvrir(QuestionnaireCle(jour.toString())) },
                        onRetour = { navigation.retour() },
                        margeBas = margeBase,
                    )
                }
                entry<GraphiquesCycleCle> {
                    EcranProtege(cycleProtege)
                    val vm: GraphiquesCycleViewModel = viewModel(factory = GraphiquesCycleViewModel.fabrique(dependancesCycle))
                    GraphiquesCycleRoute(viewModel = vm, onRetour = { navigation.retour() }, margeBas = margeBase)
                }
                entry<ExportCycleCle> {
                    // Export pour le médecin (EF-CYC-13) : captures bloquées comme le reste du cycle.
                    EcranProtege(cycleProtege)
                    val vm: ExportCycleViewModel =
                        viewModel(factory = ExportCycleViewModel.fabrique(dependancesCycle, FichiersExport.dossier(contexte)))
                    ExportCycleRoute(
                        viewModel = vm,
                        onRetour = { navigation.retour() },
                        margeBas = margeBase,
                        onAnnoncer = annoncer,
                    )
                }
                entry<NotesCle> {
                    LaunchedEffect(Unit) { conteneur.notesVues() }
                    val vm: ListeNotesViewModel = viewModel(factory = ListeNotesViewModel.fabrique(conteneur.dependancesNotes))
                    NotesRoute(viewModel = vm, onOuvrir = { id -> navigation.ouvrir(NoteCle(id)) }, margeBas = margeBase)
                }
                entry<NoteCle> { cle ->
                    val vm: EditionNoteViewModel = viewModel(factory = EditionNoteViewModel.fabrique(conteneur.dependancesNotes, cle.id))
                    NoteRoute(
                        viewModel = vm,
                        onRetour = { navigation.retour() },
                        onAnnoncer = annoncer,
                        margeBas = margeBase,
                        onFondEcran = { fondEcran = it },
                    )
                }
                entry<CalendrierCle> {
                    val vm: CalendrierViewModel = viewModel(factory = CalendrierViewModel.fabrique(conteneur.dependancesCalendrier))
                    CalendrierRoute(
                        viewModel = vm,
                        onOuvrir = { id -> navigation.ouvrir(EvenementCle(id = id)) },
                        onCreer = { jour -> navigation.ouvrir(EvenementCle(jour = jour.toString())) },
                        onAgendaTelephone = { navigation.ouvrir(AgendaTelephoneCle) },
                        margeBas = margeBase,
                        onImporter = { adresse -> navigation.ouvrir(ImportIcsCle(adresse)) },
                        onExporter = { navigation.ouvrir(ExportIcsCle) },
                    )
                }
                entry<EvenementCle> { cle ->
                    val vm: EvenementViewModel = viewModel(
                        factory = EvenementViewModel.fabrique(conteneur.dependancesCalendrier, cle.id, cle.jour?.let(java.time.LocalDate::parse)),
                    )
                    EvenementRoute(viewModel = vm, onRetour = { navigation.retour() }, onAnnoncer = annoncer, margeBas = margeBase)
                }
                entry<ExportIcsCle> {
                    val vm: ExportIcsViewModel = viewModel(factory = ExportIcsViewModel.fabrique(conteneur.dependancesCalendrier))
                    ExportIcsRoute(
                        viewModel = vm,
                        zone = conteneur.dependancesCalendrier.zone(),
                        onRetour = { navigation.retour() },
                        onAnnoncer = annoncer,
                        margeBas = margeBase,
                    )
                }
                entry<ImportIcsCle> { cle ->
                    val resolveur = androidx.compose.ui.platform.LocalContext.current.applicationContext.contentResolver
                    val vm: ImportIcsViewModel = viewModel(
                        key = "import-ics-${cle.adresse}",
                        factory = ImportIcsViewModel.fabrique(conteneur.dependancesCalendrier) {
                            val adresse = cle.adresse.toUri()
                            resolveur.openInputStream(adresse)!!.use(fr.agdc.cocooning.core.agenda.ics.FichiersIcs::lire)
                        },
                    )
                    ImportIcsRoute(
                        viewModel = vm,
                        zone = conteneur.dependancesCalendrier.zone(),
                        onRetour = { navigation.retour() },
                        onAnnoncer = annoncer,
                        margeBas = margeBase,
                    )
                }
                entry<AgendaTelephoneCle> {
                    val vm: AgendaTelephoneViewModel = viewModel(factory = AgendaTelephoneViewModel.fabrique(conteneur.dependancesCalendrier))
                    AgendaTelephoneRoute(viewModel = vm, onRetour = { navigation.retour() }, margeBas = margeBase)
                }
            },
        )
    }
}

/**
 * Prénom, couleur et photo de chaque membre pour la messagerie (qui a réagi), le mien sous mon
 * identifiant de membre.
 */
@androidx.compose.runtime.Composable
private fun apparenceMembres(
    conteneur: ConteneurApp,
    profils: fr.agdc.cocooning.core.profil.EtatProfils,
): Map<String, fr.agdc.cocooning.feature.messages.ApparenceMembre> {
    val moi by androidx.compose.runtime.produceState<String?>(null) { value = runCatching { conteneur.messagerie.moi().valeur }.getOrNull() }
    val membres = buildMap {
        moi?.let { id -> profils.moi?.let { put(id, it to fr.agdc.cocooning.core.profil.PhotosProfils.MOI) } }
        profils.autres.forEach { (id, profil) -> put(id, profil to id) }
    }
    val apparences = membres.mapValues { (id, paire) ->
        androidx.compose.runtime.key(id) {
            val (profil, clePhoto) = paire
            val jpeg by photoProfil(conteneur, clePhoto)
            fr.agdc.cocooning.feature.messages.ApparenceMembre(
                prenom = profil.prenom,
                couleur = (profil.couleurProfil ?: fr.agdc.cocooning.core.profil.CouleurProfil.Lavande).argb,
                photo = fr.agdc.cocooning.feature.configuration.rememberPhotoProfil(jpeg),
            )
        }
    }
    // La même instance tant que rien ne change : la messagerie n'est pas recomposée pour rien.
    return androidx.compose.runtime.remember(apparences) { apparences }
}

/**
 * La photo d'un profil, lue une seule fois par clé. Un nouveau flux à chaque recomposition relançait
 * la lecture, qui peut rendre une nouvelle copie des octets, donc une nouvelle recomposition :
 * l'écran ne tenait plus un double tap.
 */
@androidx.compose.runtime.Composable
private fun photoProfil(conteneur: ConteneurApp, cle: String): androidx.compose.runtime.State<ByteArray?> {
    val flux = androidx.compose.runtime.remember(conteneur, cle) { conteneur.photosProfils.photo(cle) }
    return flux.collectAsStateWithLifecycle(initialValue = null)
}

/** Le partenaire sous « Mon profil » : son surnom (ou son prénom), pour le changer. Rien tant qu'il n'a pas rejoint. */
@androidx.compose.runtime.Composable
private fun LignePartenaire(conteneur: ConteneurApp, onClick: () -> Unit) {
    val etat by conteneur.profils.etat.collectAsStateWithLifecycle(initialValue = null)
    val partenaire = etat?.let(::partenaireDe)
    val membre = partenaire?.membre ?: return
    val photo by photoProfil(conteneur, membre)
    fr.agdc.cocooning.feature.configuration.LigneProfil(
        prenom = partenaire.nom,
        couleur = partenaire.couleur,
        photo = fr.agdc.cocooning.feature.configuration.rememberPhotoProfil(photo),
        onClick = onClick,
        detail = if (partenaire.surnom.isBlank()) "Donner un surnom" else partenaire.prenom,
        libelleClic = "Changer le surnom",
    )
}

/** « Mon profil » en tête des Réglages, avec ma photo ou mon initiale sur ma couleur. */
@androidx.compose.runtime.Composable
private fun LigneMonProfil(conteneur: ConteneurApp, onClick: () -> Unit) {
    val etat by conteneur.profils.etat.collectAsStateWithLifecycle(initialValue = null)
    val moi = etat?.moi ?: return
    val photo by photoProfil(conteneur, fr.agdc.cocooning.core.profil.PhotosProfils.MOI)
    fr.agdc.cocooning.feature.configuration.LigneProfil(
        prenom = moi.prenom,
        couleur = moi.couleurProfil ?: fr.agdc.cocooning.core.profil.CouleurProfil.Lavande,
        photo = fr.agdc.cocooning.feature.configuration.rememberPhotoProfil(photo),
        onClick = onClick,
    )
}
