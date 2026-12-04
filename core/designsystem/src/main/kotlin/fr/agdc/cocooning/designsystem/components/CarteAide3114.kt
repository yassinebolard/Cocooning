package fr.agdc.cocooning.designsystem.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.icons.CocoIcons

/**
 * Carte calme, fond lavande (`principale-douce`), jamais rouge : repères de santé et aide à la
 * personne. En-tête : icône, titre qui passe à la ligne, aide « ? » et croix si [onFermer].
 */
@Composable
fun CocoCarteDouce(
    titre: String,
    icone: ImageVector,
    modifier: Modifier = Modifier,
    aide: (@Composable () -> Unit)? = null,
    onFermer: (() -> Unit)? = null,
    descriptionFermer: String = "Fermer",
    contenu: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = scheme.primaryContainer, contentColor = scheme.onPrimaryContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = Dimens.Elevation0),
    ) {
        Column(
            modifier = Modifier.padding(start = Dimens.Space4, end = Dimens.Space2, top = Dimens.Space2, bottom = Dimens.Space4),
            verticalArrangement = Arrangement.spacedBy(Dimens.Space2),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
                Icon(icone, contentDescription = null, modifier = Modifier.size(Dimens.IconSize))
                Text(
                    titre,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() },
                )
                aide?.invoke()
                if (onFermer != null) CocoIconButton(icone = CocoIcons.Fermer, contentDescription = descriptionFermer, onClick = onFermer)
            }
            Column(Modifier.padding(end = Dimens.Space2), verticalArrangement = Arrangement.spacedBy(Dimens.Space2)) { contenu() }
        }
    }
}

/** Textes de la carte du 3114 (faits vérifiés sur sante.fr le 1er décembre 2026). */
object Aide3114 {
    const val NUMERO = "3114"
    const val TITRE = "Ça a l'air dur en ce moment."
    const val LIGNE = "Tu peux en parler, à toute heure."
    const val BOUTON = "Appeler le 3114"
    const val LIEN_AIDE = "Besoin de parler ?"
    val EXPLICATION = listOf(
        "Le 3114 est le numéro national de prévention du suicide. Des soignants formés t'écoutent, gratuitement, 24h/24 et 7j/7.",
        "Tu peux aussi appeler pour un proche.",
    )

    /**
     * Ouvre le composeur sur [numero] (ACTION_DIAL : rien n'est appelé sans une touche de plus,
     * aucune permission). Faux si aucun composeur n'est installé.
     */
    fun composer(context: Context, numero: String): Boolean = try {
        context.startActivity(
            Intent(Intent.ACTION_DIAL, Uri.parse("tel:$numero")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        true
    } catch (e: ActivityNotFoundException) {
        false
    }
}

/**
 * Carte du 3114 (cahier des charges section 5.5) : montrée après un point du jour qui évoque une
 * détresse importante, ou à la demande depuis l'aide de l'onglet Cycle.
 *
 * @param onComposer ouvre le composeur sur un numéro ; par défaut [Aide3114.composer].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CarteAide3114(
    onFermer: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onComposer: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val composer: (String) -> Unit = onComposer ?: { numero -> Aide3114.composer(context, numero) }
    CocoCarteDouce(
        titre = Aide3114.TITRE,
        icone = CocoIcons.Telephone,
        modifier = modifier,
        aide = { CocoAide("Le 3114", Aide3114.EXPLICATION) },
        onFermer = onFermer,
    ) {
        Text(Aide3114.LIGNE, style = MaterialTheme.typography.bodyLarge)
        CocoButton(
            texte = Aide3114.BOUTON,
            onClick = { composer(Aide3114.NUMERO) },
            icone = CocoIcons.Telephone,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = Aide3114.BOUTON },
        )
        Text("Gratuit, 24h/24.", style = MaterialTheme.typography.bodyMedium)
        FlowRow(itemVerticalAlignment = Alignment.CenterVertically) {
            Text("Danger immédiat :", style = MaterialTheme.typography.bodyMedium)
            LienNumero("15", composer)
            Text("ou", style = MaterialTheme.typography.bodyMedium)
            LienNumero("112", composer)
        }
    }
}

@Composable
private fun LienNumero(numero: String, composer: (String) -> Unit) {
    TextButton(
        onClick = { composer(numero) },
        contentPadding = PaddingValues(horizontal = Dimens.Space1),
        modifier = Modifier
            .sizeIn(minWidth = Dimens.MinTouchTarget, minHeight = Dimens.MinTouchTarget)
            .semantics { contentDescription = "Appeler le $numero" },
    ) {
        Text(
            numero,
            style = MaterialTheme.typography.bodyMedium,
            textDecoration = TextDecoration.Underline,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

@CocoPreviews
@Composable
private fun CarteAide3114Preview() {
    CocooningTheme {
        CarteAide3114(onFermer = {}, modifier = Modifier.padding(Dimens.Space5), onComposer = {})
    }
}
