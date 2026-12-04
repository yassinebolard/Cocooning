package fr.agdc.cocooning.feature.messages

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import fr.agdc.cocooning.core.medias.EnregistreurVocal
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoIconButton
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import kotlinx.coroutines.delay
import java.io.File
import java.util.UUID
import kotlin.math.roundToInt

/** Partage la prise de vue en cours avec l'appareil photo (classe propre : pas de conflit de manifeste). */
class FournisseurCapture : FileProvider()

/** Fichier temporaire où l'appareil photo écrit (dans `cache/capture/`, partagé par [FournisseurCapture]). */
private fun nouvelleCapture(context: Context, extension: String): File {
    val dossier = File(context.cacheDir, "capture").apply { mkdirs() }
    return File(dossier, "${UUID.randomUUID()}.$extension")
}

private fun uriCapture(context: Context, fichier: File): Uri =
    FileProvider.getUriForFile(context, "${context.packageName}.capture", fichier)

/** Ce qu'on fait du fichier rendu par l'appareil photo. */
enum class RetourCapture {
    /** L'appareil photo a validé la prise de vue : on l'envoie. */
    Envoyer,

    /**
     * L'appareil photo s'est fermé sans valider, mais a laissé une prise de vue complète (c'est le
     * cas de l'appareil photo de l'émulateur, qui plante en enregistrant la vidéo) : on demande.
     */
    Proposer,

    /** Rien d'utilisable : on efface. */
    Effacer,
}

/** Décision au retour de l'appareil photo ; jamais d'envoi sans validation de l'utilisateur. */
fun retourCapture(valide: Boolean, taille: Long, lisible: Boolean): RetourCapture = when {
    taille <= 0L -> RetourCapture.Effacer
    valide -> RetourCapture.Envoyer
    lisible -> RetourCapture.Proposer
    else -> RetourCapture.Effacer
}

/** La prise de vue laissée sans validation est-elle complète (vidéo avec une durée, photo décodable) ? */
private fun captureLisible(fichier: File, video: Boolean): Boolean = try {
    if (video) {
        val infos = MediaMetadataRetriever()
        try {
            infos.setDataSource(fichier.path)
            (infos.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) > 0L
        } finally {
            infos.release()
        }
    } else {
        val bornes = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(fichier.path, bornes)
        bornes.outWidth > 0 && bornes.outHeight > 0
    }
} catch (e: RuntimeException) {
    false
}

/**
 * Bouton « + » : galerie (photos, GIF, vidéos, par le sélecteur d'Android, sans permission),
 * photo ou vidéo prise à l'instant. [onChoisi] reçoit le média et une fonction qui efface la
 * copie temporaire une fois le média chiffré.
 *
 * Le chemin de la prise de vue en cours survit à la recréation de l'écran (rotation, ou appli
 * fermée par Android pendant que l'appareil photo est ouvert) : sinon la vidéo filmée serait perdue.
 */
@Composable
fun BoutonJoindre(onChoisi: (Uri, () -> Unit) -> Unit, onRefus: (String) -> Unit, onGif: () -> Unit) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var capture by rememberSaveable { mutableStateOf<String?>(null) }
    var video by rememberSaveable { mutableStateOf(false) }
    var aProposer by rememberSaveable { mutableStateOf<String?>(null) }

    fun envoyer(fichier: File) = onChoisi(uriCapture(context, fichier)) { fichier.delete() }

    fun retour(valide: Boolean) {
        val fichier = capture?.let(::File) ?: return
        capture = null
        when (retourCapture(valide, fichier.length(), fichier.length() > 0 && captureLisible(fichier, video))) {
            RetourCapture.Envoyer -> envoyer(fichier)
            RetourCapture.Proposer -> aProposer = fichier.path
            RetourCapture.Effacer -> fichier.delete()
        }
    }

    val galerie = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onChoisi(uri) {}
    }
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> retour(ok) }
    val film = rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo()) { ok -> retour(ok) }
    fun lancerCapture() {
        val fichier = nouvelleCapture(context, if (video) "mp4" else "jpg")
        capture = fichier.path
        try {
            if (video) film.launch(uriCapture(context, fichier)) else photo.launch(uriCapture(context, fichier))
        } catch (e: ActivityNotFoundException) {
            capture = null
            fichier.delete()
            onRefus("Aucune appli d'appareil photo")
        }
    }
    val permissionCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { accordee ->
        if (accordee) lancerCapture() else onRefus("Appareil photo refusé")
    }
    fun prendre(enVideo: Boolean) {
        menu = false
        video = enVideo
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            lancerCapture()
        } else {
            permissionCamera.launch(Manifest.permission.CAMERA)
        }
    }

    aProposer?.let { chemin ->
        val fichier = File(chemin)
        val supprimer = {
            fichier.delete()
            aProposer = null
        }
        AlertDialog(
            onDismissRequest = supprimer,
            title = { Text("Appareil photo fermé") },
            text = { Text(if (video) "La vidéo filmée a été gardée. L'envoyer ?" else "La photo prise a été gardée. L'envoyer ?") },
            confirmButton = {
                TextButton(onClick = {
                    aProposer = null
                    envoyer(fichier)
                }) { Text("Envoyer") }
            },
            dismissButton = { TextButton(onClick = supprimer) { Text("Supprimer") } },
        )
    }

    Box {
        CocoIconButton(icone = CocoIcons.Plus, contentDescription = "Ajouter une pièce jointe", onClick = { menu = true })
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text("Galerie") },
                leadingIcon = { Icon(CocoIcons.Photo, contentDescription = null) },
                onClick = {
                    menu = false
                    galerie.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                },
            )
            DropdownMenuItem(
                text = { Text("GIF") },
                leadingIcon = { Text("GIF", style = MaterialTheme.typography.labelSmall) },
                onClick = {
                    menu = false
                    onGif()
                },
            )
            DropdownMenuItem(
                text = { Text("Photo") },
                leadingIcon = { Icon(CocoIcons.AppareilPhoto, contentDescription = null) },
                onClick = { prendre(enVideo = false) },
            )
            DropdownMenuItem(
                text = { Text("Vidéo") },
                leadingIcon = { Icon(CocoIcons.Video, contentDescription = null) },
                onClick = { prendre(enVideo = true) },
            )
        }
    }
}

/** État de l'enregistrement d'une note vocale, partagé entre le bouton et la barre. */
class EtatVocal {
    var enCours by mutableStateOf(false)
    var debut by mutableLongStateOf(0L)
    var annulation by mutableStateOf(false)
}

/**
 * Micro (EF-MSG-02) : maintenir pour enregistrer, relâcher pour envoyer, glisser vers la gauche
 * pour annuler. Un simple toucher rappelle le geste. TalkBack : un double toucher démarre, un
 * second envoie.
 */
@Composable
fun BoutonVocal(
    etat: EtatVocal,
    onTermine: (File, Long, ByteArray?) -> Unit,
    onMessage: (String?) -> Unit,
) {
    val context = LocalContext.current
    val vibreur = LocalHapticFeedback.current
    val seuilAnnulation = with(LocalDensity.current) { 96.dp.toPx() }
    val enregistreur = remember { EnregistreurVocal(context.applicationContext) }
    val niveaux = remember { mutableListOf<Float>() }
    val terminer by rememberUpdatedState(onTermine)
    val message by rememberUpdatedState(onMessage)
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { accordee ->
        message(if (accordee) "Maintiens le micro pour parler" else "Micro refusé")
    }
    DisposableEffect(enregistreur) { onDispose { enregistreur.annuler() } }

    fun demarrer(): Boolean {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            permission.launch(Manifest.permission.RECORD_AUDIO)
            return false
        }
        niveaux.clear()
        if (!enregistreur.demarrer()) {
            message("Micro indisponible")
            return false
        }
        vibreur.performHapticFeedback(HapticFeedbackType.LongPress)
        etat.enCours = true
        etat.annulation = false
        etat.debut = System.currentTimeMillis()
        message(null)
        return true
    }

    fun finir(annuler: Boolean) {
        if (!etat.enCours) return
        etat.enCours = false
        if (annuler) {
            enregistreur.annuler()
            return
        }
        val resultat = enregistreur.arreter()
        if (resultat == null) {
            message("Maintiens le micro pour parler")
        } else {
            terminer(resultat.first, resultat.second, onde(niveaux))
        }
    }
    enregistreur.surLimite = { finir(annuler = false) }

    // Volume du micro relevé 10 fois par seconde pour la forme d'onde.
    LaunchedEffect(etat.enCours) {
        while (etat.enCours) {
            niveaux += enregistreur.niveau()
            delay(100)
        }
    }

    val description = if (etat.enCours) "Envoyer la note vocale" else "Enregistrer un message vocal"
    Box(
        modifier = Modifier
            .size(Dimens.MinTouchTarget)
            .background(if (etat.enCours) MaterialTheme.colorScheme.primary else Color0, CircleShape)
            .semantics {
                contentDescription = description
                role = Role.Button
                onClick {
                    if (etat.enCours) finir(annuler = false) else demarrer()
                    true
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val appui = awaitFirstDown()
                    if (!demarrer()) return@awaitEachGesture
                    var annule = false
                    while (true) {
                        val evenement = awaitPointerEvent()
                        val doigt = evenement.changes.firstOrNull { it.id == appui.id } ?: break
                        annule = doigt.position.x - appui.position.x < -seuilAnnulation
                        etat.annulation = annule
                        if (!doigt.pressed) break
                        doigt.consume()
                    }
                    finir(annuler = annule)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            CocoIcons.Micro,
            contentDescription = null,
            tint = if (etat.enCours) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

private val Color0 = androidx.compose.ui.graphics.Color.Transparent

/** Ramène les volumes relevés à 64 valeurs de 0 à 255. */
private fun onde(niveaux: List<Float>): ByteArray? {
    if (niveaux.isEmpty()) return null
    val n = minOf(64, niveaux.size)
    return ByteArray(n) { i ->
        val debut = i * niveaux.size / n
        val fin = maxOf(debut + 1, (i + 1) * niveaux.size / n)
        val v = niveaux.subList(debut, fin).max()
        // Racine : les voix calmes restent visibles.
        (kotlin.math.sqrt(v.coerceIn(0f, 1f)) * 255).roundToInt().toByte()
    }
}

/** Barre affichée au-dessus de la saisie pendant l'enregistrement : durée et geste d'annulation. */
@Composable
fun BarreEnregistrement(etat: EtatVocal, modifier: Modifier = Modifier) {
    var maintenant by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(etat.enCours) {
        while (etat.enCours) {
            maintenant = System.currentTimeMillis()
            delay(200)
        }
    }
    val secondes = ((maintenant - etat.debut) / 1000).coerceAtLeast(0)
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = Dimens.Space4, vertical = Dimens.Space1),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.Space2),
    ) {
        Box(Modifier.size(10.dp).background(MaterialTheme.colorScheme.error, CircleShape))
        Text("${secondes / 60}:${(secondes % 60).toString().padStart(2, '0')}", style = MaterialTheme.typography.titleMedium)
        Box(Modifier.weight(1f))
        Text(
            if (etat.annulation) "Relâcher pour annuler" else "‹ Glisser pour annuler",
            style = MaterialTheme.typography.bodyMedium,
            color = if (etat.annulation) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
