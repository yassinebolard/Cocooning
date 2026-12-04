package fr.agdc.cocooning.feature.configuration

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation3.runtime.NavKey
import fr.agdc.cocooning.core.profil.CouleurProfil
import fr.agdc.cocooning.core.profil.MagasinProfils
import fr.agdc.cocooning.core.profil.PhotosProfils
import fr.agdc.cocooning.core.profil.Sexe
import fr.agdc.cocooning.core.profil.changerCouleur
import fr.agdc.cocooning.core.profil.changerPhoto
import fr.agdc.cocooning.core.profil.initiale
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoAide
import fr.agdc.cocooning.designsystem.components.CocoAvatar
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.CocoButtonStyle
import fr.agdc.cocooning.designsystem.components.ErrorState
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.ByteArrayOutputStream

/** Réglages > Mon profil : photo et couleur (EF-CPT-05). */
@Serializable
data object ProfilCle : NavKey

data class ProfilUi(
    val prenom: String = "",
    val sexe: Sexe? = null,
    /** Couleur choisie ; nulle si aucune, l'avatar prend alors [couleurAffichee]. */
    val couleur: CouleurProfil? = null,
    val couleurAffichee: CouleurProfil = CouleurProfil.Lavande,
    val photo: ByteArray? = null,
    val enCours: Boolean = false,
    val erreur: String? = null,
)

/**
 * Photo et couleur de mon profil. Toute modification repart chez les autres membres par la
 * messagerie chiffrée, à la synchro suivante.
 *
 * @param preparer réduit l'image choisie en JPEG carré de 512 px ; nul si elle est illisible.
 */
class ProfilViewModel(
    private val profils: MagasinProfils,
    private val photos: PhotosProfils,
    private val preparer: suspend (String) -> ByteArray?,
) : ViewModel() {
    private val local = MutableStateFlow(false to (null as String?))

    val etat: StateFlow<ProfilUi> = combine(profils.etat, photos.photo(PhotosProfils.MOI), local) { lu, photo, (enCours, erreur) ->
        val moi = lu.moi
        ProfilUi(
            prenom = moi?.prenom.orEmpty(),
            sexe = moi?.sexe,
            couleur = moi?.couleurProfil,
            couleurAffichee = moi?.couleurProfil ?: CouleurProfil.Lavande,
            photo = photo,
            enCours = enCours,
            erreur = erreur,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProfilUi())

    fun choisirCouleur(couleur: CouleurProfil) {
        viewModelScope.launch { profils.changerCouleur(couleur) }
    }

    /** Le sélecteur de photos a rendu [adresse] (nulle si l'utilisateur a annulé). */
    fun photoChoisie(adresse: String?) {
        if (adresse == null || local.value.first) return
        local.value = true to null
        viewModelScope.launch {
            val jpeg = try {
                preparer(adresse)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (jpeg == null) {
                local.value = false to PHOTO_ILLISIBLE
                return@launch
            }
            profils.changerPhoto(photos, jpeg)
            local.value = false to null
        }
    }

    fun retirerPhoto() {
        viewModelScope.launch { profils.changerPhoto(photos, null) }
    }

    companion object {
        internal const val PHOTO_ILLISIBLE = "Cette image n'a pas pu être ouverte. Choisis-en une autre."

        fun fabrique(profils: MagasinProfils, photos: PhotosProfils, context: Context): ViewModelProvider.Factory =
            viewModelFactory {
                val appli = context.applicationContext
                initializer { ProfilViewModel(profils, photos) { PhotoProfil.preparer(appli, Uri.parse(it)) } }
            }
    }
}

/** Photo de profil : carrée, 512 px, JPEG d'au plus 150 Ko (section 10), sans données EXIF. */
object PhotoProfil {
    const val COTE = 512
    const val POIDS_MAX = 150 * 1024

    suspend fun preparer(context: Context, uri: Uri): ByteArray? = withContext(Dispatchers.IO) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        // ImageDecoder applique la rotation EXIF ; on le fait décoder déjà réduit.
        val image = ImageDecoder.decodeBitmap(source) { decodeur, info, _ ->
            decodeur.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val petit = minOf(info.size.width, info.size.height)
            if (petit > COTE * 2) {
                val facteur = petit / (COTE * 2)
                decodeur.setTargetSize(info.size.width / facteur, info.size.height / facteur)
            }
        }
        carre(image)
    }

    /** Recadre au centre, réduit à [COTE] et compresse jusqu'à passer sous [POIDS_MAX]. Le JPEG n'a pas d'EXIF. */
    fun carre(image: Bitmap): ByteArray {
        val cote = minOf(image.width, image.height)
        val recadree = Bitmap.createBitmap(image, (image.width - cote) / 2, (image.height - cote) / 2, cote, cote)
        val finale = if (cote > COTE) Bitmap.createScaledBitmap(recadree, COTE, COTE, true) else recadree
        var qualite = 88
        while (true) {
            val flux = ByteArrayOutputStream()
            finale.compress(Bitmap.CompressFormat.JPEG, qualite, flux)
            if (flux.size() <= POIDS_MAX || qualite <= 40) return flux.toByteArray()
            qualite -= 12
        }
    }
}

/** Image affichable d'une photo de profil, décodée une fois par contenu. */
@Composable
fun rememberPhotoProfil(jpeg: ByteArray?): ImageBitmap? = remember(jpeg?.contentHashCode()) {
    jpeg?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }.getOrNull() }
}

@Composable
fun ProfilRoute(viewModel: ProfilViewModel, onRetour: () -> Unit, modifier: Modifier = Modifier, margeBas: PaddingValues = PaddingValues()) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    val choixPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        viewModel.photoChoisie(uri?.toString())
    }
    EcranProfil(
        etat = etat,
        photo = rememberPhotoProfil(etat.photo),
        onChoisirPhoto = { choixPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onRetirerPhoto = viewModel::retirerPhoto,
        onCouleur = viewModel::choisirCouleur,
        onRetour = onRetour,
        modifier = modifier,
        margeBas = margeBas,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EcranProfil(
    etat: ProfilUi,
    photo: ImageBitmap?,
    onChoisirPhoto: () -> Unit,
    onRetirerPhoto: () -> Unit,
    onCouleur: (CouleurProfil) -> Unit,
    onRetour: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(margeBas)
            .padding(horizontal = Dimens.Space5, vertical = Dimens.Space6),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space4),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { EnTeteReglages("Mon profil", null, onRetour) }
            CocoAide(titre = "Mon profil", paragraphes = AIDE_PROFIL)
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            CocoAvatar(
                initiale = initiale(etat.prenom),
                couleur = Color(etat.couleurAffichee.argb),
                photo = photo,
                taille = 128.dp,
                description = if (photo != null) "Ma photo" else "Mon initiale sur ma couleur",
            )
        }
        Text(
            text = etat.prenom,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        etat.erreur?.let { ErrorState(message = it) }
        CocoButton(
            texte = if (photo == null) "Choisir une photo" else "Changer de photo",
            onClick = onChoisirPhoto,
            icone = CocoIcons.Photo,
            style = CocoButtonStyle.Tonal,
            chargement = etat.enCours,
            texteChargement = "Préparation…",
            modifier = Modifier.fillMaxWidth(),
        )
        if (photo != null) {
            CocoButton(texte = "Retirer la photo", onClick = onRetirerPhoto, style = CocoButtonStyle.Texte, modifier = Modifier.fillMaxWidth())
        }
        Text(
            text = "Couleur",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.Space3), verticalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
            CouleurProfil.entries.forEach { couleur ->
                PastilleCouleur(couleur = couleur, choisie = couleur == etat.couleurAffichee, onClick = { onCouleur(couleur) })
            }
        }
    }
}

/** Pastille de couleur, 48 dp : un bouton radio pour TalkBack (« Lavande, sélectionné »). */
@Composable
private fun PastilleCouleur(couleur: CouleurProfil, choisie: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .border(if (choisie) 3.dp else 0.dp, if (choisie) MaterialTheme.colorScheme.onBackground else Color.Transparent, CircleShape)
            .selectable(selected = choisie, onClick = onClick, role = Role.RadioButton)
            .semantics { contentDescription = couleur.libelle }
            .padding(if (choisie) 6.dp else 0.dp)
            .clip(CircleShape)
            .background(Color(couleur.argb)),
        contentAlignment = Alignment.Center,
    ) {
        if (choisie) Icon(CocoIcons.Coche, contentDescription = null, tint = Color.White)
    }
}

/**
 * Ligne « Mon profil » en tête des Réglages : avatar, prénom, chevron. Toute la ligne est la cible.
 * Sert aussi à la ligne du partenaire, avec son propre [detail] et son [libelleClic].
 */
@Composable
fun LigneProfil(
    prenom: String,
    couleur: CouleurProfil,
    photo: ImageBitmap?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    detail: String = "Photo et couleur",
    libelleClic: String = "Ouvrir mon profil",
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClickLabel = libelleClic, onClick = onClick)
            .padding(vertical = Dimens.Space2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.Space3),
    ) {
        CocoAvatar(initiale = initiale(prenom), couleur = Color(couleur.argb), photo = photo, taille = 56.dp)
        Column(Modifier.weight(1f)) {
            Text(prenom, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(CocoIcons.Chevron, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

internal val AIDE_PROFIL = listOf(
    "Ta photo et ta couleur s'affichent chez ton partenaire : dans l'accueil, les messages et les notifications.",
    "Sans photo, ton initiale apparaît sur ta couleur.",
    "La photo part chiffrée, comme tes messages. Elle est réduite à 512 pixels.",
)

@CocoPreviews
@Composable
private fun EcranProfilPreview() {
    CocooningTheme {
        EcranProfil(
            etat = ProfilUi(prenom = "Alex", couleur = CouleurProfil.Rose, couleurAffichee = CouleurProfil.Rose),
            photo = null,
            onChoisirPhoto = {},
            onRetirerPhoto = {},
            onCouleur = {},
            onRetour = {},
        )
    }
}
