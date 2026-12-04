package fr.agdc.cocooning.feature.calendrier

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.agdc.cocooning.core.agenda.domaine.Evenement
import fr.agdc.cocooning.core.agenda.ics.FichiersIcs
import fr.agdc.cocooning.core.agenda.ics.GenerateurIcs
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoAide
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.CocoButtonStyle
import fr.agdc.cocooning.designsystem.components.CocoFilterChip
import fr.agdc.cocooning.designsystem.components.CocoIconButton
import fr.agdc.cocooning.designsystem.components.CocoLigneInterrupteur
import fr.agdc.cocooning.designsystem.components.ErrorState
import fr.agdc.cocooning.designsystem.components.LoadingState
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

/** En-tête commun : fermer, titre, aide. */
@Composable
private fun EnTeteIcs(titre: String, aide: List<String>, onRetour: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
        CocoIconButton(icone = CocoIcons.Fermer, contentDescription = "Retour au calendrier", onClick = onRetour)
        Text(
            text = titre,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
        CocoAide(titre = titre, paragraphes = aide)
    }
}

/** Une ligne cochable, lue par TalkBack comme une case : titre, quand, et une remarque éventuelle. */
@Composable
private fun LigneCochable(titre: String, quand: String, coche: Boolean, onBascule: () -> Unit, remarque: String? = null, actif: Boolean = true) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = coche, enabled = actif, role = Role.Checkbox, onValueChange = { onBascule() }),
    ) {
        Checkbox(checked = coche, onCheckedChange = null, enabled = actif)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = Dimens.Space3, top = Dimens.Space2, bottom = Dimens.Space2),
        ) {
            Text(titre, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground)
            Text(quand, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            remarque?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary) }
        }
    }
}

/** Export .ics (EF-CAL-07) : partager le fichier, ou l'enregistrer où l'on veut. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExportIcsRoute(
    viewModel: ExportIcsViewModel,
    zone: ZoneId,
    onRetour: () -> Unit,
    onAnnoncer: (String) -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val portee = rememberCoroutineScope()
    val enregistrer = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(GenerateurIcs.TYPE_MIME)) { adresse ->
        val texte = viewModel.texte()
        if (adresse == null || texte == null) return@rememberLauncherForActivityResult
        portee.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(adresse, "wt")!!.use { it.write(texte.toByteArray(Charsets.UTF_8)) } }.isSuccess
            }
            onAnnoncer(if (ok) "Fichier enregistré." else "Enregistrement impossible.")
        }
    }
    val partager: () -> Unit = {
        viewModel.texte()?.let { texte ->
            portee.launch {
                val fichier = withContext(Dispatchers.IO) {
                    FichiersIcs.ecrire(FichiersIcs.dossier(context), GenerateurIcs.nomFichier(LocalDate.now()), texte)
                }
                try {
                    context.startActivity(FichiersIcs.intentionPartage(context, fichier))
                } catch (_: ActivityNotFoundException) {
                    onAnnoncer("Aucune appli pour partager.")
                }
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = Dimens.Space5,
            end = Dimens.Space5,
            top = Dimens.Space6,
            bottom = Dimens.Space6 + margeBas.calculateBottomPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space2),
    ) {
        item { EnTeteIcs("Exporter", AIDE_EXPORT_ICS, onRetour) }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.Space2), verticalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
                PeriodeExport.entries.forEach { p ->
                    CocoFilterChip(libelle = p.libelle, choisi = etat.periode == p, onClick = { viewModel.periode(p) })
                }
            }
        }
        if (etat.cycleDisponible) {
            item {
                // Jamais coché d'office : les dates du cycle ne quittent Cocooning que sur ce choix.
                CocoLigneInterrupteur(libelle = "Ajouter « Cycle »", detail = "Règles prévues", actif = etat.avecCycle, onChange = viewModel::cycle)
            }
        }
        if (!etat.charge) {
            item { LoadingState(lignes = 3) }
        } else if (etat.evenements.isEmpty()) {
            item { Text("Aucun évènement", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            item {
                val tous = etat.exclus.isEmpty()
                LigneCochable(titre = "Tout", quand = "${etat.choisis.size} sur ${etat.evenements.size}", coche = tous, onBascule = { viewModel.tout(!tous) })
            }
            items(etat.evenements, key = Evenement::id) { e ->
                LigneCochable(
                    titre = e.titre,
                    quand = TextesCalendrier.quand(e.horaire, zone),
                    coche = e.id !in etat.exclus,
                    onBascule = { viewModel.basculer(e.id) },
                    remarque = if (e.prive) "Privé" else null,
                )
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space2), modifier = Modifier.padding(top = Dimens.Space4)) {
                CocoButton(texte = "Partager", icone = CocoIcons.Partager, onClick = partager, enabled = !etat.vide, modifier = Modifier.fillMaxWidth())
                CocoButton(
                    texte = "Enregistrer",
                    icone = CocoIcons.Enregistrer,
                    style = CocoButtonStyle.Tonal,
                    enabled = !etat.vide,
                    onClick = { enregistrer.launch(GenerateurIcs.nomFichier(LocalDate.now())) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** Aperçu d'un fichier .ics et choix de ce qui entre dans le calendrier (EF-CAL-07). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImportIcsRoute(
    viewModel: ImportIcsViewModel,
    zone: ZoneId,
    onRetour: () -> Unit,
    onAnnoncer: (String) -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = Dimens.Space5,
            end = Dimens.Space5,
            top = Dimens.Space6,
            bottom = Dimens.Space6 + margeBas.calculateBottomPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space2),
    ) {
        item { EnTeteIcs("Importer", AIDE_IMPORT_ICS, onRetour) }
        when (val e = etat) {
            ImportIcsUiState.Chargement -> item { LoadingState(lignes = 4) }
            is ImportIcsUiState.Erreur -> item { ErrorState(message = e.message, libelleAction = "Retour", onAction = onRetour) }
            is ImportIcsUiState.Pret -> {
                item {
                    Text(
                        "Où ?",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.semantics { heading() },
                    )
                }
                item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.Space2), verticalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
                        CocoFilterChip(libelle = "Nous deux", choisi = !e.prive, onClick = { viewModel.prive(false) })
                        CocoFilterChip(libelle = "Privé", choisi = e.prive, onClick = { viewModel.prive(true) })
                    }
                }
                if (e.ignores > 0) {
                    item {
                        Text(
                            if (e.ignores == 1) "1 élément ignoré" else "${e.ignores} éléments ignorés",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(e.lignes, key = { it.evenement.id }) { ligne ->
                    val b = ligne.evenement.brouillon
                    LigneCochable(
                        titre = b.titre,
                        quand = TextesCalendrier.quand(b.horaire, zone),
                        coche = ligne.choisi || ligne.dejaLa,
                        actif = !ligne.dejaLa,
                        onBascule = { viewModel.basculer(ligne.evenement.id) },
                        remarque = if (ligne.dejaLa) "Déjà là" else ligne.evenement.avertissements.joinToString(" · ") { it.libelle }.ifEmpty { null },
                    )
                }
                item {
                    CocoButton(
                        texte = if (e.aAjouter > 0) "Ajouter (${e.aAjouter})" else "Ajouter",
                        icone = CocoIcons.Plus,
                        enabled = e.aAjouter > 0,
                        chargement = e.enCours,
                        onClick = {
                            viewModel.importer { message ->
                                onAnnoncer(message)
                                onRetour()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = Dimens.Space4),
                    )
                }
            }
        }
    }
}

internal val AIDE_EXPORT_ICS = listOf(
    "Crée un fichier .ics, lisible par Google Agenda, Outlook ou l'agenda de ton téléphone.",
    "Le fichier part seulement vers l'appli ou l'endroit que tu choisis.",
    "« Cycle » n'y est jamais sans ton accord, à chaque export.",
)

internal val AIDE_IMPORT_ICS = listOf(
    "Ajoute les évènements d'un fichier .ics au calendrier.",
    "« Nous deux » : ta moitié les voit aussi. « Privé » : ce téléphone seulement.",
    "Un évènement déjà importé n'est jamais ajouté deux fois.",
)
