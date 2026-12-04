package fr.agdc.cocooning.feature.messages

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import fr.agdc.cocooning.core.messagerie.domaine.ContenuMessage
import fr.agdc.cocooning.core.messagerie.domaine.Message
import fr.agdc.cocooning.core.messagerie.domaine.Reaction
import fr.agdc.cocooning.core.messagerie.domaine.TypeMedia
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoIconButton
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Ce qu'on montre d'un message cité : son texte, ou le type de son média. */
internal fun resumeContenu(message: Message?): String = when (val contenu = message?.contenu) {
    null -> "Message indisponible"
    is ContenuMessage.Texte -> contenu.corps.replace('\n', ' ')
    is ContenuMessage.Media -> when (contenu.piece.type) {
        TypeMedia.Image -> "Photo"
        TypeMedia.Gif -> "GIF"
        TypeMedia.Video -> "Vidéo"
        TypeMedia.Vocal -> "Note vocale"
    }
}

/**
 * Message cité, au-dessus de la bulle qui lui répond. [cite] nul : supprimé ou pas encore
 * arrivé sur ce téléphone, on l'écrit sans pouvoir y aller.
 */
@Composable
internal fun CitationBulle(cite: Message?, auteur: String, sortant: Boolean, onToucher: () -> Unit) {
    val disponible = cite != null && cite.contenu != null && !cite.supprimePourTous
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = if (sortant) Arrangement.End else Arrangement.Start) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .widthIn(max = 280.dp)
                .then(if (disponible) Modifier.clickable(role = Role.Button, onClickLabel = "voir le message", onClick = onToucher) else Modifier)
                .clearAndSetSemantics {
                    contentDescription = if (disponible) "En réponse à $auteur : ${resumeContenu(cite)}" else "En réponse à un message indisponible"
                },
        ) {
            Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                Box(Modifier.width(3.dp).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
                Column(modifier = Modifier.padding(horizontal = Dimens.Space2, vertical = Dimens.Space1)) {
                    if (disponible) {
                        Text(auteur, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    Text(
                        if (disponible) resumeContenu(cite) else "Message indisponible",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Réactions posées sous une bulle, du côté de la bulle. Les toucher montre qui a réagi. */
@Composable
internal fun ReactionsBulle(reactions: List<Reaction>, sortant: Boolean, lecture: String, onToucher: () -> Unit) {
    if (reactions.isEmpty()) return
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = if (sortant) Arrangement.End else Arrangement.Start) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = MaterialTheme.shapes.extraLarge,
            modifier = Modifier
                .offset(y = (-6).dp)
                .heightIn(min = 28.dp)
                .clickable(role = Role.Button, onClickLabel = "voir qui a réagi", onClick = onToucher)
                .clearAndSetSemantics { contentDescription = lecture },
        ) {
            Text(
                reactions.groupBy { it.emoji }.entries.joinToString(" ") { (emoji, liste) -> if (liste.size > 1) "$emoji${liste.size}" else emoji },
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = Dimens.Space2, vertical = 2.dp),
            )
        }
    }
}

/** Bandeau au-dessus de la saisie : à quel message on répond, avec la croix pour annuler. */
@Composable
internal fun BandeauCitation(message: Message, auteur: String, onAnnuler: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = Dimens.Space4, end = Dimens.Space1, top = Dimens.Space1),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.Space2),
    ) {
        Icon(CocoIcons.Repondre, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column(modifier = Modifier.weight(1f)) {
            Text(auteur, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Text(
                resumeContenu(message),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        CocoIconButton(icone = CocoIcons.Fermer, contentDescription = "Annuler la réponse", onClick = onAnnuler)
    }
}

/** Bandeau au-dessus de la saisie pendant la modification d'un de mes messages, avec la croix pour annuler. */
@Composable
internal fun BandeauModification(message: Message, onAnnuler: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = Dimens.Space4, end = Dimens.Space1, top = Dimens.Space1),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.Space2),
    ) {
        Icon(CocoIcons.Crayon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column(modifier = Modifier.weight(1f)) {
            Text("Modifier", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Text(
                resumeContenu(message),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        CocoIconButton(icone = CocoIcons.Fermer, contentDescription = "Annuler la modification", onClick = onAnnuler)
    }
}

/**
 * Glisser une bulle vers la droite pour y répondre. Au-delà du seuil, un petit retour haptique ;
 * en relâchant, la bulle revient à sa place et la réponse est préparée.
 */
internal fun Modifier.glisserPourRepondre(actif: Boolean, onRepondre: () -> Unit): Modifier =
    if (!actif) this else composed {
        val decalage = remember { Animatable(0f) }
        val portee = rememberCoroutineScope()
        val retour = LocalHapticFeedback.current
        val seuil = with(LocalDensity.current) { SEUIL_GLISSER.toPx() }
        val etat = rememberDraggableState { delta ->
            portee.launch {
                val avant = decalage.value
                val apres = (avant + delta).coerceIn(0f, seuil * 1.3f)
                decalage.snapTo(apres)
                if (avant < seuil && apres >= seuil) retour.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }
        this
            .draggable(
                state = etat,
                orientation = Orientation.Horizontal,
                onDragStopped = {
                    if (decalage.value >= seuil) onRepondre()
                    decalage.animateTo(0f)
                },
            )
            .offset { IntOffset(decalage.value.roundToInt(), 0) }
    }

private val SEUIL_GLISSER = 64.dp
