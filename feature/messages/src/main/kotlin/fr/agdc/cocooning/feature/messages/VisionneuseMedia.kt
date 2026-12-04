package fr.agdc.cocooning.feature.messages

import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.util.Log
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import android.widget.ImageView
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import fr.agdc.cocooning.core.medias.LecteurMedias
import fr.agdc.cocooning.core.messagerie.domaine.PieceJointe
import fr.agdc.cocooning.core.messagerie.domaine.TypeMedia
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import kotlinx.coroutines.launch

/**
 * Décisions de la visionneuse, sans Android : testées à part.
 */
internal object ReglesVisionneuse {
    /** Glissement vers le bas, en dp, au delà duquel la visionneuse se ferme. */
    const val SEUIL_FERMETURE_DP = 120f

    /** Vitesse vers le bas, en dp par seconde, qui ferme même sur un glissement court. */
    const val VITESSE_FERMETURE_DP = 1200f

    /**
     * Les commandes après un toucher sur le média. Avec un lecteur d'écran (TalkBack), elles
     * restent affichées : il faut pouvoir les atteindre sans voir l'écran.
     */
    fun commandesApresToucher(visibles: Boolean, lecteurEcran: Boolean): Boolean = lecteurEcran || !visibles

    /** Ce qui est réellement affiché, commandes et barres système ensemble. */
    fun commandesAffichees(voulues: Boolean, lecteurEcran: Boolean): Boolean = voulues || lecteurEcran

    /** Faut-il fermer quand le doigt se lève, après un glissement de [decalageDp] vers le bas ? */
    fun fermerApresGlissement(decalageDp: Float, vitesseDp: Float): Boolean =
        decalageDp >= SEUIL_FERMETURE_DP || (decalageDp > 0f && vitesseDp >= VITESSE_FERMETURE_DP)

    /** Opacité du fond noir pendant le glissement : le fond s'éclaircit à l'approche du seuil. */
    fun opaciteFond(decalageDp: Float): Float = (1f - decalageDp / (SEUIL_FERMETURE_DP * 3f)).coerceIn(0.4f, 1f)
}

/**
 * Photo, GIF ou vidéo en plein écran, au dessus de toute l'appli (barre de navigation du bas
 * comprise) et en mode immersif : barres d'état et de navigation masquées avec les commandes.
 *
 * Un toucher affiche ou masque les commandes et les barres système, qui reviennent aussi d'un
 * glissement depuis le bord. Fermeture : retour système, bouton Fermer, ou glissement vers le bas
 * pour une photo ou un GIF. Les commandes, la position et la lecture d'une vidéo survivent à une
 * rotation.
 *
 * La boîte de dialogue hérite de la protection contre les captures d'écran de l'appli
 * (ENF-SEC-08, `SecureFlagPolicy.Inherit`). « Enregistrer » copie le média en clair dans la
 * galerie, seulement à la demande.
 */
@Composable
fun VisionneuseMedia(
    piece: PieceJointe,
    medias: LecteurMedias,
    onFermer: () -> Unit,
    onAnnoncer: (String) -> Unit,
) {
    Dialog(
        onDismissRequest = onFermer,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        ContenuVisionneuse(piece, medias, onFermer, onAnnoncer)
    }
}

// Marges fixes des barres système, même masquées.
@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContenuVisionneuse(
    piece: PieceJointe,
    medias: LecteurMedias,
    onFermer: () -> Unit,
    onAnnoncer: (String) -> Unit,
) {
    val portee = rememberCoroutineScope()
    val lecteurEcran = lecteurEcranActif()
    var voulues by rememberSaveable(piece.fichier) { mutableStateOf(true) }
    val affichees = ReglesVisionneuse.commandesAffichees(voulues, lecteurEcran)
    ModeImmersif(barresVisibles = affichees)

    val densite = LocalDensity.current.density
    var decalage by remember { mutableFloatStateOf(0f) }
    val glissable = piece.type != TypeMedia.Video
    val etatGlissement = rememberDraggableState { delta -> decalage = (decalage + delta).coerceAtLeast(0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = ReglesVisionneuse.opaciteFond(decalage / densite))),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { translationY = decalage }
                .then(
                    if (glissable) {
                        Modifier
                            .pointerInput(lecteurEcran) {
                                detectTapGestures(onTap = { voulues = ReglesVisionneuse.commandesApresToucher(voulues, lecteurEcran) })
                            }
                            .draggable(
                                state = etatGlissement,
                                orientation = Orientation.Vertical,
                                onDragStopped = { vitesse ->
                                    if (ReglesVisionneuse.fermerApresGlissement(decalage / densite, vitesse / densite)) {
                                        onFermer()
                                    } else {
                                        animate(decalage, 0f) { valeur, _ -> decalage = valeur }
                                    }
                                },
                            )
                    } else {
                        Modifier
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            when (piece.type) {
                TypeMedia.Video -> LecteurVideo(
                    piece = piece,
                    medias = medias,
                    commandesInitiales = affichees,
                    lecteurEcran = lecteurEcran,
                    onCommandes = { voulues = it },
                )
                TypeMedia.Gif -> {
                    val dessin by produceState<Drawable?>(null, piece.fichier) { value = medias.gif(piece) }
                    // Ouvert par un toucher : il tourne même si les animations sont coupées.
                    val affichee = appliAffichee()
                    dessin?.let {
                        ImageGif(it, joue = affichee, cadrage = ImageView.ScaleType.FIT_CENTER, modifier = Modifier.fillMaxSize())
                    } ?: CircularProgressIndicator(color = Color.White)
                }
                else -> {
                    val image by produceState<Bitmap?>(null, piece.fichier) { value = medias.image(piece, COTE_PLEIN_ECRAN) }
                    image?.let {
                        Image(it.asImageBitmap(), contentDescription = "Photo", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                    } ?: CircularProgressIndicator(color = Color.White)
                }
            }
        }
        AnimatedVisibility(
            visible = affichees,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    // Les marges ne bougent pas quand les barres se masquent : pas de saut des boutons.
                    .windowInsetsPadding(WindowInsets.systemBarsIgnoringVisibility.union(WindowInsets.displayCutout))
                    .padding(Dimens.Space2),
            ) {
                val couleurs = IconButtonDefaults.iconButtonColors(containerColor = Color.Black.copy(alpha = 0.5f), contentColor = Color.White)
                IconButton(
                    onClick = onFermer,
                    colors = couleurs,
                    modifier = Modifier.size(Dimens.MinTouchTarget).semantics { contentDescription = "Fermer" },
                ) {
                    Icon(CocoIcons.Fermer, contentDescription = null)
                }
                Box(Modifier.weight(1f))
                IconButton(
                    onClick = {
                        portee.launch {
                            onAnnoncer(if (medias.enregistrerDansGalerie(piece)) "Enregistré dans la galerie" else "Enregistrement impossible")
                        }
                    },
                    colors = couleurs,
                    modifier = Modifier.size(Dimens.MinTouchTarget).semantics { contentDescription = "Enregistrer dans la galerie" },
                ) {
                    Icon(CocoIcons.Enregistrer, contentDescription = null)
                }
            }
        }
    }
}

/**
 * Masque ou affiche les barres d'état et de navigation de la fenêtre de la boîte de dialogue (pas
 * celle de l'activité) ; elles reviennent un instant d'un glissement depuis le bord. Le média
 * passe aussi sous l'encoche en paysage. Les barres sont rendues à la fermeture.
 */
@Composable
private fun ModeImmersif(barresVisibles: Boolean) {
    val vue = LocalView.current
    val fenetre = (vue.parent as? DialogWindowProvider)?.window ?: return
    val controleur = remember(fenetre) {
        WindowCompat.getInsetsController(fenetre, fenetre.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }
    DisposableEffect(fenetre) {
        fenetre.attributes = fenetre.attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        fenetre.setDimAmount(0f)
        onDispose { controleur.show(WindowInsetsCompat.Type.systemBars()) }
    }
    LaunchedEffect(controleur, barresVisibles) {
        if (barresVisibles) {
            controleur.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controleur.hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}

/** Vrai quand un lecteur d'écran qui explore au toucher (TalkBack) est actif ; suit ses changements. */
@Composable
private fun lecteurEcranActif(): Boolean {
    val context = LocalContext.current
    val gestionnaire = remember(context) { context.getSystemService(AccessibilityManager::class.java) }
    var actif by remember(gestionnaire) { mutableStateOf(gestionnaire?.isTouchExplorationEnabled == true) }
    DisposableEffect(gestionnaire) {
        val ecouteur = AccessibilityManager.TouchExplorationStateChangeListener { actif = it }
        gestionnaire?.addTouchExplorationStateChangeListener(ecouteur)
        onDispose { gestionnaire?.removeTouchExplorationStateChangeListener(ecouteur) }
    }
    return actif
}

/**
 * Vidéo en plein écran. Les commandes du lecteur suivent la bascule de la visionneuse : un toucher
 * les affiche ou les masque, elles disparaissent seules pendant la lecture, et avec elles le bouton
 * Fermer et les barres système. Avec TalkBack, elles restent affichées.
 *
 * La position et la lecture en cours sont gardées à l'arrêt de l'activité (avant la sauvegarde de
 * son état, Android 9 et plus) pour reprendre au même endroit après une rotation. Le lecteur est mis
 * en pause et libéré à la fermeture.
 */
@OptIn(UnstableApi::class)
@Composable
private fun LecteurVideo(
    piece: PieceJointe,
    medias: LecteurMedias,
    commandesInitiales: Boolean,
    lecteurEcran: Boolean,
    onCommandes: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    var position by rememberSaveable(piece.fichier) { mutableLongStateOf(0L) }
    var enLecture by rememberSaveable(piece.fichier) { mutableStateOf(true) }
    // Vidéo que ce téléphone ne sait pas décoder (ex. HEVC 10 bits reçu d'un autre téléphone) ou
    // fichier abîmé : un message clair plutôt qu'un écran noir.
    var illisible by remember(piece.fichier) { mutableStateOf(false) }
    val lecteur = remember(piece.fichier) {
        ExoPlayer.Builder(context).build().apply {
            addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    Log.w("LecteurVideo", "Lecture impossible (${error.errorCodeName})", error)
                    illisible = true
                }
            })
            setMediaSource(medias.sourceLecture(piece))
            prepare()
            if (position > 0) seekTo(position)
            playWhenReady = enLecture
        }
    }
    val cycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lecteur, cycle) {
        val observateur = LifecycleEventObserver { _, evenement ->
            when (evenement) {
                Lifecycle.Event.ON_STOP -> {
                    position = lecteur.currentPosition
                    enLecture = lecteur.playWhenReady
                    lecteur.pause()
                }
                Lifecycle.Event.ON_START -> if (enLecture) lecteur.play()
                else -> Unit
            }
        }
        cycle.addObserver(observateur)
        onDispose {
            cycle.removeObserver(observateur)
            lecteur.pause()
            lecteur.release()
        }
    }
    val suivreCommandes by rememberUpdatedState(onCommandes)
    if (illisible) {
        // Fermer et Enregistrer restent à l'écran : la vidéo peut s'ouvrir avec une autre appli.
        LaunchedEffect(Unit) { suivreCommandes(true) }
        Text(
            TEXTE_VIDEO_ILLISIBLE,
            color = Color.White,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(Dimens.Space6),
        )
        return
    }
    AndroidView(
        factory = {
            PlayerView(it).apply {
                player = lecteur
                setControllerVisibilityListener(
                    PlayerView.ControllerVisibilityListener { visibilite -> suivreCommandes(visibilite == View.VISIBLE) },
                )
                if (commandesInitiales) showController() else hideController()
            }
        },
        update = { vue ->
            // Avec TalkBack, les commandes ne se masquent ni seules ni au toucher.
            vue.controllerShowTimeoutMs = if (lecteurEcran) 0 else DELAI_COMMANDES_VIDEO_MS
            vue.controllerHideOnTouch = !lecteurEcran
            if (lecteurEcran) vue.showController()
        },
        modifier = Modifier.fillMaxSize(),
    )
}

/** Affiché à la place d'une vidéo que ce téléphone ne sait pas lire ; « Enregistrer » reste possible. */
internal const val TEXTE_VIDEO_ILLISIBLE = "Vidéo illisible sur ce téléphone. Enregistre-la pour l'ouvrir avec une autre appli."

/** Délai par défaut de Media3 avant que les commandes d'une vidéo qui joue disparaissent. */
private const val DELAI_COMMANDES_VIDEO_MS = 5_000
private const val COTE_PLEIN_ECRAN = 2560
