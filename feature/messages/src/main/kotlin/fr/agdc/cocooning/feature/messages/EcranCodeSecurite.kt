package fr.agdc.cocooning.feature.messages

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.agdc.cocooning.core.reseau.VerificationCode
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoAide
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.CocoButtonStyle
import fr.agdc.cocooning.designsystem.components.CocoCard
import fr.agdc.cocooning.designsystem.components.CocoIconButton
import fr.agdc.cocooning.designsystem.components.EmptyState
import fr.agdc.cocooning.designsystem.components.LoadingState
import fr.agdc.cocooning.designsystem.icons.CocoIcons

/**
 * Écran du code de sécurité branché à son ViewModel.
 *
 * @param prenomPartenaire prénom affiché et lu par TalkBack.
 * @param margeBas marge basse fournie par la coquille (le bouton S.O.S n'est que sur l'accueil).
 */
@Composable
fun CodeSecuriteRoute(
    viewModel: CodeSecuriteViewModel,
    prenomPartenaire: String,
    onRetour: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    EcranCodeSecurite(
        etat = etat,
        prenomPartenaire = prenomPartenaire,
        onRetour = onRetour,
        onConfirmer = viewModel::confirmer,
        onDifferents = viewModel::signalerDifference,
        onReessayer = viewModel::charger,
        modifier = modifier,
        margeBas = margeBas,
    )
}

/**
 * Comparaison du code de sécurité entre les deux téléphones (EF-CPT-04, EF-CPT-09). Les 60
 * chiffres sont rangés en 12 groupes de 5, qui passent à la ligne quand le texte grandit ;
 * TalkBack lit chaque groupe chiffre par chiffre, avec sa position.
 */
@Composable
fun EcranCodeSecurite(
    etat: CodeSecuriteUiState,
    prenomPartenaire: String,
    onRetour: () -> Unit,
    onConfirmer: () -> Unit,
    onDifferents: () -> Unit,
    onReessayer: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(margeBas)
            .padding(horizontal = Dimens.Space5, vertical = Dimens.Space4),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space4),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
            CocoIconButton(icone = CocoIcons.Fermer, contentDescription = "Revenir à la conversation", onClick = onRetour)
            Text(
                "Code de sécurité",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            CocoAide("Code de sécurité", aideCodeSecurite(prenomPartenaire))
        }
        when (etat) {
            CodeSecuriteUiState.Chargement -> LoadingState(Modifier.fillMaxWidth().padding(Dimens.Space5))
            CodeSecuriteUiState.SansPartenaire -> EmptyState(
                titre = "Rien à comparer",
                message = "Le code apparaîtra quand $prenomPartenaire aura rejoint votre espace.",
                icone = CocoIcons.Cadenas,
            )
            CodeSecuriteUiState.Indisponible -> EmptyState(
                titre = "Code pas encore là",
                message = "Clé de $prenomPartenaire pas encore reçue. Reconnecte-toi, puis réessaie.",
                icone = CocoIcons.Cadenas,
                action = { CocoButton(texte = "Réessayer", onClick = onReessayer, style = CocoButtonStyle.Tonal) },
            )
            CodeSecuriteUiState.Erreur -> EmptyState(
                titre = "Code non calculé",
                message = "Réessaie dans un instant.",
                icone = CocoIcons.Alerte,
                action = { CocoButton(texte = "Réessayer", onClick = onReessayer, style = CocoButtonStyle.Tonal) },
            )
            is CodeSecuriteUiState.Code -> Code(etat, prenomPartenaire, onConfirmer, onDifferents)
        }
    }
}

@Composable
private fun Code(
    etat: CodeSecuriteUiState.Code,
    prenomPartenaire: String,
    onConfirmer: () -> Unit,
    onDifferents: () -> Unit,
) {
    when (etat.verification) {
        VerificationCode.Change -> Encadre(
            titre = "$prenomPartenaire a changé de téléphone",
            texte = "Nouveau code : comparez-le avant tout message sensible.",
            icone = CocoIcons.Alerte,
        )
        VerificationCode.Verifie -> Encadre(
            titre = "Code vérifié",
            texte = "Tu seras prévenu si $prenomPartenaire change de téléphone.",
            icone = CocoIcons.Coche,
            vigilance = false,
        )
        VerificationCode.NonVerifie -> Unit
    }
    Text(
        "Comparez ces 60 chiffres avec ceux de $prenomPartenaire, côte à côte ou à voix haute.",
        style = MaterialTheme.typography.bodyLarge,
    )
    GrilleCode(etat.groupes)
    if (etat.horsLigne) {
        Text(
            "Hors ligne : ce code n'est peut-être pas à jour.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (etat.differents) {
        Encadre(
            titre = "Les codes ne correspondent pas",
            texte = "N'écris rien de sensible. Vérifiez que vous êtes tous les deux sur cet écran ; " +
                "si les chiffres restent différents, parlez-en de vive voix avant de continuer.",
            icone = CocoIcons.Alerte,
            annonce = true,
        )
    }
    if (etat.verification != VerificationCode.Verifie) {
        CocoButton(
            texte = "Les codes sont identiques",
            onClick = onConfirmer,
            icone = CocoIcons.Coche,
            enabled = !etat.enCours,
            chargement = etat.enCours,
            texteChargement = "Enregistrement…",
            modifier = Modifier.fillMaxWidth(),
        )
        CocoButton(
            texte = "Ils sont différents",
            onClick = onDifferents,
            style = CocoButtonStyle.Contour,
            enabled = !etat.enCours,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Derrière le « ? » : pourquoi comparer, et quoi faire si les codes diffèrent. */
internal fun aideCodeSecurite(prenomPartenaire: String): List<String> = listOf(
    "Ouvre cet écran sur le téléphone de $prenomPartenaire aussi, puis comparez les 60 chiffres côte à côte ou lisez-les à voix haute.",
    "S'ils sont identiques, personne ne peut lire vos messages à votre place.",
    "S'ils restent différents, quelqu'un s'est peut-être glissé entre vos téléphones : n'écrivez rien de sensible et parlez-en de vive voix.",
    "Hors ligne, le code vient de la dernière clé reçue. Reconnecte-toi pour être sûr qu'il est à jour.",
    "Si $prenomPartenaire change de téléphone, Cocooning te préviendra et il faudra comparer de nouveau.",
)

/** Les 12 groupes de 5 chiffres, en chasse fixe pour que les colonnes s'alignent d'un téléphone à l'autre. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GrilleCode(groupes: List<String>) {
    CocoCard(tonale = true, modifier = Modifier.fillMaxWidth()) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Dimens.Space5, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(Dimens.Space3),
            maxItemsInEachRow = 3,
        ) {
            groupes.forEachIndexed { index, groupe ->
                Text(
                    text = groupe,
                    style = MaterialTheme.typography.headlineSmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.semantics {
                        // « Groupe 1 sur 12 : 3 1 4 1 5 » : un nombre de 5 chiffres serait lu « trente et un mille… ».
                        contentDescription = "Groupe ${index + 1} sur ${groupes.size} : ${groupe.toList().joinToString(" ")}"
                    },
                )
            }
        }
    }
}

/**
 * Encadré lu d'un bloc : fond `vigilance-douce` pour une alerte, `surface` tonale sinon. L'icône
 * et le titre portent le sens, pas la couleur seule.
 */
@Composable
private fun Encadre(titre: String, texte: String, icone: ImageVector, vigilance: Boolean = true, annonce: Boolean = false) {
    val cocoon = CocooningTheme.cocoon
    Surface(
        color = if (vigilance) cocoon.vigilanceDouce else MaterialTheme.colorScheme.surfaceContainer,
        contentColor = if (vigilance) cocoon.onVigilanceDouce else MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { if (annonce) liveRegion = LiveRegionMode.Polite },
    ) {
        Row(
            modifier = Modifier.padding(Dimens.Space4),
            horizontalArrangement = Arrangement.spacedBy(Dimens.Space3),
        ) {
            Icon(icone, contentDescription = null, modifier = Modifier.size(Dimens.Space6))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.Space1)) {
                Text(titre, style = MaterialTheme.typography.titleMedium)
                Text(texte, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

private val groupesApercu = "31415 92653 58979 32384 62643 38327 95028 84197 16939 93751 05820 97494".split(' ')

@CocoPreviews
@Composable
private fun CodeSecuritePreview() {
    CocooningTheme {
        EcranCodeSecurite(
            etat = CodeSecuriteUiState.Code(groupesApercu, VerificationCode.Change),
            prenomPartenaire = "Alex",
            onRetour = {},
            onConfirmer = {},
            onDifferents = {},
            onReessayer = {},
        )
    }
}

@CocoPreviews
@Composable
private fun CodeVerifiePreview() {
    CocooningTheme {
        EcranCodeSecurite(
            etat = CodeSecuriteUiState.Code(groupesApercu, VerificationCode.Verifie),
            prenomPartenaire = "Alex",
            onRetour = {},
            onConfirmer = {},
            onDifferents = {},
            onReessayer = {},
        )
    }
}
