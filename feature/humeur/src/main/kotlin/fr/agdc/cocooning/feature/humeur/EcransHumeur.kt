package fr.agdc.cocooning.feature.humeur

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.agdc.cocooning.core.profil.PuceHumeur
import fr.agdc.cocooning.core.profil.Sexe
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CarteAide3114
import fr.agdc.cocooning.designsystem.components.CocoAide
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.CocoButtonStyle
import fr.agdc.cocooning.designsystem.components.CocoCard
import fr.agdc.cocooning.designsystem.components.CocoFilterChip
import fr.agdc.cocooning.designsystem.components.CocoIconButton
import fr.agdc.cocooning.designsystem.components.CocoTextField
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import fr.agdc.cocooning.core.profil.EnvoiHumeur
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private val formatHeure = DateTimeFormatter.ofPattern("HH'h'mm")

/** Cartes de l'accueil : ce que les autres partagent, puis ce que je partage (EF-NTF-08). */
@Composable
fun CartesHumeurRoute(viewModel: CartesHumeurViewModel, onPartager: () -> Unit, modifier: Modifier = Modifier) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    CartesHumeur(etat, onPartager, modifier)
}

@Composable
fun CartesHumeur(etat: CartesHumeurUi, onPartager: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
        etat.recues.forEach { carte ->
            CocoCard(titre = carte.prenom, emoji = "💭", tonale = true, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = carte.texte,
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    text = "🕓 ${carte.heure.format(formatHeure)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clearAndSetSemantics { contentDescription = "Partagé à ${carte.heure.format(formatHeure)}" },
                )
            }
        }
        if (etat.mienne != null) {
            CocoCard(titre = "Mon humeur", emoji = "🌤️", onClick = onPartager, modifier = Modifier.fillMaxWidth()) {
                Text(text = etat.mienne, style = MaterialTheme.typography.bodyMedium)
                if (etat.enAttente) {
                    Text(
                        text = "⏳ en attente d'envoi",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.clearAndSetSemantics { contentDescription = "En attente d'envoi" },
                    )
                }
            }
        } else {
            CocoButton(
                texte = "Partager mon humeur",
                onClick = onPartager,
                style = CocoButtonStyle.Tonal,
                icone = CocoIcons.Soleil,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Écran d'envoi : puces d'humeur et de besoins, texte court facultatif (EF-NTF-08). */
@Composable
fun EnvoiHumeurRoute(
    viewModel: EnvoiHumeurViewModel,
    onTermine: (String) -> Unit,
    onRetour: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    LaunchedEffect(etat.termine, etat.aide3114) { if (!etat.aide3114) etat.termine?.let(onTermine) }
    if (etat.aide3114) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(margeBas)
                .padding(horizontal = Dimens.Space5, vertical = Dimens.Space6),
        ) {
            CarteAide3114(onFermer = viewModel::fermerAide, modifier = Modifier.fillMaxWidth())
        }
        return
    }
    EcranEnvoiHumeur(
        etat = etat,
        humeurs = viewModel.humeurs,
        besoins = viewModel.besoins,
        actions = ActionsEnvoiHumeur(
            onBasculer = viewModel::basculer,
            onTexte = viewModel::changerTexte,
            onEnvoyer = viewModel::envoyer,
            onRetirer = viewModel::retirer,
            onRetour = onRetour,
        ),
        modifier = modifier,
        margeBas = margeBas,
    )
}

data class ActionsEnvoiHumeur(
    val onBasculer: (String) -> Unit = {},
    val onTexte: (String) -> Unit = {},
    val onEnvoyer: () -> Unit = {},
    val onRetirer: () -> Unit = {},
    val onRetour: () -> Unit = {},
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EcranEnvoiHumeur(
    etat: EnvoiHumeurUi,
    humeurs: List<PuceHumeur>,
    besoins: List<PuceHumeur>,
    actions: ActionsEnvoiHumeur,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(margeBas)
            .padding(horizontal = Dimens.Space5, vertical = Dimens.Space6),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space4),
    ) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
            CocoIconButton(icone = CocoIcons.Fermer, contentDescription = "Fermer", onClick = actions.onRetour)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.Space1)) {
                Text(
                    text = "Mon humeur",
                    style = MaterialTheme.typography.headlineMedium,
                    color = scheme.onBackground,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = sousTitreCourt(etat.destinataires),
                    style = MaterialTheme.typography.bodyLarge,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.clearAndSetSemantics { contentDescription = sousTitre(etat.destinataires) },
                )
            }
            CocoAide("Mon humeur", AIDE_HUMEUR)
        }

        GroupePuces("Je me sens", "😊", humeurs, etat, actions.onBasculer)
        GroupePuces("J'ai besoin", "🤲", besoins, etat, actions.onBasculer)

        CocoTextField(
            valeur = etat.texte,
            onValeurChange = actions.onTexte,
            libelle = "Un mot de plus (facultatif)",
            // Le compteur n'apparaît qu'une fois qu'on écrit.
            aide = etat.texte.trim().length.takeIf { it > 0 }?.let { "$it sur ${EnvoiHumeur.TEXTE_MAX} caractères" },
            erreur = if (etat.texteTropLong) "Pas plus de ${EnvoiHumeur.TEXTE_MAX} caractères" else null,
            singleLine = false,
            modifier = Modifier.fillMaxWidth(),
        )

        Text(
            text = "🕓 Jusqu'à demain 4 h",
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.clearAndSetSemantics { contentDescription = "Affiché jusqu'à demain 4 h" },
        )

        CocoButton(
            texte = "Envoyer",
            onClick = actions.onEnvoyer,
            enabled = etat.envoyable,
            icone = CocoIcons.Envoyer,
            modifier = Modifier.fillMaxWidth(),
        )
        if (etat.dejaPartage) {
            CocoButton(
                texte = "Retirer",
                onClick = actions.onRetirer,
                style = CocoButtonStyle.Texte,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupePuces(titre: String, emoji: String, puces: List<PuceHumeur>, etat: EnvoiHumeurUi, onBasculer: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
        Text(
            text = "$emoji $titre",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.clearAndSetSemantics {
                contentDescription = titre
                heading()
            },
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Dimens.Space2),
            verticalArrangement = Arrangement.spacedBy(Dimens.Space2),
        ) {
            puces.forEach { puce ->
                CocoFilterChip(
                    libelle = puce.libelle(etat.sexe),
                    choisi = puce.code in etat.choisies,
                    onClick = { onBasculer(puce.code) },
                    emoji = emojiPuce(puce.code),
                )
            }
        }
    }
}

/** Un emoji par puce, pour la lire d'un coup d'œil ; nul pour une puce inconnue. */
internal fun emojiPuce(code: String): String? = when (code) {
    "humeur.joie" -> "😄"
    "humeur.serenite" -> "😌"
    "humeur.amour" -> "🥰"
    "humeur.calin" -> "🤗"
    "humeur.fatigue" -> "😴"
    "humeur.stress" -> "😬"
    "humeur.irritable" -> "😤"
    "humeur.tristesse" -> "😢"
    "humeur.malade" -> "🤒"
    "besoin.calme" -> "🤫"
    "besoin.calin" -> "🫂"
    "besoin.parler" -> "🗣️"
    "besoin.aide" -> "🧹"
    "besoin.seul" -> "🌿"
    "besoin.sortir" -> "🚶"
    else -> null
}

internal val AIDE_HUMEUR = listOf(
    "Choisis une ou plusieurs puces, et un mot si tu veux.",
    "Ton humeur s'affiche sur l'accueil de ton partenaire, qui reçoit une notification.",
    "Elle disparaît d'elle-même le lendemain à 4 h. « Retirer » l'efface avant.",
)

/** « 📩 Alex » : à qui part l'humeur, en court. */
internal fun sousTitreCourt(destinataires: List<String>): String = when (destinataires.size) {
    0 -> "📩 dès que ton partenaire t'aura rejoint"
    else -> "📩 ${destinataires.joinToString(", ")}"
}

private fun sousTitre(destinataires: List<String>): String = when (destinataires.size) {
    0 -> "Envoyé dès que ton partenaire aura rejoint ton espace."
    1 -> "${destinataires.first()} recevra une notification."
    else -> "${destinataires.joinToString(", ")} recevront une notification."
}

@CocoPreviews
@Composable
private fun CartesHumeurPreview() {
    CocooningTheme {
        CartesHumeur(
            etat = CartesHumeurUi(
                recues = listOf(CarteRecue("f", "Alex", "Fatiguée, besoin de calme", LocalTime.of(18, 42))),
                mienne = "Câlin, envie d'un câlin",
            ),
            onPartager = {},
            modifier = Modifier.padding(Dimens.Space5),
        )
    }
}

@CocoPreviews
@Composable
private fun EcranEnvoiHumeurPreview() {
    val vm = fr.agdc.cocooning.core.profil.CatalogueHumeur.puces
    CocooningTheme {
        EcranEnvoiHumeur(
            etat = EnvoiHumeurUi(sexe = Sexe.Homme, choisies = setOf("humeur.fatigue", "besoin.calme"), destinataires = listOf("Alex")),
            humeurs = vm.filter { it.type == PuceHumeur.Type.Humeur },
            besoins = vm.filter { it.type == PuceHumeur.Type.Besoin },
            actions = ActionsEnvoiHumeur(),
        )
    }
}
