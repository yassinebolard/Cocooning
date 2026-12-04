package fr.agdc.cocooning.feature.sos

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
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
import fr.agdc.cocooning.designsystem.components.CocoLigneInterrupteur

/**
 * Le bas de Réglages > S.O.S : contact du partenaire (« Appeler », SMS de secours), SMS direct,
 * code d'annulation et fin des alertes (cahier 6.8), alerte d'essai (EF-SOS-10), journal (EF-SOS-11) et réception des
 * alertes, qui ne se coupe qu'après un avertissement (EF-NTF-07).
 *
 * Rien ici ne montre qu'une alerte cachée par « Arrêter » est en cours : l'écran est le même
 * qu'avec ou sans alerte.
 */
@Composable
fun ReglagesSosContenu(centrale: CentraleSos, modifier: Modifier = Modifier, onJournal: (() -> Unit)? = null) {
    val context = LocalContext.current
    val etat by centrale.etat.collectAsStateWithLifecycle()
    val partenaire = centrale.prenoms.partenaire()
    var smsDirect by remember { mutableStateOf(ActionsTelephone.smsDirectPermis(context)) }
    var confirmerCoupure by remember { mutableStateOf(false) }
    var annonce by remember { mutableStateOf<String?>(null) }
    val demandeSms = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { smsDirect = it }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        // L'accès Ne pas déranger vient peut-être d'être donné : le canal d'alerte est recréé pour le passer.
        CanauxSos.verifier(context)
        smsDirect = ActionsTelephone.smsDirectPermis(context)
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.Space4)) {
        Text("Pendant une alerte", style = MaterialTheme.typography.titleMedium)
        ContactPartenaireSos(centrale)
        CocoLigneInterrupteur(
            libelle = "Envoyer le SMS de secours directement",
            detail = if (smsDirect) {
                "Le SMS part sans ouvrir l'appli SMS. Pour l'interdire, retire l'autorisation SMS dans les réglages d'Android."
            } else {
                "Sinon, l'appli SMS s'ouvre avec le message déjà écrit : il reste à toucher Envoyer."
            },
            actif = smsDirect,
            onChange = { voulu -> if (voulu && !smsDirect) demandeSms.launch(Manifest.permission.SEND_SMS) },
        )

        FinDesAlertesSos(centrale, etat.reglages, partenaire)

        Text("Essai", style = MaterialTheme.typography.titleMedium)
        Text(
            "Une alerte d'essai suit le même chemin qu'une vraie : le téléphone de $partenaire sonne, avec « TEST » bien visible. Un essai par semaine vérifie que tout marche.",
            style = MaterialTheme.typography.bodyMedium,
        )
        CocoButton(
            texte = "Envoyer une alerte d'essai",
            onClick = {
                annonce = if (centrale.essai()) null else "Une alerte est déjà en cours."
            },
            style = CocoButtonStyle.Tonal,
            enabled = !etat.emissionVisible,
            modifier = Modifier.fillMaxWidth(),
        )
        annonce?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        if (onJournal != null) {
            CocoButton(
                texte = "Journal des alertes",
                onClick = onJournal,
                style = CocoButtonStyle.Texte,
                icone = fr.agdc.cocooning.designsystem.icons.CocoIcons.Fichier,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Text("Réception", style = MaterialTheme.typography.titleMedium)
        CocoLigneInterrupteur(
            libelle = "Faire sonner les alertes de $partenaire",
            detail = if (etat.reglages.receptionActive) {
                "Son fort, même en silencieux, et alerte en plein écran."
            } else {
                "Coupé : une alerte n'arrive qu'en simple notification, sans son."
            },
            actif = etat.reglages.receptionActive,
            onChange = { voulu ->
                if (voulu) centrale.changerReglages { it.copy(receptionActive = true) } else confirmerCoupure = true
            },
        )
    }

    if (confirmerCoupure) {
        AlertDialog(
            onDismissRequest = { confirmerCoupure = false },
            title = { Text("Couper la sonnerie des S.O.S ?") },
            text = {
                Text(
                    "Si $partenaire a besoin d'aide, ton téléphone ne sonnera pas : tu ne verras l'alerte qu'en ouvrant tes notifications. $partenaire ne le saura pas.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmerCoupure = false
                    centrale.changerReglages { it.copy(receptionActive = false) }
                }) { Text("Couper quand même") }
            },
            dismissButton = { TextButton(onClick = { confirmerCoupure = false }) { Text("Garder la sonnerie") } },
        )
    }
}
