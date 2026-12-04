package fr.agdc.cocooning.feature.messages

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.util.Log
import android.widget.ImageView
import androidx.annotation.OptIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import fr.agdc.cocooning.core.medias.LecteurMedias
import fr.agdc.cocooning.core.messagerie.domaine.EtatPieceJointe
import fr.agdc.cocooning.core.messagerie.domaine.PieceJointe
import fr.agdc.cocooning.core.messagerie.domaine.TypeMedia
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.DirectionMessage
import fr.agdc.cocooning.designsystem.components.ImageBubble
import fr.agdc.cocooning.designsystem.components.StatutMessage
import fr.agdc.cocooning.designsystem.components.TexteVocal
import fr.agdc.cocooning.designsystem.components.VoiceBubble
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Lecteur des notes vocales de la conversation : une seule à la fois, déchiffrée au fil de la
 * lecture, à la vitesse 1×, 1,5× ou 2× (EF-MSG-02).
 */
@Stable
class LecteurVocal(context: Context, private val medias: LecteurMedias) {
    var enCours by mutableStateOf<String?>(null)
        private set
    var enLecture by mutableStateOf(false)
        private set
    var progression by mutableFloatStateOf(0f)
        private set
    var vitesse by mutableFloatStateOf(1f)
        private set

    private val lecteur = ExoPlayer.Builder(context).build().apply {
        setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(),
            true,
        )
        addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                enLecture = isPlaying
            }

            override fun onPlayerError(error: PlaybackException) {
                // Note abîmée ou illisible : on revient à l'état de repos, sans planter.
                Log.w("LecteurVocal", "Lecture impossible (${error.errorCodeName})", error)
                progression = 0f
                enCours = null
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    pause()
                    seekTo(0)
                    progression = 0f
                    enCours = null
                }
            }
        })
    }

    @OptIn(UnstableApi::class)
    fun basculer(piece: PieceJointe) {
        if (enCours == piece.fichier) {
            if (lecteur.isPlaying) lecteur.pause() else lecteur.play()
            return
        }
        lecteur.setMediaSource(medias.sourceLecture(piece))
        lecteur.prepare()
        lecteur.setPlaybackSpeed(vitesse)
        lecteur.play()
        enCours = piece.fichier
        progression = 0f
    }

    fun vitesseSuivante() {
        vitesse = when (vitesse) {
            1f -> 1.5f
            1.5f -> 2f
            else -> 1f
        }
        lecteur.setPlaybackSpeed(vitesse)
    }

    /** Fait avancer [progression] tant que la note joue. */
    suspend fun suivre() {
        while (true) {
            val duree = lecteur.duration
            if (enCours != null && duree > 0) progression = (lecteur.currentPosition.toFloat() / duree).coerceIn(0f, 1f)
            delay(if (enLecture) 50 else 250)
        }
    }

    fun liberer() = lecteur.release()

    companion object {
        fun texteVitesse(vitesse: Float) = when (vitesse) {
            1f -> "1×"
            1.5f -> "1,5×"
            else -> "2×"
        }
    }
}

@Composable
fun rememberLecteurVocal(medias: LecteurMedias): LecteurVocal {
    val context = LocalContext.current
    val lecteur = remember(medias) { LecteurVocal(context.applicationContext, medias) }
    DisposableEffect(lecteur) { onDispose { lecteur.liberer() } }
    LaunchedEffect(lecteur) { lecteur.suivre() }
    return lecteur
}

/** « 2,1 Mo » ou « 840 Ko » pour les détails d'une bulle. */
fun poidsLisible(octets: Long): String = when {
    octets >= 1_000_000 -> String.format(Locale.FRANCE, "%.1f Mo", octets / 1_000_000.0)
    else -> "${maxOf(1, octets / 1000)} Ko"
}

/**
 * Bulle d'un message avec pièce jointe : note vocale, photo, GIF ou vidéo. Tant que le fichier
 * n'est pas là, la vignette reçue avec le message s'affiche avec un cercle d'attente.
 *
 * Un GIF tourne en boucle dans la conversation. Si les animations sont coupées sur le téléphone,
 * il reste fixe et se lance au toucher, dans la visionneuse.
 *
 * Le poids du fichier (et la durée d'une vidéo) n'apparaît qu'en touchant l'heure sous la bulle.
 *
 * @param aLEcran la bulle est dans la partie visible de la liste : un GIF n'est déchiffré et ne
 * tourne qu'à cette condition.
 * @param texteVocal texte d'une note vocale, tiré sur ce téléphone ([textesVocaux]).
 */
@Composable
fun BulleMedia(
    piece: PieceJointe,
    envoiEnCours: Boolean,
    medias: LecteurMedias,
    vocal: LecteurVocal,
    direction: DirectionMessage,
    auteur: String,
    heure: String,
    heureParlee: String,
    statut: StatutMessage?,
    onReessayer: () -> Unit,
    onOuvrir: (PieceJointe) -> Unit,
    aLEcran: Boolean = true,
    texteVocal: TexteVocal? = null,
) {
    val disponible = medias.disponible(piece)
    if (piece.type == TypeMedia.Vocal) {
        val actif = vocal.enCours == piece.fichier
        VoiceBubble(
            dureeSecondes = (piece.dureeMs / 1000).toInt().coerceAtLeast(1),
            amplitudes = piece.onde?.map { (it.toInt() and 0xFF) / 255f }?.takeIf { it.isNotEmpty() } ?: OndePlate,
            enLecture = actif && vocal.enLecture,
            onLecturePause = { if (disponible) vocal.basculer(piece) },
            direction = direction,
            auteur = auteur,
            heure = if (piece.etat == EtatPieceJointe.ATelecharger) "Réception… · $heure" else heure,
            heureParlee = heureParlee,
            progression = { if (vocal.enCours == piece.fichier) vocal.progression else 0f },
            statut = statut,
            onReessayer = onReessayer,
            vitesse = LecteurVocal.texteVitesse(vocal.vitesse),
            onVitesse = vocal::vitesseSuivante,
            // La durée est déjà dans la bulle : seul le poids reste en détail.
            details = poidsLisible(piece.taille),
            texteVocal = texteVocal,
        )
        return
    }
    val libelle = when (piece.type) {
        TypeMedia.Gif -> "GIF"
        TypeMedia.Video -> "Vidéo"
        else -> "Photo"
    }
    val etat = when (piece.etat) {
        EtatPieceJointe.ATelecharger -> "Réception…"
        EtatPieceJointe.Indisponible -> "Indisponible"
        else -> null
    }
    val animationsCoupees = CocooningTheme.motion.animationsCoupees
    val gifAnime = piece.type == TypeMedia.Gif && disponible && !animationsCoupees
    val affichee = appliAffichee()
    ImageBubble(
        onOuvrir = { if (disponible) onOuvrir(piece) },
        direction = direction,
        auteur = auteur,
        heure = heure,
        heureParlee = heureParlee,
        statut = statut,
        onReessayer = onReessayer,
        libelle = libelle,
        etat = etat,
        details = detailsFichier(piece),
    ) {
        val densite = LocalDensity.current
        var gif by remember(piece.fichier) { mutableStateOf<Drawable?>(null) }
        LaunchedEffect(piece.fichier, piece.etat, gifAnime, aLEcran) {
            if (gifAnime && aLEcran && gif == null) {
                // Un GIF qui ne fait que passer pendant un défilement rapide n'est pas déchiffré.
                delay(DELAI_GIF_MS)
                gif = medias.gif(piece, with(densite) { LargeurBulleGif.roundToPx() }, with(densite) { HauteurBulleGif.roundToPx() })
            }
        }
        val anime = gif?.takeIf { gifAnime }
        // Un GIF animé garde la vignette en attendant : le fichier n'est déchiffré qu'une fois.
        val image by produceState<Bitmap?>(null, piece.fichier, piece.etat, gifAnime) {
            value = medias.vignette(piece)
            if (disponible && !gifAnime && piece.type != TypeMedia.Video) medias.image(piece, COTE_BULLE)?.let { value = it }
        }
        if (anime != null) {
            ImageGif(anime, joue = aLEcran && affichee, cadrage = ImageView.ScaleType.CENTER_CROP, modifier = Modifier.fillMaxSize())
        } else {
            image?.let {
                Image(it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        val attente = piece.etat == EtatPieceJointe.ATelecharger || (envoiEnCours && piece.etat == EtatPieceJointe.ATeleverser)
        when {
            attente -> CircularProgressIndicator(modifier = Modifier.size(32.dp), color = Color.White, strokeWidth = 3.dp)
            disponible && (piece.type == TypeMedia.Video || (piece.type == TypeMedia.Gif && animationsCoupees)) -> Box(
                modifier = Modifier.size(Dimens.MinTouchTarget).background(Color.Black.copy(alpha = 0.55f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(CocoIcons.Lecture, contentDescription = null, tint = Color.White)
            }
        }
    }
}

/** Ce qui s'affiche sous l'heure quand on la touche : durée d'une vidéo, puis poids. */
private fun detailsFichier(piece: PieceJointe): String = listOfNotNull(
    if (piece.type == TypeMedia.Video) dureeLisible(piece.dureeMs) else null,
    poidsLisible(piece.taille),
).joinToString(" · ")

private fun dureeLisible(ms: Long): String {
    val s = (ms / 1000).toInt()
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

private const val COTE_BULLE = 720
private const val DELAI_GIF_MS = 120L
/** Plus grande taille de la vignette d'une bulle (ImageBubble : 200 dp de large, en 4:3). */
private val LargeurBulleGif = 200.dp
private val HauteurBulleGif = 150.dp
private val OndePlate = List(24) { 0.3f }
