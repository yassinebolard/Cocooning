package fr.agdc.cocooning.feature.messages

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.agdc.cocooning.core.messagerie.domaine.IdMembre
import fr.agdc.cocooning.core.messagerie.domaine.Message
import fr.agdc.cocooning.core.messagerie.domaine.Reaction
import fr.agdc.cocooning.core.profil.CouleurProfil
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoAvatar

/**
 * Comment montrer un membre à côté de sa réaction : prénom, couleur choisie et photo.
 *
 * @param couleur couleur du profil (ARGB).
 */
data class ApparenceMembre(val prenom: String, val couleur: Long, val photo: ImageBitmap? = null)

/** Une ligne de la feuille : qui, et quelle réaction ; la mienne d'abord. */
internal data class AuteurReaction(val reaction: Reaction, val nom: String, val apparence: ApparenceMembre?, val moi: Boolean)

/** Les réactions d'un message, avec le nom de chacun : « Toi » pour les miennes. */
internal fun auteursReactions(
    reactions: List<Reaction>,
    moi: IdMembre?,
    membres: Map<String, ApparenceMembre>,
    prenomPartenaire: String,
): List<AuteurReaction> = reactions.map { r ->
    val estMoi = r.membre == moi
    val apparence = membres[r.membre.valeur]
    AuteurReaction(r, if (estMoi) "Toi" else apparence?.prenom ?: prenomPartenaire, apparence, estMoi)
}.sortedByDescending { it.moi }

/**
 * Qui a réagi à un message : ouverte en touchant les réactions sous la bulle. Toucher sa propre
 * ligne retire sa réaction.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FeuilleReactions(
    message: Message,
    moi: IdMembre?,
    membres: Map<String, ApparenceMembre>,
    prenomPartenaire: String,
    onRetirer: () -> Unit,
    onFermer: () -> Unit,
) {
    val lignes = auteursReactions(message.reactions, moi, membres, prenomPartenaire)
    ModalBottomSheet(onDismissRequest = onFermer, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = Dimens.Space4)) {
            Text(
                "Réactions",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = Dimens.Space5, vertical = Dimens.Space2).semantics { heading() },
            )
            lignes.forEach { ligne ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = Dimens.ComfortTarget)
                        .then(
                            if (ligne.moi) {
                                Modifier.clickable(role = Role.Button, onClickLabel = "retirer") {
                                    onRetirer()
                                    onFermer()
                                }
                            } else {
                                Modifier
                            },
                        )
                        .padding(horizontal = Dimens.Space5, vertical = Dimens.Space1)
                        .clearAndSetSemantics { contentDescription = "${ligne.reaction.emoji} de ${ligne.nom}" },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.Space3),
                ) {
                    CocoAvatar(
                        initiale = ligne.nom.take(1).uppercase(),
                        couleur = Color(ligne.apparence?.couleur ?: COULEUR_PAR_DEFAUT),
                        photo = ligne.apparence?.photo,
                        taille = 40.dp,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(ligne.nom, style = MaterialTheme.typography.bodyLarge)
                        if (ligne.moi) {
                            Text("Toucher pour retirer", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Text(ligne.reaction.emoji, fontSize = 26.sp)
                }
            }
        }
    }
}

/** La couleur des profils qui n'en ont pas choisi. */
private val COULEUR_PAR_DEFAUT = CouleurProfil.Lavande.argb

/**
 * Apparence du partenaire pour l'en-tête de la conversation : le premier membre qui n'est pas moi.
 * Nulle tant que son profil ou mon identifiant n'est pas connu : l'initiale sur la couleur par
 * défaut prend le relais.
 */
internal fun apparencePartenaire(membres: Map<String, ApparenceMembre>, moi: IdMembre?): ApparenceMembre? =
    moi?.let { m -> membres.entries.firstOrNull { (id, _) -> id != m.valeur }?.value }
