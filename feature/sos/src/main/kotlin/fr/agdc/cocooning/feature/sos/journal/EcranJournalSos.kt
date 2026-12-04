package fr.agdc.cocooning.feature.sos.journal

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CarteAlerteSos
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.CocoButtonStyle
import fr.agdc.cocooning.designsystem.components.CocoIconButton
import fr.agdc.cocooning.designsystem.components.PositionAlerte
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import fr.agdc.cocooning.feature.sos.CentraleSos
import fr.agdc.cocooning.feature.sos.domaine.EntreeJournalSos
import fr.agdc.cocooning.feature.sos.domaine.TextesJournalSos
import kotlinx.serialization.Serializable
import java.time.ZoneId

/** Journal des alertes S.O.S (EF-SOS-11), ouvert depuis Réglages > S.O.S. */
@Serializable
data object JournalSosCle : NavKey

/**
 * Les alertes envoyées et reçues sur ce téléphone, des plus récentes aux plus anciennes ; en
 * toucher une montre ses étapes et son trajet. Tout reste sur ce téléphone.
 */
@Composable
fun JournalSosRoute(
    centrale: CentraleSos,
    onRetour: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    val journal by centrale.journal.collectAsStateWithLifecycle()
    val zone = remember { ZoneId.systemDefault() }
    val partenaire = centrale.prenoms.partenaire()
    var ouverte by rememberSaveable { mutableStateOf<String?>(null) }
    var toutEffacer by remember { mutableStateOf(false) }
    val maintenant = System.currentTimeMillis()
    val detail = journal.entrees.firstOrNull { it.id == ouverte }

    BackHandler(enabled = detail != null) { ouverte = null }

    if (detail != null) {
        DetailAlerte(
            entree = detail,
            auteur = auteur(centrale, detail, partenaire),
            partenaire = partenaire,
            zone = zone,
            effacable = detail.terminee(maintenant),
            onRetour = { ouverte = null },
            onEffacer = {
                centrale.effacerDuJournal(detail.id)
                ouverte = null
            },
            modifier = modifier.padding(margeBas),
        )
        return
    }

    Column(modifier = modifier.fillMaxSize().padding(margeBas)) {
        EnTete("Journal S.O.S", "Retour aux réglages", onRetour, Modifier.padding(start = Dimens.Space5, end = Dimens.Space5, top = Dimens.Space6))
        if (journal.entrees.isEmpty()) {
            Text(
                "Aucune alerte",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(Dimens.Space5),
            )
            return@Column
        }
        LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(vertical = Dimens.Space3)) {
            items(journal.entrees, key = { it.id }) { entree ->
                LigneAlerte(entree, auteur(centrale, entree, partenaire), zone, maintenant) { ouverte = entree.id }
                HorizontalDivider(thickness = Dimens.Filet, modifier = Modifier.padding(horizontal = Dimens.Space5))
            }
            if (journal.entrees.any { it.terminee(maintenant) }) {
                item {
                    CocoButton(
                        texte = "Tout effacer",
                        icone = CocoIcons.Effacer,
                        style = CocoButtonStyle.Texte,
                        onClick = { toutEffacer = true },
                        modifier = Modifier.fillMaxWidth().padding(Dimens.Space5),
                    )
                }
            }
        }
    }

    if (toutEffacer) {
        AlertDialog(
            onDismissRequest = { toutEffacer = false },
            title = { Text("Tout effacer ?") },
            text = { Text("Seulement sur ce téléphone.") },
            confirmButton = {
                TextButton(onClick = {
                    toutEffacer = false
                    centrale.effacerDuJournal(null)
                }) { Text("Effacer") }
            },
            dismissButton = { TextButton(onClick = { toutEffacer = false }) { Text("Annuler") } },
        )
    }
}

private fun auteur(centrale: CentraleSos, entree: EntreeJournalSos, partenaire: String): String =
    entree.auteur?.let { centrale.prenoms.de(it) } ?: partenaire

@Composable
private fun EnTete(titre: String, retour: String, onRetour: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.Space2),
    ) {
        CocoIconButton(icone = CocoIcons.Fermer, contentDescription = retour, onClick = onRetour)
        Text(
            titre,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
    }
}

@Composable
private fun LigneAlerte(entree: EntreeJournalSos, auteur: String, zone: ZoneId, maintenant: Long, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.ComfortTarget)
            .clickable(role = Role.Button, onClickLabel = "voir", onClick = onClick)
            .padding(horizontal = Dimens.Space5, vertical = Dimens.Space3),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.Space3),
    ) {
        Icon(
            CocoIcons.Alerte,
            contentDescription = null,
            tint = if (entree.test) MaterialTheme.colorScheme.onSurfaceVariant else CocooningTheme.cocoon.sos,
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.Space2), verticalAlignment = Alignment.CenterVertically) {
                Text(TextesJournalSos.titre(entree, auteur), style = MaterialTheme.typography.titleMedium)
                if (entree.test) BadgeTest()
            }
            Text(
                TextesJournalSos.date(entree.declencheeLe, zone),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            when {
                !entree.terminee(maintenant) -> "En cours"
                else -> entree.dureeMs?.let(TextesJournalSos::duree).orEmpty()
            },
            style = MaterialTheme.typography.labelLarge,
            color = if (entree.terminee(maintenant)) MaterialTheme.colorScheme.onSurfaceVariant else CocooningTheme.cocoon.sos,
        )
        Icon(CocoIcons.Chevron, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun BadgeTest() {
    Surface(shape = RoundedCornerShape(4.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
        Text(
            "TEST",
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun DetailAlerte(
    entree: EntreeJournalSos,
    auteur: String,
    partenaire: String,
    zone: ZoneId,
    effacable: Boolean,
    onRetour: () -> Unit,
    onEffacer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirmer by remember { mutableStateOf(false) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Dimens.Space5, vertical = Dimens.Space6),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space4),
    ) {
        EnTete(TextesJournalSos.titre(entree, auteur), "Retour au journal", onRetour)
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.Space2), verticalAlignment = Alignment.CenterVertically) {
            Text(TextesJournalSos.date(entree.declencheeLe, zone), style = MaterialTheme.typography.bodyLarge)
            if (entree.test) BadgeTest()
            entree.dureeMs?.let {
                Text("· ${TextesJournalSos.duree(it)}", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        val dernier = entree.positions.lastOrNull()
        if (dernier != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .clipToBounds(),
            ) {
                CarteAlerteSos(
                    position = PositionAlerte(dernier.latitude, dernier.longitude, null, dernier.precision.toInt(), 0),
                    prenom = if (entree.emise) "toi" else auteur,
                    trace = entree.positions.map { it.latitude to it.longitude },
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
            TextesJournalSos.etapes(entree, partenaire).forEach { etape ->
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.Space4)) {
                    Text(
                        TextesJournalSos.heure(etape.ms, zone),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(etape.libelle, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }

        if (effacable) {
            CocoButton(
                texte = "Effacer",
                icone = CocoIcons.Effacer,
                style = CocoButtonStyle.Texte,
                onClick = { confirmer = true },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (confirmer) {
        AlertDialog(
            onDismissRequest = { confirmer = false },
            title = { Text("Effacer cette alerte ?") },
            text = { Text("Seulement sur ce téléphone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmer = false
                    onEffacer()
                }) { Text("Effacer") }
            },
            dismissButton = { TextButton(onClick = { confirmer = false }) { Text("Annuler") } },
        )
    }
}
