package fr.agdc.cocooning.designsystem.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.sp
import androidx.emoji2.emojipicker.EmojiPickerView
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.icons.CocoIcons

/**
 * Tous les emojis, classés par thème, avec les derniers utilisés en tête : le sélecteur
 * d'AndroidX, entièrement sur le téléphone (aucune recherche ne part sur le réseau).
 * Choisir un emoji appelle [onChoisi] ; à l'appelant de fermer la feuille.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaletteEmojis(onChoisi: (String) -> Unit, onFermer: () -> Unit, titre: String = "Tous les emojis") {
    val choisir by rememberUpdatedState(onChoisi)
    ModalBottomSheet(onDismissRequest = onFermer, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            Text(
                titre,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = Dimens.Space5, vertical = Dimens.Space2).semantics { heading() },
            )
            AndroidView(
                factory = { context ->
                    EmojiPickerView(context).apply {
                        emojiGridColumns = COLONNES
                        setOnEmojiPickedListener { choisir(it.emoji) }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(HAUTEUR)
                    // La grille défile dans la feuille sans la refermer.
                    .nestedScroll(rememberNestedScrollInteropConnection()),
            )
        }
    }
}

/**
 * Le rond « + » placé après les réactions proposées : il ouvre [PaletteEmojis]. S'il porte
 * [emoji] (une réaction choisie hors de la liste), il le montre en surbrillance à la place du « + ».
 */
@Composable
fun BoutonPaletteEmojis(onClick: () -> Unit, modifier: Modifier = Modifier, emoji: String? = null) {
    Surface(
        shape = CircleShape,
        color = if (emoji != null) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .clickable(role = Role.Button, onClickLabel = "voir tous les emojis", onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = if (emoji != null) "$emoji, choisi. Tous les emojis" else "Tous les emojis"
                role = Role.Button
                if (emoji != null) selected = true
            },
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (emoji != null) {
                Text(emoji, fontSize = 24.sp)
            } else {
                Icon(CocoIcons.Plus, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private const val COLONNES = 8
private const val HAUTEUR = 0.7f
