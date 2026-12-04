package fr.agdc.cocooning.feature.sos

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.CocoButtonStyle
import fr.agdc.cocooning.designsystem.components.CocoCard
import fr.agdc.cocooning.designsystem.icons.CocoIcons

/**
 * Le contact du partenaire pour « Appeler » et le SMS de secours (EF-SOS-06 et 08), choisi dans le
 * carnet d'Android. Avec la permission des contacts, le numéro suit les changements de sa fiche ;
 * sans elle, le numéro du moment est gardé tel quel. Dans Réglages > S.O.S et dans l'étape S.O.S
 * de la configuration guidée.
 */
@Composable
fun ContactPartenaireSos(centrale: CentraleSos, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val etat by centrale.etat.collectAsStateWithLifecycle()
    val reglages = etat.reglages
    val partenaire = centrale.prenoms.partenaire()
    var lecture by remember { mutableStateOf(ContactsSos.lecturePermise(context)) }
    var annonce by remember { mutableStateOf<String?>(null) }

    val choix = rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val lu = ContactsSos.depuisChoix(context.contentResolver, uri)
        annonce = when {
            lu == null -> "Ce contact n'a pas pu être lu."
            lu.numero.isNullOrBlank() -> "Ce contact n'a pas de numéro de téléphone."
            else -> null
        }
        if (lu != null) centrale.choisirContact(lu)
    }
    // La permission d'abord, puis le sélecteur, qu'elle soit accordée ou non.
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { accordee ->
        lecture = accordee
        if (reglages.contactCle == null || !accordee) choix.launch(null) else centrale.actualiserContact()
    }
    val choisir = { if (lecture) choix.launch(null) else permission.launch(Manifest.permission.READ_CONTACTS) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        lecture = ContactsSos.lecturePermise(context)
        centrale.actualiserContact()
    }

    CocoCard(modifier = modifier, titre = "Contact de $partenaire", icone = CocoIcons.Telephone) {
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
            if (reglages.contactCle == null) {
                Text(
                    "Choisis $partenaire dans tes contacts : son numéro sert à « Appeler » et au SMS de secours pendant une alerte. Il reste sur ce téléphone.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                CocoButton(
                    texte = "Choisir dans mes contacts",
                    onClick = choisir,
                    style = CocoButtonStyle.Tonal,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Text(reglages.contactNom.orEmpty().ifBlank { "Contact choisi" }, style = MaterialTheme.typography.titleMedium)
                Text(
                    reglages.numeroPartenaire.ifBlank { "Pas de numéro dans cette fiche." },
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    if (lecture) {
                        "Le numéro suit les changements de la fiche contact."
                    } else {
                        "Sans accès aux contacts, ce numéro ne suivra pas les changements de la fiche."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!lecture) {
                    CocoButton(
                        texte = "Autoriser l'accès aux contacts",
                        onClick = { permission.launch(Manifest.permission.READ_CONTACTS) },
                        style = CocoButtonStyle.Tonal,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                CocoButton(
                    texte = "Choisir un autre contact",
                    onClick = choisir,
                    style = CocoButtonStyle.Contour,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(onClick = {
                    annonce = null
                    centrale.oublierContact()
                }) { Text("Retirer ce contact") }
            }
            annonce?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}
