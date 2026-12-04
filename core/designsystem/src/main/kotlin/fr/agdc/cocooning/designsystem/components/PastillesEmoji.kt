package fr.agdc.cocooning.designsystem.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import fr.agdc.cocooning.designsystem.CocoShapes
import fr.agdc.cocooning.designsystem.Dimens

/*
 * Briques de l'interface allégée : pastilles « emoji + 2 ou 3 mots » et tuiles en grille (icône monochrome + 1 ou 2 mots).
 * L'emoji est du texte (police système). TalkBack lit une phrase complète, jamais l'emoji.
 */

/**
 * Pastille d'information : « 🩸 dans 2 à 5 j ». Touchable si [onClick] est fourni (48 dp au moins).
 *
 * @param lecture phrase complète lue par TalkBack à la place du texte court.
 */
@Composable
fun PastilleEmoji(
    emoji: String,
    texte: String,
    lecture: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val semantique = Modifier.clearAndSetSemantics {
        contentDescription = lecture
        if (onClick != null) {
            role = Role.Button
            onClick { onClick(); true }
        }
    }
    val contenu: @Composable () -> Unit = {
        Row(
            modifier = Modifier.padding(horizontal = Dimens.Space3, vertical = Dimens.Space2),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.Space2),
        ) {
            Text(emoji, style = MaterialTheme.typography.titleMedium)
            Text(texte, style = MaterialTheme.typography.labelLarge)
        }
    }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = CocoShapes.Pilule,
            color = scheme.surfaceContainerHigh,
            contentColor = scheme.onSurface,
            modifier = modifier.heightIn(min = Dimens.MinTouchTarget).then(semantique),
        ) { contenu() }
    } else {
        Surface(
            shape = CocoShapes.Pilule,
            color = scheme.surfaceContainerHigh,
            contentColor = scheme.onSurface,
            modifier = modifier.then(semantique),
        ) { contenu() }
    }
}

/** Rangée de pastilles centrée, qui passe à la ligne quand le texte grandit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RangeePastilles(modifier: Modifier = Modifier, contenu: @Composable () -> Unit) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Dimens.Space2, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space2),
    ) { contenu() }
}

/** Une tuile de la grille : icône monochrome, libellé d'un ou deux mots, état facultatif. */
data class Tuile(
    val icone: ImageVector,
    val libelle: String,
    val onClick: () -> Unit,
    val etat: String? = null,
    /** Lu par TalkBack ; par défaut « libellé, état ». */
    val lecture: String = listOfNotNull(libelle, etat).joinToString(", "),
)

/**
 * Grille de tuiles : 3 colonnes, 2 quand le texte dépasse 150 %. Les tuiles d'une rangée ont la
 * hauteur de la plus haute, sans hauteur fixe.
 */
@Composable
fun GrilleTuiles(tuiles: List<Tuile>, modifier: Modifier = Modifier) {
    val colonnes = if (LocalDensity.current.fontScale >= 1.5f) 2 else 3
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
        tuiles.chunked(colonnes).forEach { rangee ->
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(Dimens.Space2),
            ) {
                rangee.forEach { tuile -> TuileIcone(tuile, Modifier.weight(1f).fillMaxHeight()) }
                repeat(colonnes - rangee.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun TuileIcone(tuile: Tuile, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = tuile.onClick,
        shape = MaterialTheme.shapes.large,
        color = scheme.surfaceContainer,
        contentColor = scheme.onSurface,
        modifier = modifier
            .heightIn(min = Dimens.ComfortTarget)
            .clearAndSetSemantics {
                contentDescription = tuile.lecture
                role = Role.Button
                onClick { tuile.onClick(); true }
            },
    ) {
        Column(
            modifier = Modifier.padding(vertical = Dimens.Space3, horizontal = Dimens.Space2),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.Space1, Alignment.CenterVertically),
        ) {
            // Même style que la barre de navigation : trait monochrome, teinte du thème.
            Icon(tuile.icone, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(Dimens.IconSize))
            Text(tuile.libelle, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
            tuile.etat?.let {
                Surface(shape = CocoShapes.Pilule, color = scheme.secondaryContainer, contentColor = scheme.onSecondaryContainer) {
                    Text(
                        it,
                        style = MaterialTheme.typography.labelSmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = Dimens.Space2, vertical = 2.dp),
                    )
                }
            }
        }
    }
}
