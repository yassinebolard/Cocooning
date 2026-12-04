package fr.agdc.cocooning.feature.messages

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import fr.agdc.cocooning.core.messagerie.domaine.ContenuMessage
import fr.agdc.cocooning.core.messagerie.domaine.Message
import fr.agdc.cocooning.core.messagerie.domaine.ReglesMessages
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoIconButton
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import androidx.compose.material3.Icon
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Champ de recherche qui remplace l'en-tête de la conversation (EF-MSG-11). */
@Composable
internal fun BarreRecherche(mots: String, onMots: (String) -> Unit, onFermer: () -> Unit) {
    val focus = remember { FocusRequester() }
    val clavier = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { focus.requestFocus() }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = mots,
            onValueChange = onMots,
            placeholder = { Text("Rechercher") },
            leadingIcon = { Icon(CocoIcons.Recherche, contentDescription = null) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { clavier?.hide() }),
            modifier = Modifier.weight(1f).focusRequester(focus),
        )
        CocoIconButton(icone = CocoIcons.Fermer, contentDescription = "Fermer la recherche", onClick = onFermer)
    }
}

/** Textes trouvés, du plus récent au plus ancien ; toucher un résultat y ramène dans la conversation. */
@Composable
internal fun ResultatsRecherche(
    recherche: MessagesUiState.RechercheMessages,
    prenomPartenaire: String,
    onOuvrir: (Message) -> Unit,
    modifier: Modifier = Modifier,
) {
    val assez = recherche.mots.trim().length >= ReglesMessages.RECHERCHE_MIN
    Column(modifier = modifier) {
        if (assez) {
            Text(
                when (val n = recherche.resultats.size) {
                    0 -> "Aucun résultat"
                    1 -> "1 résultat"
                    else -> "$n résultats"
                },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(horizontal = Dimens.Space4, vertical = Dimens.Space2)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        LazyColumn(contentPadding = PaddingValues(bottom = Dimens.Space4)) {
            items(recherche.resultats, key = { it.id.valeur }) { message ->
                LigneResultat(message, recherche.mots, if (message.sortant) "Toi" else prenomPartenaire) { onOuvrir(message) }
                HorizontalDivider(thickness = Dimens.Filet, modifier = Modifier.padding(horizontal = Dimens.Space4))
            }
        }
    }
}

@Composable
private fun LigneResultat(message: Message, mots: String, auteur: String, onClick: () -> Unit) {
    val texte = (message.contenu as? ContenuMessage.Texte)?.corps.orEmpty()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.ComfortTarget)
            .clickable(role = Role.Button, onClickLabel = "voir dans la conversation", onClick = onClick)
            .padding(horizontal = Dimens.Space4, vertical = Dimens.Space2),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space1),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
            Text(auteur, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Text(
                dateResultat(message),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            extraitSurligne(texte, mots),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private val formatJour = DateTimeFormatter.ofPattern("d MMM", Locale.FRENCH)
private val formatJourAnnee = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.FRENCH)
private val formatHeureResultat = DateTimeFormatter.ofPattern("HH:mm")

/** « 14:02 » aujourd'hui, « 2 déc. » cette année, « 2 déc. 2025 » avant. */
internal fun dateResultat(message: Message, zone: ZoneId = ZoneId.systemDefault(), aujourdhui: LocalDate = LocalDate.now(zone)): String {
    val quand = ReglesMessages.heureAffichee(message).atZone(zone)
    return when {
        quand.toLocalDate() == aujourdhui -> formatHeureResultat.format(quand)
        quand.year == aujourdhui.year -> formatJour.format(quand)
        else -> formatJourAnnee.format(quand)
    }
}

/**
 * Extrait autour du mot trouvé, mot en gras. Un long message commence un peu avant le mot,
 * pour qu'il reste visible sur deux lignes.
 */
internal fun extraitSurligne(texte: String, mots: String): AnnotatedString {
    val position = ReglesMessages.positionTrouvee(texte, mots) ?: return AnnotatedString(texte)
    val debut = if (position.first > AVANT_MOT) position.first - AVANT_MOT else 0
    val coupe = if (debut > 0) "…" else ""
    return buildAnnotatedString {
        append(coupe)
        append(texte.substring(debut, position.first))
        pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
        append(texte.substring(position.first, position.last + 1))
        pop()
        append(texte.substring(position.last + 1))
    }
}

private const val AVANT_MOT = 30
