package fr.agdc.cocooning.feature.messages

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import fr.agdc.cocooning.core.profil.ReglagesMessagerie
import kotlinx.coroutines.launch
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import kotlinx.coroutines.delay
import fr.agdc.cocooning.core.messagerie.domaine.IdMessage
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import fr.agdc.cocooning.core.profil.CouleurProfil
import fr.agdc.cocooning.designsystem.components.CocoAvatar
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.LinearProgressIndicator
import fr.agdc.cocooning.core.medias.LecteurMedias
import fr.agdc.cocooning.core.medias.transcription.TranscripteurVocal
import fr.agdc.cocooning.core.messagerie.domaine.ContenuMessage
import fr.agdc.cocooning.core.messagerie.domaine.EtatEnvoi
import fr.agdc.cocooning.protocole.api.GifApi
import java.io.File
import fr.agdc.cocooning.core.messagerie.domaine.Message
import fr.agdc.cocooning.core.messagerie.domaine.ReglesMessages
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.EcranProtege
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.PaletteEmojis
import fr.agdc.cocooning.designsystem.components.CocoAide
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.CocoButtonStyle
import fr.agdc.cocooning.designsystem.components.CocoCard
import fr.agdc.cocooning.designsystem.components.CocoIconButton
import fr.agdc.cocooning.designsystem.components.CocoTextField
import fr.agdc.cocooning.designsystem.components.DirectionMessage
import fr.agdc.cocooning.designsystem.components.EmptyState
import fr.agdc.cocooning.designsystem.components.ErrorState
import fr.agdc.cocooning.designsystem.components.LoadingState
import fr.agdc.cocooning.designsystem.components.MessageBubble
import fr.agdc.cocooning.designsystem.components.MessageComposer
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import fr.agdc.cocooning.core.messagerie.domaine.StatutMessage as StatutDomaine
import fr.agdc.cocooning.designsystem.components.StatutMessage as StatutBulle

/**
 * Onglet Messages branché à son ViewModel.
 *
 * @param prenomPartenaire prénom affiché et lu par TalkBack pour les messages reçus.
 * @param onAnnoncer message éphémère (pièces jointes et vocal à venir).
 * @param onCodeSecurite ouvre l'écran de comparaison du code de sécurité ([CodeSecuriteCle]).
 * @param onPartenaire ouvre le profil du partenaire (son surnom), d'un toucher sur l'en-tête.
 * @param margeBas marge basse fournie par la coquille (le bouton S.O.S n'est que sur l'accueil).
 */
@Composable
fun MessagesRoute(
    viewModel: MessagesViewModel,
    prenomPartenaire: String,
    onAnnoncer: (String) -> Unit,
    onCodeSecurite: () -> Unit,
    modifier: Modifier = Modifier,
    onPartenaire: () -> Unit = {},
    margeBas: PaddingValues = PaddingValues(),
    /** Lecture des médias chiffrés ; nul, les médias s'affichent sans contenu (aperçus). */
    medias: LecteurMedias? = null,
    /** Réaction posée par un double tap (Réglages > Messages). */
    reactionRapide: String = ReglagesMessagerie.REACTION_PAR_DEFAUT,
    /** Prénom, couleur et photo de chaque membre (le mien compris), par identifiant de membre. */
    membres: Map<String, ApparenceMembre> = emptyMap(),
    /** Texte des notes vocales, tiré sur ce téléphone ; nul, pas de bouton (aperçus, tests). */
    transcripteur: TranscripteurVocal? = null,
) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    // Pas de capture d'écran ni d'aperçu dans les applis récentes sur la messagerie (ENF-SEC-08).
    EcranProtege()
    EcranMessages(
        etat = etat,
        prenomPartenaire = prenomPartenaire,
        medias = medias,
        actions = ActionsMessages(
            onCreerEspace = viewModel::creerEspace,
            onRejoindre = viewModel::rejoindre,
            onReprendre = viewModel::reprendre,
            onSaisie = viewModel::modifierSaisie,
            onEnvoyer = viewModel::envoyer,
            onReessayer = { viewModel.reessayer(it.id) },
            onSupprimerPourMoi = viewModel::supprimerPourMoi,
            onSupprimerPourTous = viewModel::supprimerPourTous,
            onOuvrirRecherche = viewModel::ouvrirRecherche,
            onCiter = viewModel::citer,
            onAnnulerCitation = viewModel::annulerCitation,
            onReagir = viewModel::reagir,
            onReactionRapide = { message -> viewModel.reactionRapide(message, reactionRapide) },
            onModifier = viewModel::commencerModification,
            onAnnulerModification = viewModel::annulerModification,
            onMotsRecherche = viewModel::chercherMessages,
            onFermerRecherche = viewModel::fermerRecherche,
            onAffiches = viewModel::messagesAffiches,
            onFermerAlerte = viewModel::ignorerChangementTelephone,
            onCodeSecurite = onCodeSecurite,
            onPartenaire = onPartenaire,
            onRafraichirCode = viewModel::rafraichirCode,
            onBientot = onAnnoncer,
            onMedia = viewModel::envoyerMedia,
            onVocal = viewModel::envoyerVocal,
            onSignaler = viewModel::signaler,
            onOuvrirGifs = viewModel::ouvrirGifs,
            onMotsGifs = viewModel::chercherGifs,
            onChoisirGif = viewModel::choisirGif,
            onPlusGifs = viewModel::plusDeGifs,
            onFermerGifs = viewModel::fermerGifs,
            apercuGif = viewModel::apercuGif,
        ),
        modifier = modifier,
        margeBas = margeBas,
        reactionRapide = reactionRapide,
        membres = membres,
        transcripteur = transcripteur,
    )
}

/** Ce que l'écran peut demander. */
data class ActionsMessages(
    val onCreerEspace: () -> Unit = {},
    val onRejoindre: (String) -> Unit = {},
    val onReprendre: () -> Unit = {},
    val onSaisie: (String) -> Unit = {},
    val onEnvoyer: () -> Unit = {},
    val onReessayer: (Message) -> Unit = {},
    val onSupprimerPourMoi: (Message) -> Unit = {},
    val onSupprimerPourTous: (Message) -> Unit = {},
    val onOuvrirRecherche: () -> Unit = {},
    val onCiter: (Message) -> Unit = {},
    val onAnnulerCitation: () -> Unit = {},
    val onReagir: (Message, String?) -> Unit = { _, _ -> },
    /** Double tap sur un message : la réaction rapide. */
    val onReactionRapide: (Message) -> Unit = {},
    /** Mettre le texte de mon message dans la saisie pour le modifier. */
    val onModifier: (Message) -> Unit = {},
    val onAnnulerModification: () -> Unit = {},
    val onMotsRecherche: (String) -> Unit = {},
    val onFermerRecherche: () -> Unit = {},
    val onAffiches: (List<Message>) -> Unit = {},
    val onFermerAlerte: () -> Unit = {},
    val onCodeSecurite: () -> Unit = {},
    /** Toucher l'en-tête : le profil du partenaire, pour lui donner un surnom. */
    val onPartenaire: () -> Unit = {},
    val onRafraichirCode: () -> Unit = {},
    val onBientot: (String) -> Unit = {},
    /** Média choisi, et ce qu'il faut faire une fois préparé (effacer la prise de vue temporaire). */
    val onMedia: (Uri, () -> Unit) -> Unit = { _, _ -> },
    val onVocal: (File, Long, ByteArray?) -> Unit = { _, _, _ -> },
    val onSignaler: (String?) -> Unit = {},
    val onOuvrirGifs: () -> Unit = {},
    val onMotsGifs: (String) -> Unit = {},
    val onChoisirGif: (GifApi) -> Unit = {},
    val onPlusGifs: () -> Unit = {},
    val onFermerGifs: () -> Unit = {},
    val apercuGif: suspend (String) -> ByteArray? = { null },
)

/** Onglet Messages sans état. */
@Composable
fun EcranMessages(
    etat: MessagesUiState,
    prenomPartenaire: String,
    actions: ActionsMessages,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
    medias: LecteurMedias? = null,
    reactionRapide: String = ReglagesMessagerie.REACTION_PAR_DEFAUT,
    membres: Map<String, ApparenceMembre> = emptyMap(),
    transcripteur: TranscripteurVocal? = null,
) {
    when (etat) {
        MessagesUiState.Chargement -> LoadingState(modifier.padding(Dimens.Space5))
        is MessagesUiState.Inscription -> Inscription(etat, prenomPartenaire, actions, modifier, margeBas)
        is MessagesUiState.Reprise -> Reprise(etat, actions, modifier, margeBas)
        is MessagesUiState.Conversation -> Conversation(etat, prenomPartenaire, actions, modifier, margeBas, medias, reactionRapide, membres, transcripteur)
    }
}

@Composable
private fun Formulaire(modifier: Modifier, margeBas: PaddingValues, contenu: @Composable () -> Unit) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(margeBas)
            .padding(horizontal = Dimens.Space5, vertical = Dimens.Space6),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space4),
    ) { contenu() }
}

@Composable
private fun Titre(texte: String, aide: List<String>? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            texte,
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        aide?.let { CocoAide(texte, it) }
    }
}

/** Derrière le « ? » de l'inscription. */
internal fun aideInscription(prenomPartenaire: String): List<String> = listOf(
    "L'un de vous crée l'espace et reçoit un code pour l'autre, valable 24 h, une seule fois. Donne-le de vive voix.",
    "$prenomPartenaire le saisit dans « J'ai un code » : vos messages sont alors chiffrés de bout en bout.",
    "Le code fait 8 lettres et chiffres, sans 0 ni O.",
)

@Composable
private fun Inscription(
    etat: MessagesUiState.Inscription,
    prenomPartenaire: String,
    actions: ActionsMessages,
    modifier: Modifier,
    margeBas: PaddingValues,
) {
    var code by rememberSaveable { mutableStateOf("") }
    Formulaire(modifier, margeBas) {
        Titre("Messagerie à deux", aide = aideInscription(prenomPartenaire))
        CocoCard(titre = "Je commence", icone = CocoIcons.Cadenas, modifier = Modifier.fillMaxWidth()) {
            Text(
                "Un code pour $prenomPartenaire · 24 h",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.semantics { contentDescription = "Tu recevras un code pour $prenomPartenaire, valable 24 heures." },
            )
            CocoButton(
                texte = "Créer notre espace",
                onClick = actions.onCreerEspace,
                enabled = !etat.enCours,
                chargement = etat.enCours,
                texteChargement = "Création…",
                modifier = Modifier.fillMaxWidth(),
            )
        }
        CocoCard(titre = "J'ai un code", icone = CocoIcons.Bulle, modifier = Modifier.fillMaxWidth()) {
            CocoTextField(
                valeur = code,
                onValeurChange = { code = it.uppercase().take(12) },
                libelle = "Code d'invitation",
                aide = "8 lettres et chiffres, sans 0 ni O",
                erreur = etat.erreur,
                enabled = !etat.enCours,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false),
            )
            CocoButton(
                texte = "Rejoindre l'espace",
                onClick = { actions.onRejoindre(code) },
                style = CocoButtonStyle.Tonal,
                enabled = !etat.enCours,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun Reprise(etat: MessagesUiState.Reprise, actions: ActionsMessages, modifier: Modifier, margeBas: PaddingValues) {
    Formulaire(modifier, margeBas) {
        Titre("Reconnecter ce téléphone")
        // Phrase d'avertissement gardée en clair : l'ancien téléphone est coupé et le code change.
        Text(
            "L'ancien téléphone sera déconnecté et ton code de sécurité changera.",
            style = MaterialTheme.typography.bodyLarge,
        )
        etat.erreur?.let { ErrorState(message = it) }
        CocoButton(
            texte = "Reconnecter ce téléphone",
            onClick = actions.onReprendre,
            enabled = !etat.enCours,
            chargement = etat.enCours,
            texteChargement = "Connexion…",
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * Demande une fois, à la première ouverture de la conversation, le droit d'afficher « Nouveau
 * message » quand l'appli est fermée (Android 13 et plus). Refusé : les messages arrivent quand
 * même, sans notification.
 */
@Composable
private fun DemandeNotifications() {
    if (Build.VERSION.SDK_INT < 33) return
    val context = LocalContext.current
    val demande = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        val accordee = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!accordee) demande.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Conversation(
    etat: MessagesUiState.Conversation,
    prenomPartenaire: String,
    actions: ActionsMessages,
    modifier: Modifier,
    margeBas: PaddingValues,
    medias: LecteurMedias?,
    reactionRapide: String,
    membres: Map<String, ApparenceMembre>,
    transcripteur: TranscripteurVocal?,
) {
    if (!LocalInspectionMode.current) DemandeNotifications()
    val textesVocaux = textesVocaux(transcripteur, etat.messages.firstOrNull()?.conversation, actions.onSignaler)
    val retourHaptique = LocalHapticFeedback.current
    val portee = rememberCoroutineScope()
    val delaiDoubleTouche = LocalViewConfiguration.current.doubleTapTimeoutMillis
    // Dernier second appui d'un double tap : une photo touchée juste avant ne s'ouvre pas.
    var secondAppui by remember { mutableLongStateOf(0L) }
    val vocal = medias?.let { rememberLecteurVocal(it) }
    val etatVocal = remember { EtatVocal() }
    // Fichier du média ouvert en plein écran : gardé à la rotation, la pièce est retrouvée dans la liste.
    var ouvert by rememberSaveable { mutableStateOf<String?>(null) }
    val visionneuse = remember(ouvert, etat.messages) {
        ouvert?.let { fichier ->
            etat.messages.firstNotNullOfOrNull { (it.contenu as? ContenuMessage.Media)?.piece?.takeIf { piece -> piece.fichier == fichier } }
        }
    }
    // Message dont le menu (appui long) ou la confirmation de suppression est ouvert.
    var menu by remember { mutableStateOf<Message?>(null) }
    var aSupprimer by remember { mutableStateOf<Message?>(null) }
    // Message dont on regarde qui a réagi (toucher les réactions sous la bulle).
    var reactionsDe by remember { mutableStateOf<IdMessage?>(null) }
    // Message auquel on réagit avec un emoji de la palette complète (le « + » du menu).
    var paletteDe by remember { mutableStateOf<IdMessage?>(null) }
    // Message retrouvé par la recherche : la liste y descend et le fait ressortir un instant.
    var retrouve by remember { mutableStateOf<IdMessage?>(null) }
    val parId = remember(etat.messages) { etat.messages.associateBy { it.id } }
    Box(modifier = modifier.fillMaxSize()) {
    val liste = rememberLazyListState()
    // Au retour de l'écran du code de sécurité, l'alerte « nouveau téléphone » est relue.
    LaunchedEffect(Unit) { actions.onRafraichirCode() }
    val indexRepere = etat.debutNonLus?.let { id -> etat.messages.indexOfFirst { it.id == id } }?.takeIf { it >= 0 }
    var premierDefilement by remember { mutableStateOf(true) }
    LaunchedEffect(retrouve, etat.recherche == null) {
        val id = retrouve ?: return@LaunchedEffect
        if (etat.recherche != null) return@LaunchedEffect
        val index = etat.messages.indexOfFirst { it.id == id }
        if (index >= 0) liste.scrollToItem(index)
        delay(DUREE_SURLIGNAGE)
        retrouve = null
    }
    LaunchedEffect(etat.messages.size) {
        if (etat.messages.isNotEmpty()) {
            // À l'ouverture, on reprend la lecture au repère ; ensuite, on suit les nouveaux messages.
            if (premierDefilement && indexRepere != null) liste.scrollToItem(indexRepere) else liste.animateScrollToItem(etat.messages.lastIndex)
            premierDefilement = false
        }
        actions.onAffiches(etat.messages)
    }
    Column(modifier = Modifier.fillMaxSize().imePadding()) {
        Column(
            modifier = Modifier.padding(horizontal = Dimens.Space4, vertical = Dimens.Space2),
            verticalArrangement = Arrangement.spacedBy(Dimens.Space2),
        ) {
            etat.invitation?.let { code ->
                CocoCard(titre = "Code pour $prenomPartenaire", icone = CocoIcons.Cadenas, tonale = true, modifier = Modifier.fillMaxWidth()) {
                    Text(code.chunked(4).joinToString(" "), style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "🗣️ De vive voix · 24 h · une fois",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.clearAndSetSemantics {
                            contentDescription = "À donner de vive voix. Valable 24 heures, une seule fois."
                        },
                    )
                }
            }
            if (etat.telephoneChange) {
                // Avertissement de sécurité : icône sobre et phrase claire, sans emoji.
                CocoCard(titre = "$prenomPartenaire a changé de téléphone", icone = CocoIcons.Alerte, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "Comparez vos codes avant tout message sensible.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
                        CocoButton(texte = "Comparer nos codes", onClick = actions.onCodeSecurite, style = CocoButtonStyle.Tonal, compact = true)
                        CocoButton(texte = "Plus tard", onClick = actions.onFermerAlerte, style = CocoButtonStyle.Texte, compact = true)
                    }
                }
            } else if (etat.recherche != null) {
                BarreRecherche(etat.recherche.mots, actions.onMotsRecherche, actions.onFermerRecherche)
            } else {
                // En-tête : à qui l'on écrit (photo ou initiale, puis prénom), et le code de sécurité en icône.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val partenaire = apparencePartenaire(membres, etat.moi)
                    // Photo et nom forment une seule cible : le profil du partenaire, pour son surnom.
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(MaterialTheme.shapes.medium)
                            .clickable(onClickLabel = "Changer le surnom", onClick = actions.onPartenaire)
                            .semantics(mergeDescendants = true) { heading() },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CocoAvatar(
                            initiale = prenomPartenaire.take(1).uppercase(),
                            couleur = Color(partenaire?.couleur ?: CouleurProfil.Lavande.argb),
                            photo = partenaire?.photo,
                            taille = TAILLE_AVATAR_EN_TETE,
                        )
                        Spacer(Modifier.width(Dimens.Space3))
                        Text(
                            prenomPartenaire,
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (etat.messages.isNotEmpty()) {
                        CocoIconButton(icone = CocoIcons.Recherche, contentDescription = "Rechercher", onClick = actions.onOuvrirRecherche)
                    }
                    CocoIconButton(icone = CocoIcons.Cadenas, contentDescription = "Code de sécurité", onClick = actions.onCodeSecurite)
                }
            }
            etat.erreurEnvoi?.let {
                Text(
                    "⚠️ $it",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.clearAndSetSemantics { contentDescription = it },
                )
            }
            if (etat.horsLigne) {
                Text(
                    "📴 Hors ligne · envoi au retour du réseau",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clearAndSetSemantics { contentDescription = "Hors ligne : envoi au retour du réseau" },
                )
            }
        }
        // Les bulles défilent jusqu'en bas de l'écran, derrière la zone de saisie et la barre de
        // navigation flottante. La zone de saisie se pose par-dessus, au-dessus de la barre (margeBas) ;
        // la liste laisse sous son dernier message la hauteur de cette zone plus margeBas.
        val densite = LocalDensity.current
        var hauteurSaisie by remember { mutableIntStateOf(0) }
        val basListe = margeBas.calculateBottomPadding() + with(densite) { hauteurSaisie.toDp() }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (etat.recherche != null) {
                ResultatsRecherche(
                    recherche = etat.recherche,
                    prenomPartenaire = prenomPartenaire,
                    onOuvrir = {
                        retrouve = it.id
                        actions.onFermerRecherche()
                    },
                    modifier = Modifier.fillMaxSize().padding(margeBas),
                )
            } else if (etat.messages.isEmpty()) {
                EmptyState(
                    titre = "Pas encore de message",
                    message = "Écris le premier à $prenomPartenaire.",
                    icone = CocoIcons.Bulle,
                    modifier = Modifier.fillMaxSize().padding(bottom = basListe).padding(Dimens.Space5),
                )
            } else {
                LazyColumn(
                    state = liste,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = Dimens.Space4,
                        end = Dimens.Space4,
                        top = Dimens.Space2,
                        bottom = Dimens.Space2 + basListe,
                    ),
                    verticalArrangement = Arrangement.spacedBy(Dimens.Space2),
                ) {
                    items(etat.messages, key = { it.id.valeur }) { message ->
                        // Dans le même élément que la bulle : les index de la liste restent ceux des messages.
                        Column(
                            modifier = Modifier
                                .then(
                                    if (message.id == retrouve) {
                                        Modifier.background(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.shapes.medium)
                                    } else {
                                        Modifier
                                    },
                                )
                                .appuiLong { menu = message }
                                .doubleTouche(
                                    actif = !message.supprimePourTous && message.contenu != null,
                                    onSecondAppui = { secondAppui = SystemClock.uptimeMillis() },
                                ) {
                                    retourHaptique.performHapticFeedback(HapticFeedbackType.LongPress)
                                    actions.onReactionRapide(message)
                                }
                                .glisserPourRepondre(actif = !message.supprimePourTous && message.contenu != null) { actions.onCiter(message) }
                                .semantics(mergeDescendants = true) {
                                    customActions = buildList {
                                        if (!message.supprimePourTous && message.contenu != null) {
                                            add(CustomAccessibilityAction("Répondre") { actions.onCiter(message); true })
                                            add(CustomAccessibilityAction("Réagir $reactionRapide") { actions.onReactionRapide(message); true })
                                            add(CustomAccessibilityAction("Réagir") { menu = message; true })
                                        }
                                        if (ReglesMessages.peutModifier(message, etat.moi, Instant.now())) {
                                            add(CustomAccessibilityAction("Modifier") { actions.onModifier(message); true })
                                        }
                                        add(CustomAccessibilityAction("Supprimer") { aSupprimer = message; true })
                                    }
                                },
                        ) {
                            if (message.id == etat.debutNonLus) RepereNonLus(etat.nombreNonLus)
                            if (message.reponseA != null && !message.supprimePourTous) {
                                val cite = parId[message.reponseA]
                                CitationBulle(
                                    cite = cite,
                                    auteur = if (cite?.sortant == true) "Toi" else prenomPartenaire,
                                    sortant = message.sortant,
                                    onToucher = { retrouve = message.reponseA },
                                )
                            }
                            val piece = (message.contenu as? ContenuMessage.Media)?.piece
                            if (piece != null && medias != null && vocal != null && !message.supprimePourTous) {
                                // Faux hors de la partie visible de la liste, et sous la visionneuse.
                                val aLEcran by remember(message.id) {
                                    derivedStateOf {
                                        ouvert == null && liste.layoutInfo.visibleItemsInfo.any { it.key == message.id.valeur }
                                    }
                                }
                                BulleMedia(
                                    piece = piece,
                                    envoiEnCours = message.etatEnvoi == EtatEnvoi.EnAttente,
                                    medias = medias,
                                    vocal = vocal,
                                    direction = if (message.sortant) DirectionMessage.Sortant else DirectionMessage.Entrant,
                                    auteur = if (message.sortant) "Toi" else prenomPartenaire,
                                    heure = heureBulle(message),
                                    heureParlee = heureParlee(message),
                                    statut = statutBulle(message),
                                    onReessayer = { actions.onReessayer(message) },
                                    onOuvrir = { piece ->
                                        // Attendre de savoir si c'est le début d'un double tap.
                                        val touche = SystemClock.uptimeMillis()
                                        portee.launch {
                                            delay(delaiDoubleTouche)
                                            if (secondAppui < touche) ouvert = piece.fichier
                                        }
                                    },
                                    aLEcran = aLEcran,
                                    texteVocal = textesVocaux(message.id, piece),
                                )
                            } else {
                                Bulle(message, prenomPartenaire, onReessayer = { actions.onReessayer(message) })
                            }
                            ReactionsBulle(
                                reactions = message.reactions,
                                sortant = message.sortant,
                                lecture = lectureReactions(message, etat.moi, prenomPartenaire),
                                onToucher = { reactionsDe = message.id },
                            )
                        }
                    }
                }
            }
            if (etat.recherche == null) {
                val fond = MaterialTheme.colorScheme.background
                val fondu = with(densite) { Dimens.Space4.toPx() }
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(margeBas)
                        .onSizeChanged { hauteurSaisie = it.height }
                        // Les bulles qui passent derrière s'effacent : fondu en haut, puis fond presque opaque.
                        .background(Brush.verticalGradient(listOf(fond.copy(alpha = 0f), fond.copy(alpha = OPACITE_SAISIE)), startY = 0f, endY = fondu))
                        .padding(top = Dimens.Space4),
                ) {
                    if (etat.partenaireEcrit) LigneEcriture(prenomPartenaire)
                    if (etat.preparations > 0) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.Space4),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.Space2),
                        ) {
                            LinearProgressIndicator(modifier = Modifier.weight(1f))
                            Text("Préparation…", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (etatVocal.enCours) BarreEnregistrement(etatVocal)
                    etat.gifs?.let { gifs ->
                        PanneauGifs(
                            etat = gifs,
                            onMots = actions.onMotsGifs,
                            onChoisir = actions.onChoisirGif,
                            onPlus = actions.onPlusGifs,
                            onFermer = actions.onFermerGifs,
                            apercu = actions.apercuGif,
                        )
                    }
                    etat.repondreA?.let { cite ->
                        BandeauCitation(cite, if (cite.sortant) "Toi" else prenomPartenaire, actions.onAnnulerCitation)
                    }
                    val enModification = etat.enModification
                    if (enModification != null) BandeauModification(enModification, actions.onAnnulerModification)
                    MessageComposer(
                        valeur = etat.saisie,
                        onValeurChange = actions.onSaisie,
                        onEnvoyer = actions.onEnvoyer,
                        onJoindre = {},
                        onMicro = {},
                        // Pendant une modification, seul le texte compte : ni pièce jointe ni vocal.
                        boutonMicro = if (enModification != null) ({}) else ({ BoutonVocal(etatVocal, actions.onVocal, actions.onSignaler) }),
                        boutonJoindre = if (enModification != null) {
                            { }
                        } else {
                            { BoutonJoindre(onChoisi = actions.onMedia, onRefus = actions.onSignaler, onGif = actions.onOuvrirGifs) }
                        },
                    )
                }
            }
        }
    }
    if (etat.recherche != null) BackHandler(onBack = actions.onFermerRecherche)
    if (etat.enModification != null) BackHandler(onBack = actions.onAnnulerModification)
    menu?.let { choisi ->
        MenuMessage(
            message = choisi,
            onFermer = { menu = null },
            onSupprimer = { aSupprimer = choisi },
            onRepondre = { actions.onCiter(choisi) },
            onReagir = { emoji -> actions.onReagir(choisi, emoji) },
            maReaction = etat.moi?.let { moi -> choisi.reactions.firstOrNull { it.membre == moi }?.emoji },
            onModifier = if (ReglesMessages.peutModifier(choisi, etat.moi, Instant.now())) ({ actions.onModifier(choisi) }) else null,
            onPalette = { paletteDe = choisi.id },
        )
    }
    paletteDe?.let { id ->
        val message = parId[id]
        if (message == null) {
            paletteDe = null
        } else {
            PaletteEmojis(
                onChoisi = { emoji ->
                    // Le même emoji une seconde fois retire la réaction, comme dans le menu.
                    val actuelle = etat.moi?.let { moi -> message.reactions.firstOrNull { it.membre == moi }?.emoji }
                    actions.onReagir(message, if (emoji == actuelle) null else emoji)
                    paletteDe = null
                },
                onFermer = { paletteDe = null },
            )
        }
    }
    reactionsDe?.let { id ->
        // Relu à chaque changement : une réaction retirée ailleurs disparaît de la feuille.
        val message = parId[id]?.takeIf { it.reactions.isNotEmpty() }
        if (message == null) {
            reactionsDe = null
        } else {
            FeuilleReactions(
                message = message,
                moi = etat.moi,
                membres = membres,
                prenomPartenaire = prenomPartenaire,
                onRetirer = { actions.onReagir(message, null) },
                onFermer = { reactionsDe = null },
            )
        }
    }
    aSupprimer?.let { choisi ->
        ConfirmationSuppression(
            message = choisi,
            moi = null,
            onPourMoi = {
                aSupprimer = null
                actions.onSupprimerPourMoi(choisi)
            },
            onPourTous = {
                aSupprimer = null
                actions.onSupprimerPourTous(choisi)
            },
            onAnnuler = { aSupprimer = null },
        )
    }
    visionneuse?.let { piece ->
        if (medias != null) VisionneuseMedia(piece, medias, onFermer = { ouvert = null }, onAnnoncer = actions.onBientot)
    }
    }
}

private fun heureBulle(message: Message): String {
    val heure = ReglesMessages.heureAffichee(message).atZone(ZoneId.systemDefault())
    return if (ReglesMessages.statut(message) == StatutDomaine.EnAttente) "envoi…" else formatHeure.format(heure)
}

private fun heureParlee(message: Message): String {
    val heure = ReglesMessages.heureAffichee(message).atZone(ZoneId.systemDefault())
    return if (ReglesMessages.statut(message) == StatutDomaine.EnAttente) "en attente d'envoi" else "${heure.hour} h ${"%02d".format(heure.minute)}"
}

private fun statutBulle(message: Message): StatutBulle? = when (ReglesMessages.statut(message)) {
    StatutDomaine.EnAttente -> null
    StatutDomaine.Echec -> StatutBulle.Echec
    StatutDomaine.Envoye -> StatutBulle.Envoye
    StatutDomaine.Recu -> StatutBulle.Distribue
    StatutDomaine.Lu -> StatutBulle.Lu
}

/**
 * Repère posé au-dessus du premier message non lu à l'ouverture. Lu comme un titre par TalkBack,
 * pour qu'on puisse y sauter et reprendre la lecture.
 */
@Composable
private fun RepereNonLus(nombre: Int) {
    val couleur = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Dimens.Space2)
            .semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.Space3),
    ) {
        HorizontalDivider(Modifier.weight(1f), thickness = Dimens.Filet, color = couleur)
        Text(
            if (nombre <= 1) "Nouveau message" else "$nombre nouveaux messages",
            style = MaterialTheme.typography.labelLarge,
            color = couleur,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(2f, fill = false),
        )
        HorizontalDivider(Modifier.weight(1f), thickness = Dimens.Filet, color = couleur)
    }
}

private val formatHeure = DateTimeFormatter.ofPattern("HH:mm")

/** « Réactions : ❤️ de toi, 😂 de Alex », lu par TalkBack. */
internal fun lectureReactions(message: Message, moi: fr.agdc.cocooning.core.messagerie.domaine.IdMembre?, prenomPartenaire: String): String =
    "Réactions : " + message.reactions.joinToString(", ") { "${it.emoji} de ${if (it.membre == moi) "toi" else prenomPartenaire}" }

/** Mention sous un texte modifié par son auteur. */
internal const val MENTION_MODIFIE = "Modifié"

/** Photo ou initiale du partenaire, à gauche de son prénom en haut de la conversation. */
private val TAILLE_AVATAR_EN_TETE = 40.dp

/** Temps pendant lequel un message retrouvé par la recherche ressort dans la conversation. */
private const val DUREE_SURLIGNAGE = 2_000L

@Composable
private fun Bulle(message: Message, prenomPartenaire: String, onReessayer: () -> Unit) {
    val heure = ReglesMessages.heureAffichee(message).atZone(ZoneId.systemDefault())
    val statut = ReglesMessages.statut(message)
    val texte = when {
        message.supprimePourTous -> "Message supprimé"
        else -> (message.contenu as? ContenuMessage.Texte)?.corps.orEmpty()
    }
    // « Modifié » devant l'heure : l'ancien texte n'est gardé nulle part.
    val modifie = message.modifieLe != null && !message.supprimePourTous
    MessageBubble(
        texte = texte,
        direction = if (message.sortant) DirectionMessage.Sortant else DirectionMessage.Entrant,
        auteur = if (message.sortant) "Toi" else prenomPartenaire,
        heure = when {
            statut == StatutDomaine.EnAttente -> "envoi…"
            modifie -> "$MENTION_MODIFIE · ${formatHeure.format(heure)}"
            else -> formatHeure.format(heure)
        },
        heureParlee = when {
            statut == StatutDomaine.EnAttente -> "en attente d'envoi"
            modifie -> "modifié, ${heure.hour} h ${"%02d".format(heure.minute)}"
            else -> "${heure.hour} h ${"%02d".format(heure.minute)}"
        },
        statut = when (statut) {
            StatutDomaine.EnAttente -> null
            StatutDomaine.Echec -> StatutBulle.Echec
            StatutDomaine.Envoye -> StatutBulle.Envoye
            StatutDomaine.Recu -> StatutBulle.Distribue
            StatutDomaine.Lu -> StatutBulle.Lu
        },
        onReessayer = onReessayer,
    )
}

@CocoPreviews
@Composable
private fun EcranMessagesPreview() {
    val t = Instant.parse("2026-11-28T18:02:00Z")
    val messages = listOf(
        apercu("1", false, "Tu rentres à quelle heure ce soir ?", t),
        apercu("2", true, "Vers 19 h, je passe prendre le pain", t.plusSeconds(60)),
    )
    CocooningTheme {
        val nouveau = apercu("3", false, "Et du fromage aussi !", t.plusSeconds(120))
        EcranMessages(
            MessagesUiState.Conversation(messages = messages + nouveau, debutNonLus = nouveau.id, nombreNonLus = 1),
            "Alex",
            ActionsMessages(),
        )
    }
}

@CocoPreviews
@Composable
private fun InscriptionPreview() {
    CocooningTheme { EcranMessages(MessagesUiState.Inscription(), "Alex", ActionsMessages()) }
}

private fun apercu(id: String, sortant: Boolean, texte: String, le: Instant) = Message(
    id = fr.agdc.cocooning.core.messagerie.domaine.IdMessage(id),
    conversation = fr.agdc.cocooning.core.messagerie.domaine.IdConversation("c"),
    auteur = fr.agdc.cocooning.core.messagerie.domaine.IdMembre(if (sortant) "moi" else "elle"),
    sortant = sortant,
    contenu = ContenuMessage.Texte(texte),
    reponseA = null,
    creeLe = le,
    arriveLe = le,
    etatEnvoi = fr.agdc.cocooning.core.messagerie.domaine.EtatEnvoi.Envoye,
    accuses = if (sortant) listOf(fr.agdc.cocooning.core.messagerie.domaine.Accuse(fr.agdc.cocooning.core.messagerie.domaine.IdMembre("elle"), le, le)) else emptyList(),
)

/** « Marie écrit… » sous la conversation (EF-MSG-07), lu une fois par TalkBack. */
@Composable
private fun LigneEcriture(prenomPartenaire: String) {
    Text(
        texteEcriture(prenomPartenaire),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.Space4, vertical = Dimens.Space1)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** Le libellé court de l'indicateur. */
internal fun texteEcriture(prenomPartenaire: String): String = "$prenomPartenaire écrit…"

/** Opacité du fond sous la zone de saisie, quand les bulles passent derrière. */
private const val OPACITE_SAISIE = 0.92f
