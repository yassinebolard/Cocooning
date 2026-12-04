package fr.agdc.cocooning.feature.calendrier

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoAide
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.CocoButtonStyle
import fr.agdc.cocooning.designsystem.components.CocoIconButton
import fr.agdc.cocooning.designsystem.components.CocoLigneInterrupteur
import fr.agdc.cocooning.designsystem.icons.CocoIcons

private val PERMISSIONS_AGENDA = arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)

/**
 * Agenda du téléphone (EF-CAL-03 et 04). L'autorisation d'Android est demandée au moment où
 * l'utilisateur active la copie ou veut choisir des agendas, jamais avant.
 */
@Composable
fun AgendaTelephoneRoute(
    viewModel: AgendaTelephoneViewModel,
    onRetour: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Ce que l'utilisateur voulait faire avant la demande : on le fait si elle est acceptée.
    var copieDemandee by rememberSaveable { mutableStateOf(false) }
    var refusee by rememberSaveable { mutableStateOf(false) }
    val demande = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { resultat ->
        val accordee = resultat.values.all { it }
        refusee = !accordee
        if (accordee && copieDemandee) viewModel.copie(true)
        copieDemandee = false
        viewModel.relire()
    }
    val cycleDeVie = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(cycleDeVie) { cycleDeVie.repeatOnLifecycle(Lifecycle.State.RESUMED) { viewModel.relire() } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(margeBas)
            .padding(horizontal = Dimens.Space5, vertical = Dimens.Space6),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space4),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
            CocoIconButton(icone = CocoIcons.Fermer, contentDescription = "Retour au calendrier", onClick = onRetour)
            Text(
                text = "Agenda du téléphone",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            CocoAide(titre = "Agenda du téléphone", paragraphes = AIDE_AGENDA_TELEPHONE)
        }

        CocoLigneInterrupteur(
            libelle = "Copie dans l'agenda",
            actif = etat.reglages.copieTelephone && etat.ecriture,
            detail = "Agenda « Cocooning » du téléphone",
            onChange = { active ->
                if (active && !etat.ecriture) {
                    copieDemandee = true
                    demande.launch(PERMISSIONS_AGENDA)
                } else {
                    viewModel.copie(active)
                }
            },
        )

        if (etat.cycleDisponible) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CocoLigneInterrupteur(
                    libelle = "Mes règles prévues",
                    actif = etat.reglages.reglesCycle,
                    detail = "Ce téléphone seulement",
                    onChange = viewModel::reglesCycle,
                    modifier = Modifier.weight(1f),
                )
                CocoAide(titre = "Mes règles prévues", paragraphes = AIDE_REGLES_CYCLE)
            }
        }

        Text(
            "Afficher ici",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier
                .padding(top = Dimens.Space3)
                .semantics { heading() },
        )
        if (!etat.autorise) {
            Text("Accès à l'agenda nécessaire", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            CocoButton(
                texte = "Autoriser l'accès",
                onClick = { demande.launch(PERMISSIONS_AGENDA) },
                icone = CocoIcons.Agenda,
                modifier = Modifier.fillMaxWidth(),
            )
            if (refusee) {
                // Après deux refus, Android ne repose plus la question : seuls ses réglages le permettent.
                CocoButton(
                    texte = "Ouvrir les réglages",
                    style = CocoButtonStyle.Texte,
                    onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else if (etat.agendas.isEmpty()) {
            Text("Aucun autre agenda", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space1)) {
                etat.agendas.forEach { agenda ->
                    CocoLigneInterrupteur(
                        libelle = agenda.nom.ifBlank { "Sans nom" },
                        detail = agenda.compte.takeIf { it.isNotBlank() && it != agenda.nom },
                        actif = agenda.id in etat.reglages.agendasImportes,
                        onChange = { viewModel.importer(agenda.id, it) },
                    )
                }
            }
        }
    }
}

internal val AIDE_REGLES_CYCLE = listOf(
    "Tes trois prochaines règles prévues s'affichent dans le calendrier sous le nom discret « Cycle ».",
    "Elles restent sur ce téléphone : ta moitié ne les voit pas ici, et elles ne partent jamais sur Internet.",
    "Si la copie dans l'agenda est active, elles vont aussi dans l'agenda « Cocooning » du téléphone, qui reste local.",
)

internal val AIDE_AGENDA_TELEPHONE = listOf(
    "« Copie dans l'agenda » recopie le calendrier commun dans un agenda « Cocooning » de ton téléphone. Tu le vois dans ton appli d'agenda habituelle, sans qu'il parte chez Google.",
    "On modifie un évènement dans Cocooning ; la copie suit toute seule.",
    "« Afficher ici » montre dans Cocooning les agendas de ton téléphone que tu choisis. Ils restent sur ce téléphone : ta moitié ne les voit pas.",
    "Android demande ton accord pour l'agenda la première fois.",
)
