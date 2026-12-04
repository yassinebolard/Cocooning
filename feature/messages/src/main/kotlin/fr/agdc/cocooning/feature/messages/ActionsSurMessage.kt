package fr.agdc.cocooning.feature.messages

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.agdc.cocooning.core.messagerie.domaine.ContenuMessage
import fr.agdc.cocooning.core.messagerie.domaine.IdMembre
import fr.agdc.cocooning.core.messagerie.domaine.Message
import fr.agdc.cocooning.core.profil.ReglagesMessagerie
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.BoutonPaletteEmojis
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.CocoButtonStyle
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import kotlinx.coroutines.withTimeoutOrNull

/** Réactions proposées d'un toucher (EF-MSG-08), les mêmes que dans Réglages > Messages. */
internal val ReactionsRapides = ReglagesMessagerie.REACTIONS

/**
 * Double tap sur un message (réaction rapide). Vu avant les enfants, comme [appuiLong] : le
 * premier toucher reste à eux (photo, lecture), le second leur est retiré pour qu'il ne compte
 * pas comme un nouveau toucher.
 *
 * Le geste survit aux recompositions : les rappels sont relus à chaque toucher, sans relancer
 * l'écoute (sinon une recomposition entre les deux touchers fait oublier le premier).
 *
 * @param onSecondAppui le second appui commence : un toucher en attente (ouvrir une photo) attend
 *   de savoir si c'est un double tap.
 */
internal fun Modifier.doubleTouche(actif: Boolean, onSecondAppui: () -> Unit = {}, onDoubleTouche: () -> Unit): Modifier =
    if (!actif) this else composed {
        val secondAppui by rememberUpdatedState(onSecondAppui)
        val doubleTouche by rememberUpdatedState(onDoubleTouche)
        pointerInput(Unit) { ecouterDoubleTouche({ secondAppui() }, { doubleTouche() }) }
    }

/** L'écoute du double tap, séparée pour être relancée le moins possible. */
private suspend fun PointerInputScope.ecouterDoubleTouche(
    onSecondAppui: () -> Unit,
    onDoubleTouche: () -> Unit,
) {
    awaitEachGesture {
        val premier = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        attendreLever(premier.id, premier.position) ?: return@awaitEachGesture
        val second = withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        } ?: return@awaitEachGesture
        if ((second.position - premier.position).getDistance() > viewConfiguration.touchSlop * ECART_DOUBLE_TOUCHE) {
            return@awaitEachGesture
        }
        onSecondAppui()
        val leve = attendreLever(second.id, second.position) ?: return@awaitEachGesture
        leve.consume()
        onDoubleTouche()
    }
}

/** Le doigt se lève vite et sans glisser : renvoie le lever, sinon nul (défilement, appui long). */
private suspend fun AwaitPointerEventScope.attendreLever(id: PointerId, depart: Offset): PointerInputChange? =
    withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
        var leve: PointerInputChange? = null
        while (true) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == id } ?: break
            if (change.isConsumed || (change.position - depart).getDistance() > viewConfiguration.touchSlop) break
            if (!change.pressed) {
                leve = change
                break
            }
        }
        leve
    }

/** Deux touchers à plus de cette distance (en multiples du seuil de glissement) ne font pas un double tap. */
private const val ECART_DOUBLE_TOUCHE = 3

/**
 * Appui long sur un message, même quand son contenu se touche (photo, vocal) : l'appui est vu
 * avant les enfants, et une fois reconnu, le relâcher ne déclenche plus leur toucher.
 */
internal fun Modifier.appuiLong(actif: Boolean = true, onAppuiLong: () -> Unit): Modifier =
    if (!actif) this else composed {
        val rappel by rememberUpdatedState(onAppuiLong)
        pointerInput(Unit) { ecouterAppuiLong { rappel() } }
    }

/** L'écoute de l'appui long, séparée comme celle du double tap. */
private suspend fun PointerInputScope.ecouterAppuiLong(onAppuiLong: () -> Unit) {
    awaitEachGesture {
        val appui = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val avantLeDelai = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            var fini = false
            while (!fini) {
                val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == appui.id }
                fini = change == null || !change.pressed || change.isConsumed ||
                    (change.position - appui.position).getDistance() > viewConfiguration.touchSlop
            }
            true
        }
        if (avantLeDelai == null) {
            onAppuiLong()
            // Le reste du geste est à nous : le contenu ne reçoit pas de toucher en relâchant.
            while (true) {
                val evenement = awaitPointerEvent(PointerEventPass.Initial)
                evenement.changes.forEach { it.consume() }
                if (evenement.changes.none { it.pressed }) break
            }
        }
    }
}

/**
 * Menu d'un message, ouvert par un appui long. Les actions absentes (nulles) ne s'affichent pas.
 *
 * @param maReaction ma réaction actuelle : la toucher à nouveau la retire.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MenuMessage(
    message: Message,
    onFermer: () -> Unit,
    onSupprimer: () -> Unit,
    onRepondre: (() -> Unit)? = null,
    onReagir: ((String?) -> Unit)? = null,
    maReaction: String? = null,
    /** Mon texte encore modifiable ; nul sinon. */
    onModifier: (() -> Unit)? = null,
    /** Le « + » après les réactions proposées : ouvre tous les emojis. */
    onPalette: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val texte = (message.contenu as? ContenuMessage.Texte)?.corps
    val visible = message.contenu != null && !message.supprimePourTous
    ModalBottomSheet(onDismissRequest = onFermer, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = Dimens.Space4),
            verticalArrangement = Arrangement.spacedBy(Dimens.Space1),
        ) {
            if (visible && onReagir != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.Space3, vertical = Dimens.Space2),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Sept ronds sur la largeur, sans déborder sur un petit écran.
                    val rond = Modifier.weight(1f, fill = false).sizeIn(maxWidth = Dimens.MinTouchTarget + 4.dp).aspectRatio(1f)
                    ReactionsRapides.forEach { emoji ->
                        val choisi = emoji == maReaction
                        Surface(
                            shape = CircleShape,
                            color = if (choisi) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = rond
                                .clickable(role = Role.Button, onClickLabel = if (choisi) "retirer" else "réagir") {
                                    onReagir(if (choisi) null else emoji)
                                    onFermer()
                                },
                        ) {
                            Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                Text(emoji, fontSize = 24.sp)
                            }
                        }
                    }
                    if (onPalette != null) {
                        BoutonPaletteEmojis(
                            onClick = {
                                onFermer()
                                onPalette()
                            },
                            emoji = maReaction?.takeIf { it !in ReactionsRapides },
                            modifier = rond,
                        )
                    }
                }
            }
            if (visible && onRepondre != null) {
                LigneMenu(CocoIcons.Repondre, "Répondre") {
                    onRepondre()
                    onFermer()
                }
            }
            if (visible && onModifier != null) {
                LigneMenu(CocoIcons.Crayon, "Modifier") {
                    onModifier()
                    onFermer()
                }
            }
            if (visible && texte != null) {
                LigneMenu(CocoIcons.Copier, "Copier") {
                    copier(context, texte)
                    onFermer()
                }
            }
            LigneMenu(CocoIcons.Corbeille, "Supprimer", danger = true) {
                onFermer()
                onSupprimer()
            }
        }
    }
}

@Composable
private fun LigneMenu(icone: ImageVector, libelle: String, danger: Boolean = false, onClick: () -> Unit) {
    val couleur = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.ComfortTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Dimens.Space5),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.Space4),
    ) {
        Icon(icone, contentDescription = null, tint = couleur)
        Text(libelle, style = MaterialTheme.typography.bodyLarge, color = couleur)
    }
}

/**
 * Supprimer un message (EF-MSG-09). « Pour nous deux » seulement sur mes messages encore là ;
 * un message déjà supprimé pour les deux se retire seulement de mon téléphone.
 */
@Composable
internal fun ConfirmationSuppression(
    message: Message,
    moi: IdMembre?,
    onPourMoi: () -> Unit,
    onPourTous: () -> Unit,
    onAnnuler: () -> Unit,
) {
    val pourTous = message.sortant && !message.supprimePourTous && (moi == null || message.auteur == moi)
    AlertDialog(
        onDismissRequest = onAnnuler,
        title = { Text("Supprimer ?") },
        text = if (pourTous) null else ({ Text("Seulement sur ce téléphone.") }),
        confirmButton = {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(Dimens.Space1)) {
                if (pourTous) {
                    CocoButton(texte = "Pour nous deux", onClick = onPourTous, style = CocoButtonStyle.Destructif, compact = true)
                }
                CocoButton(
                    texte = "Pour moi",
                    onClick = onPourMoi,
                    style = if (pourTous) CocoButtonStyle.Tonal else CocoButtonStyle.Destructif,
                    compact = true,
                    modifier = Modifier.semantics { contentDescription = "Supprimer pour moi" },
                )
                CocoButton(texte = "Annuler", onClick = onAnnuler, style = CocoButtonStyle.Texte, compact = true)
            }
        },
    )
}

/** Copie un texte en le marquant sensible : Android ne l'affiche pas dans l'aperçu du presse-papiers. */
private fun copier(context: Context, texte: String) {
    val presse = context.getSystemService(ClipboardManager::class.java) ?: return
    val clip = ClipData.newPlainText("Message", texte)
    if (Build.VERSION.SDK_INT >= 33) {
        clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
    }
    presse.setPrimaryClip(clip)
}
