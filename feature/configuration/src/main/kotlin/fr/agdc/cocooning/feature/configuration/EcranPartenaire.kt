package fr.agdc.cocooning.feature.configuration

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation3.runtime.NavKey
import fr.agdc.cocooning.core.profil.CouleurProfil
import fr.agdc.cocooning.core.profil.EtatProfils
import fr.agdc.cocooning.core.profil.MagasinProfils
import fr.agdc.cocooning.core.profil.PhotosProfils
import fr.agdc.cocooning.core.profil.Prenom
import fr.agdc.cocooning.core.profil.Surnom
import fr.agdc.cocooning.core.profil.changerSurnom
import fr.agdc.cocooning.core.profil.initiale
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoAide
import fr.agdc.cocooning.designsystem.components.CocoAvatar
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.CocoButtonStyle
import fr.agdc.cocooning.designsystem.components.CocoTextField
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/** Réglages > le profil du partenaire : son surnom sur ce téléphone. */
@Serializable
data object PartenaireCle : NavKey

/**
 * @param membre identifiant de l'autre membre ; nul tant qu'il n'a pas rejoint l'espace.
 * @param prenom son prénom, tel qu'il l'a choisi.
 * @param surnom celui que ce téléphone lui donne, vide s'il n'en a pas.
 */
data class PartenaireUi(
    val charge: Boolean = false,
    val membre: String? = null,
    val prenom: String = "",
    val surnom: String = "",
    val couleur: CouleurProfil = CouleurProfil.Lavande,
    val photo: ByteArray? = null,
) {
    /** Le nom que l'appli affiche pour lui. */
    val nom: String get() = surnom.ifBlank { prenom }
}

/** Le partenaire tel que ce téléphone le connaît (le premier autre membre : en V1 il n'y en a qu'un). */
fun partenaireDe(etat: EtatProfils): PartenaireUi {
    val (membre, profil) = etat.autres.entries.firstOrNull() ?: return PartenaireUi(charge = true)
    return PartenaireUi(
        charge = true,
        membre = membre,
        prenom = profil.prenom,
        surnom = etat.surnoms[membre].orEmpty(),
        couleur = profil.couleurProfil ?: CouleurProfil.Lavande,
    )
}

/**
 * Le surnom du partenaire. Il reste sur ce téléphone, dans les préférences chiffrées et la
 * sauvegarde ; il ne part jamais, ni au serveur ni au partenaire.
 *
 * @param profils le magasin réel (pas celui des surnoms) : l'écran montre aussi le vrai prénom.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PartenaireViewModel(private val profils: MagasinProfils, photos: PhotosProfils) : ViewModel() {
    private val partenaire = profils.etat.map(::partenaireDe).distinctUntilChanged()

    val etat: StateFlow<PartenaireUi> = combine(
        partenaire,
        partenaire.map { it.membre }.distinctUntilChanged().flatMapLatest { membre ->
            if (membre == null) flowOf(null) else photos.photo(membre)
        },
    ) { lu, photo -> lu.copy(photo = photo) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PartenaireUi())

    /** Enregistre [saisie] ; vide, elle retire le surnom. */
    fun changerSurnom(saisie: String) {
        val membre = etat.value.membre ?: return
        viewModelScope.launch { profils.changerSurnom(membre, saisie) }
    }

    companion object {
        fun fabrique(profils: MagasinProfils, photos: PhotosProfils): ViewModelProvider.Factory = viewModelFactory {
            initializer { PartenaireViewModel(profils, photos) }
        }
    }
}

@Composable
fun PartenaireRoute(viewModel: PartenaireViewModel, onRetour: () -> Unit, modifier: Modifier = Modifier, margeBas: PaddingValues = PaddingValues()) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    EcranPartenaire(
        etat = etat,
        photo = rememberPhotoProfil(etat.photo),
        onEnregistrer = { saisie ->
            viewModel.changerSurnom(saisie)
            onRetour()
        },
        onRetour = onRetour,
        modifier = modifier,
        margeBas = margeBas,
    )
}

/** Le profil du partenaire : sa photo, son prénom et le surnom qu'on lui donne ici. */
@Composable
fun EcranPartenaire(
    etat: PartenaireUi,
    photo: ImageBitmap?,
    onEnregistrer: (String) -> Unit,
    onRetour: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    // Repart du surnom enregistré une fois l'état lu, pas du champ vide du premier affichage.
    var saisie by rememberSaveable(etat.charge, etat.surnom) { mutableStateOf(etat.surnom) }
    val normalise = Surnom.normaliser(saisie)
    val tropLong = Prenom.normaliser(saisie).length > Surnom.MAX
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(margeBas)
            .padding(horizontal = Dimens.Space5, vertical = Dimens.Space6),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space4),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { EnTeteReglages(TITRE, null, onRetour) }
            CocoAide(titre = TITRE, paragraphes = aideSurnom(etat.prenom))
        }
        if (etat.membre == null) {
            if (etat.charge) {
                Text(PAS_ENCORE, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return@Column
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            CocoAvatar(
                initiale = initiale(etat.nom),
                couleur = Color(etat.couleur.argb),
                photo = photo,
                taille = 128.dp,
                description = if (photo != null) "Photo de ${etat.nom}" else "Initiale de ${etat.nom}",
            )
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = etat.nom,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
            if (etat.surnom.isNotBlank()) {
                Text(
                    text = etat.prenom,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
        CocoTextField(
            valeur = saisie,
            onValeurChange = { saisie = it.take(Surnom.MAX + 10) },
            libelle = "Surnom",
            aide = "Visible ici seulement",
            erreur = if (tropLong) "Pas plus de ${Surnom.MAX} caractères" else null,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (!tropLong) onEnregistrer(normalise) }),
            modifier = Modifier.fillMaxWidth(),
        )
        CocoButton(
            texte = "Enregistrer",
            onClick = { onEnregistrer(normalise) },
            icone = CocoIcons.Coche,
            enabled = !tropLong && normalise != etat.surnom,
            modifier = Modifier.fillMaxWidth(),
        )
        if (etat.surnom.isNotBlank()) {
            CocoButton(
                texte = "Retirer le surnom",
                onClick = { onEnregistrer("") },
                style = CocoButtonStyle.Texte,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private const val TITRE = "Surnom"
private const val PAS_ENCORE = "Ton partenaire n'a pas encore rejoint l'espace."

internal fun aideSurnom(prenom: String): List<String> {
    val qui = prenom.ifBlank { "ton partenaire" }
    return listOf(
        "Le surnom remplace « $qui » partout dans Cocooning : messages, notifications, accueil, S.O.S, agenda et notes.",
        "Il reste sur ce téléphone et dans ta sauvegarde. Il ne part jamais, ni au serveur ni à $qui.",
        "Vide, le prénom revient.",
    )
}

@CocoPreviews
@Composable
private fun EcranPartenairePreview() {
    CocooningTheme {
        EcranPartenaire(
            etat = PartenaireUi(charge = true, membre = "m", prenom = "Yassine", surnom = "Mon cœur", couleur = CouleurProfil.Ciel),
            photo = null,
            onEnregistrer = {},
            onRetour = {},
        )
    }
}
