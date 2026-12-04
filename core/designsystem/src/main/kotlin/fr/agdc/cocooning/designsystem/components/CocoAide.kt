package fr.agdc.cocooning.designsystem.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.icons.CocoIcons

/*
 * Interface allégée : l'écran montre l'essentiel en 1 à 3 mots, les explications attendent
 * derrière le bouton d'aide (?). Elles restent lisibles par TalkBack et à 200 %.
 */

/**
 * Bouton « ? » qui ouvre les explications d'un écran ou d'un bloc dans une fenêtre.
 * TalkBack lit « Aide : [titre] ».
 *
 * @param paragraphes une idée par paragraphe, phrases courtes.
 * @param lien bouton discret en bas de la fenêtre (« Besoin de parler ? »), qui la ferme puis
 *   appelle [onLien] ; aucun si nul.
 */
@Composable
fun CocoAide(
    titre: String,
    paragraphes: List<String>,
    modifier: Modifier = Modifier,
    lien: String? = null,
    onLien: () -> Unit = {},
) {
    var ouverte by rememberSaveable { mutableStateOf(false) }
    CocoIconButton(
        icone = CocoIcons.Aide,
        contentDescription = "Aide : $titre",
        onClick = { ouverte = true },
        modifier = modifier,
    )
    if (ouverte) {
        AlertDialog(
            onDismissRequest = { ouverte = false },
            icon = { Icon(CocoIcons.Aide, contentDescription = null) },
            title = { Text(titre) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(Dimens.Space3),
                ) {
                    // Espaces insécables dans les guillemets : « Partage » ne se coupe pas en fin de ligne.
                    paragraphes.forEach { Text(insecables(it), style = MaterialTheme.typography.bodyMedium) }
                }
            },
            confirmButton = { TextButton(onClick = { ouverte = false }) { Text("Compris") } },
            dismissButton = lien?.let {
                {
                    TextButton(onClick = {
                        ouverte = false
                        onLien()
                    }) { Text(it) }
                }
            },
        )
    }
}

private val Insecable = Char(0xA0)

private fun insecables(texte: String): String =
    texte.replace("« ", "«$Insecable").replace(" »", "$Insecable»")

/**
 * Ligne d'un menu (Réglages) : icône, libellé court, valeur actuelle en dessous, chevron.
 * Toute la ligne est la cible (56 dp au moins) ; le texte passe à la ligne au lieu d'être tronqué.
 *
 * @param valeur l'état en quelques mots (« Prêt », « 2 réglages à faire »), nul s'il n'y a rien à dire.
 * @param attention valeur en couleur d'erreur, pour ce qui demande d'agir.
 */
@Composable
fun CocoLigneMenu(
    icone: ImageVector,
    libelle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    valeur: String? = null,
    attention: Boolean = false,
    /** Emoji à la place de [icone], décoratif : le libellé dit tout. */
    emoji: String? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = Dimens.Space2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.Space4),
    ) {
        if (emoji != null) {
            Box(Modifier.size(Dimens.IconSize).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
                Text(emoji, style = MaterialTheme.typography.titleLarge)
            }
        } else {
            Icon(icone, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(Dimens.IconSize))
        }
        Column(Modifier.weight(1f)) {
            Text(libelle, style = MaterialTheme.typography.bodyLarge, color = scheme.onBackground)
            if (valeur != null) {
                Text(
                    valeur,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (attention) scheme.error else scheme.onSurfaceVariant,
                )
            }
        }
        Icon(CocoIcons.Chevron, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(Dimens.IconSizeSmall))
    }
}

@CocoPreviews
@Composable
private fun CocoAidePreview() {
    CocooningTheme {
        Column(Modifier.padding(Dimens.Space5)) {
            CocoAide("Mon cycle", listOf("Les prévisions sont des estimations."))
            CocoLigneMenu(CocoIcons.Cloche, "Notifications", onClick = {}, valeur = "Messages, humeur")
            CocoLigneMenu(CocoIcons.Alerte, "S.O.S", onClick = {}, valeur = "1 réglage à faire", attention = true)
        }
    }
}
