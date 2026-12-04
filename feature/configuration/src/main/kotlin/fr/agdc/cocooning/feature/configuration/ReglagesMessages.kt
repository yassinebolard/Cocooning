package fr.agdc.cocooning.feature.configuration

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.agdc.cocooning.core.profil.ReglagesMessagerie
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.BoutonPaletteEmojis
import fr.agdc.cocooning.designsystem.components.CocoAide
import fr.agdc.cocooning.designsystem.components.PaletteEmojis

/** Textes de Réglages > Messages. */
object TextesMessagerie {
    const val TITRE = "Messages"
    const val DOUBLE_TAP = "Double tap"

    val AIDE = listOf(
        "Touche deux fois un message pour y réagir avec cette réaction. Le + ouvre tous les emojis.",
        "Touche encore deux fois pour la retirer.",
        "Pour modifier un de tes messages : appui long, puis Modifier. C'est possible pendant 24 h.",
        "Ton partenaire voit seulement « Modifié », jamais l'ancien texte.",
    )

    fun resume(reglages: ReglagesMessagerie): String = "$DOUBLE_TAP : ${reglages.reaction}"
}

/** Réglages > Messages : la réaction posée par un double tap. */
@Composable
fun MessagesReglagesRoute(
    viewModel: ReglagesViewModel,
    onRetour: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    EcranReglagesMessages(etat.messagerie, viewModel::changerReactionRapide, onRetour, modifier, margeBas)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EcranReglagesMessages(
    reglages: ReglagesMessagerie,
    onReaction: (String) -> Unit,
    onRetour: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    var palette by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(margeBas)
            .padding(horizontal = Dimens.Space5, vertical = Dimens.Space6),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space3),
    ) {
        EnTeteReglages(TextesMessagerie.TITRE, null, onRetour) {
            CocoAide(titre = TextesMessagerie.TITRE, paragraphes = TextesMessagerie.AIDE)
        }
        TitreSectionReglages(TextesMessagerie.DOUBLE_TAP)
        FlowRow(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(Dimens.Space2),
            verticalArrangement = Arrangement.spacedBy(Dimens.Space2),
        ) {
            ReglagesMessagerie.REACTIONS.forEach { emoji ->
                val choisi = emoji == reglages.reaction
                Surface(
                    shape = CircleShape,
                    color = if (choisi) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = if (choisi) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                    modifier = Modifier
                        .size(Dimens.MinTouchTarget + 4.dp)
                        .selectable(selected = choisi, role = Role.RadioButton, onClick = { onReaction(emoji) })
                        .semantics { contentDescription = emoji },
                ) {
                    Box(contentAlignment = Alignment.Center) { Text(emoji, fontSize = 24.sp) }
                }
            }
            // Le « + » ouvre tous les emojis ; une réaction choisie là s'y affiche, en surbrillance.
            BoutonPaletteEmojis(
                onClick = { palette = true },
                emoji = reglages.reaction.takeIf { it !in ReglagesMessagerie.REACTIONS },
                modifier = Modifier.size(Dimens.MinTouchTarget + 4.dp),
            )
        }
    }
    if (palette) {
        PaletteEmojis(
            titre = TextesMessagerie.DOUBLE_TAP,
            onChoisi = { emoji ->
                onReaction(emoji)
                palette = false
            },
            onFermer = { palette = false },
        )
    }
}

@CocoPreviews
@Composable
private fun ReglagesMessagesPreview() {
    CocooningTheme {
        EcranReglagesMessages(ReglagesMessagerie(), onReaction = {}, onRetour = {})
    }
}
