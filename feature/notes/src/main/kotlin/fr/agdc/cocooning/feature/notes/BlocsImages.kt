package fr.agdc.cocooning.feature.notes

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import fr.agdc.cocooning.core.notes.domaine.BlocVue
import fr.agdc.cocooning.core.notes.domaine.Dessin
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import fr.agdc.cocooning.core.notes.domaine.PieceJointe
import fr.agdc.cocooning.core.notes.domaine.TypeBloc
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoIconButton
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import java.io.File
import java.util.UUID

/** L'image de [piece], chargée (et téléchargée au besoin) hors du fil d'affichage. */
@Composable
internal fun rememberImage(images: ImagesNotes?, piece: PieceJointe?, cote: Int): ImageBitmap? {
    val image by produceState<ImageBitmap?>(null, images, piece?.media, cote) {
        value = if (images == null || piece == null) null else images.image(piece, cote)
    }
    return image
}

/**
 * Une image dans la note : toucher l'ouvre en grand, appui long propose de la retirer (aussi
 * proposé à TalkBack). Tant qu'elle n'est pas arrivée de l'autre téléphone, un cadre l'attend.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BlocImage(
    bloc: BlocVue,
    images: ImagesNotes?,
    onRetirer: () -> Unit,
    onDessin: ((Dessin, ByteArray, Int, Int) -> Unit)? = null,
) {
    val piece = bloc.piece
    // Un dessin s'affiche par son image ; ses traits servent à le reprendre.
    val estDessin = bloc.type == TypeBloc.DESSIN
    val image = rememberImage(images, if (estDessin) piece?.vignette else piece, COTE_NOTE)
    var grand by rememberSaveable { mutableStateOf(false) }
    var traits by remember { mutableStateOf<Dessin?>(null) }
    val portee = rememberCoroutineScope()
    val ouvrir: () -> Unit = {
        if (estDessin && onDessin != null && images != null && piece != null) {
            portee.launch { traits = images.lireDessin(piece) }
        } else if (image != null) {
            grand = true
        }
    }
    var menu by remember { mutableStateOf(false) }
    val nom = if (bloc.type == TypeBloc.DESSIN) "Dessin" else "Image"
    val ratio = piece?.let { p -> if ((p.largeur ?: 0) > 0 && (p.hauteur ?: 0) > 0) p.largeur!!.toFloat() / p.hauteur!! else null }
        ?: image?.let { it.width.toFloat() / it.height }
        ?: (4f / 3f)
    Box(Modifier.fillMaxWidth().padding(vertical = Dimens.Space2)) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = Dimens.MinTouchTarget * 10)
                .aspectRatio(ratio.coerceIn(0.4f, 3f))
                .clip(MaterialTheme.shapes.medium)
                .combinedClickable(onClick = ouvrir, onLongClick = { menu = true })
                .semantics {
                    contentDescription = if (image == null) "$nom en attente" else nom
                    role = Role.Image
                    if (image != null) onClick(label = if (estDessin && onDessin != null) "reprendre le dessin" else "agrandir") { ouvrir(); true }
                    customActions = listOf(CustomAccessibilityAction("Retirer") { onRetirer(); true })
                },
        ) {
            if (image != null) {
                Image(bitmap = image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Box(contentAlignment = Alignment.Center) {
                    Icon(CocoIcons.Photo, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text("Retirer") },
                leadingIcon = { Icon(CocoIcons.Corbeille, contentDescription = null) },
                onClick = { menu = false; onRetirer() },
            )
        }
    }
    if (grand && piece != null) ImageEnGrand(images, if (estDessin) piece.vignette ?: piece else piece, onFermer = { grand = false })
    traits?.let { initial ->
        EditeurDessin(
            initial = initial,
            onValider = { d ->
                traits = null
                if (d != initial && onDessin != null) rendrePng(d).let { (png, l, h) -> onDessin(d, png, l, h) }
            },
            onFermer = { traits = null },
        )
    }
}

/** Plein écran, fond noir, pincer pour zoomer. */
@Composable
internal fun ImageEnGrand(images: ImagesNotes?, piece: PieceJointe, onFermer: () -> Unit) {
    val image = rememberImage(images, piece, COTE_PLEIN_ECRAN)
    var echelle by remember { mutableFloatStateOf(1f) }
    var decalageX by remember { mutableFloatStateOf(0f) }
    var decalageY by remember { mutableFloatStateOf(0f) }
    val etat = rememberTransformableState { zoom, decalage, _ ->
        echelle = (echelle * zoom).coerceIn(1f, 5f)
        decalageX += decalage.x
        decalageY += decalage.y
        if (echelle == 1f) {
            decalageX = 0f
            decalageY = 0f
        }
    }
    Dialog(onDismissRequest = onFermer, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(color = Color.Black, modifier = Modifier.fillMaxSize()) {
            Box {
                if (image != null) {
                    Image(
                        bitmap = image,
                        contentDescription = "Image",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .transformable(etat)
                            .graphicsLayer(scaleX = echelle, scaleY = echelle, translationX = decalageX, translationY = decalageY),
                    )
                }
                CocoIconButton(
                    icone = CocoIcons.Fermer,
                    contentDescription = "Fermer",
                    onClick = onFermer,
                    tonal = true,
                    modifier = Modifier.align(Alignment.TopEnd).padding(Dimens.Space4),
                )
            }
        }
    }
}

/** Photo : galerie (sans permission) ou appareil photo. [onChoisie] reçoit l'image et de quoi effacer la copie temporaire. */
@Composable
internal fun BoutonImage(onChoisie: (Uri, () -> Unit) -> Unit) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var capture by rememberSaveable { mutableStateOf<String?>(null) }
    val galerie = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onChoisie(uri) {}
    }
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val fichier = capture?.let(::File)
        capture = null
        if (fichier != null) {
            if (ok && fichier.length() > 0) onChoisie(uriCapture(context, fichier)) { fichier.delete() } else fichier.delete()
        }
    }
    fun lancer() {
        val fichier = File(File(context.cacheDir, "capture").apply { mkdirs() }, "${UUID.randomUUID()}.jpg")
        capture = fichier.path
        try {
            photo.launch(uriCapture(context, fichier))
        } catch (e: ActivityNotFoundException) {
            capture = null
            fichier.delete()
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { accordee -> if (accordee) lancer() }
    Box {
        CocoIconButton(icone = CocoIcons.Photo, contentDescription = "Ajouter une image", onClick = { menu = true })
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text("Galerie") },
                leadingIcon = { Icon(CocoIcons.Photo, contentDescription = null) },
                onClick = {
                    menu = false
                    galerie.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
            )
            DropdownMenuItem(
                text = { Text("Photo") },
                leadingIcon = { Icon(CocoIcons.AppareilPhoto, contentDescription = null) },
                onClick = {
                    menu = false
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                        lancer()
                    } else {
                        permission.launch(Manifest.permission.CAMERA)
                    }
                },
            )
        }
    }
}

/** Même fournisseur que la messagerie (`cache/capture/`, déclaré par son manifeste). */
private fun uriCapture(context: Context, fichier: File): Uri =
    FileProvider.getUriForFile(context, "${context.packageName}.capture", fichier)

internal const val COTE_NOTE = 1080
internal const val COTE_VIGNETTE = 480
internal const val COTE_PLEIN_ECRAN = 2560
