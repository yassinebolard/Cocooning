package fr.agdc.cocooning.feature.calendrier

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import fr.agdc.cocooning.core.agenda.domaine.Occurrence
import fr.agdc.cocooning.core.agenda.ics.FichiersIcs
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoAide
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.CocoButtonStyle
import fr.agdc.cocooning.designsystem.components.CocoFilterChip
import fr.agdc.cocooning.designsystem.components.CocoIconButton
import fr.agdc.cocooning.designsystem.components.EmptyState
import fr.agdc.cocooning.designsystem.components.ErrorState
import fr.agdc.cocooning.designsystem.components.LoadingState
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.util.Locale

/** Onglet Calendrier, branché à son [CalendrierViewModel]. */
@Composable
fun CalendrierRoute(
    viewModel: CalendrierViewModel,
    onOuvrir: (String) -> Unit,
    onCreer: (LocalDate) -> Unit,
    onAgendaTelephone: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
    onImporter: (String) -> Unit = {},
    onExporter: () -> Unit = {},
) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    // Import .ics (EF-CAL-07) : le sélecteur de fichiers d'Android, rien n'est lu avant le choix.
    val choisirFichier = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { adresse ->
        adresse?.let { onImporter(it.toString()) }
    }
    // Au retour sur l'onglet, un agenda du téléphone a pu changer.
    val cycleDeVie = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(cycleDeVie) { cycleDeVie.repeatOnLifecycle(Lifecycle.State.RESUMED) { viewModel.rafraichir() } }
    EcranCalendrier(
        etat = etat,
        actions = ActionsCalendrier(
            onVue = viewModel::choisirVue,
            onJour = viewModel::choisirJour,
            onDeplacer = viewModel::deplacer,
            onAujourdhui = { viewModel.revenirAujourdhui() },
            onOuvrir = onOuvrir,
            onCreer = onCreer,
            onAgendaTelephone = onAgendaTelephone,
            onImporter = { choisirFichier.launch(FichiersIcs.TYPES_IMPORT) },
            onExporter = onExporter,
        ),
        modifier = modifier,
        margeBas = margeBas,
    )
}

data class ActionsCalendrier(
    val onVue: (VueCalendrier) -> Unit = {},
    val onJour: (LocalDate) -> Unit = {},
    val onDeplacer: (Int) -> Unit = {},
    val onAujourdhui: () -> Unit = {},
    val onOuvrir: (String) -> Unit = {},
    val onCreer: (LocalDate) -> Unit = {},
    val onAgendaTelephone: () -> Unit = {},
    val onImporter: () -> Unit = {},
    val onExporter: () -> Unit = {},
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EcranCalendrier(
    etat: CalendrierUiState,
    actions: ActionsCalendrier,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    val marges = PaddingValues(
        start = Dimens.Space5,
        end = Dimens.Space5,
        top = Dimens.Space6,
        bottom = Dimens.Space6 + margeBas.calculateBottomPadding(),
    )
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = marges,
        verticalArrangement = Arrangement.spacedBy(Dimens.Space3),
    ) {
        item {
            // À 200 %, les icônes passent sous le titre au lieu de l'écraser.
            FlowRow(
                horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Calendrier",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.semantics { heading() },
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CocoAide(titre = "Calendrier", paragraphes = AIDE_CALENDRIER)
                    CocoIconButton(icone = CocoIcons.Fichier, contentDescription = "Importer un fichier .ics", onClick = actions.onImporter)
                    CocoIconButton(icone = CocoIcons.Partager, contentDescription = "Exporter en .ics", onClick = actions.onExporter)
                    CocoIconButton(icone = CocoIcons.Reglages, contentDescription = "Agenda du téléphone", onClick = actions.onAgendaTelephone)
                }
            }
        }
        when (etat) {
            CalendrierUiState.Chargement -> item { LoadingState(lignes = 5) }
            CalendrierUiState.Erreur -> item { ErrorState(message = "Le calendrier n'a pas pu être lu.") }
            is CalendrierUiState.Pret -> contenu(etat, actions)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
private fun LazyListScope.contenu(etat: CalendrierUiState.Pret, actions: ActionsCalendrier) {
    item {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
            VueCalendrier.entries.forEach { vue ->
                CocoFilterChip(libelle = vue.libelle, choisi = etat.vue == vue, onClick = { actions.onVue(vue) })
            }
        }
    }
    if (etat.vue != VueCalendrier.Liste) {
        item { BarrePeriode(etat, actions) }
    }
    item {
        CocoButton(
            texte = "Nouvel évènement",
            onClick = { actions.onCreer(if (etat.vue == VueCalendrier.Liste) etat.aujourdhui else etat.jour) },
            icone = CocoIcons.Plus,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    when (etat.vue) {
        VueCalendrier.Mois -> {
            item { GrilleMois(etat, actions.onJour) }
            item { TitreJour(TextesCalendrier.jourRelatif(etat.jour, etat.aujourdhui)) }
            occurrencesDuJour(etat, etat.jour, actions, videVisible = true)
        }
        VueCalendrier.Semaine -> {
            val lundi = etat.jour.lundi()
            for (i in 0 until 7) {
                val jour = lundi.plusDays(i.toLong())
                item(key = "titre-$jour") { TitreJour(TextesCalendrier.jourRelatif(jour, etat.aujourdhui), aujourdhui = jour == etat.aujourdhui) }
                occurrencesDuJour(etat, jour, actions, videVisible = true)
            }
        }
        VueCalendrier.Jour -> occurrencesDuJour(etat, etat.jour, actions, videVisible = true)
        VueCalendrier.Liste -> {
            val jours = etat.occurrences.flatMap { occ ->
                generateSequence(maxOf(occ.debut.toLocalDate(), etat.aujourdhui)) { it.plusDays(1) }
                    .takeWhile { occ.touche(it) && it < etat.aujourdhui.plusDays(Position.JOURS_LISTE) }
                    .toList()
            }.distinct().sorted()
            if (jours.isEmpty()) {
                item {
                    EmptyState(
                        titre = "Rien de prévu",
                        message = "Aucun évènement dans les 60 jours.",
                        icone = CocoIcons.Agenda,
                    )
                }
            }
            for (jour in jours) {
                item(key = "titre-$jour") { TitreJour(TextesCalendrier.jourRelatif(jour, etat.aujourdhui), aujourdhui = jour == etat.aujourdhui) }
                occurrencesDuJour(etat, jour, actions, videVisible = false)
            }
        }
    }
}

private fun LazyListScope.occurrencesDuJour(etat: CalendrierUiState.Pret, jour: LocalDate, actions: ActionsCalendrier, videVisible: Boolean) {
    val liste = etat.du(jour)
    if (liste.isEmpty()) {
        if (videVisible) {
            item(key = "vide-$jour") {
                Text(
                    "Rien de prévu",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = Dimens.Space3),
                )
            }
        }
        return
    }
    items(liste, key = { "$jour-${it.cle}" }) { occ ->
        LigneOccurrence(occ, jour, etat.libelles[occ.cle], onClick = occ.idEvenement?.let { id -> { actions.onOuvrir(id) } })
    }
}

@Composable
private fun TitreJour(texte: String, aujourdhui: Boolean = false) {
    Text(
        text = texte,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = if (aujourdhui) FontWeight.Bold else null,
        color = if (aujourdhui) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
        modifier = Modifier
            .padding(top = Dimens.Space3)
            .semantics { heading() },
    )
}

@Composable
private fun BarrePeriode(etat: CalendrierUiState.Pret, actions: ActionsCalendrier) {
    val (titre, precedent, suivant) = when (etat.vue) {
        VueCalendrier.Mois -> Triple(TextesCalendrier.mois(etat.jour), "Mois précédent", "Mois suivant")
        VueCalendrier.Semaine -> Triple(TextesCalendrier.semaine(etat.jour.lundi()), "Semaine précédente", "Semaine suivante")
        else -> Triple(TextesCalendrier.jourRelatif(etat.jour, etat.aujourdhui), "Jour précédent", "Jour suivant")
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        CocoIconButton(icone = CocoIcons.Chevron, contentDescription = precedent, onClick = { actions.onDeplacer(-1) }, modifier = Modifier.rotate(180f))
        Text(
            text = titre,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        CocoIconButton(icone = CocoIcons.Chevron, contentDescription = suivant, onClick = { actions.onDeplacer(1) })
    }
    val periodeCourante = when (etat.vue) {
        VueCalendrier.Mois -> etat.jour.withDayOfMonth(1) == etat.aujourdhui.withDayOfMonth(1)
        VueCalendrier.Semaine -> etat.jour.lundi() == etat.aujourdhui.lundi()
        else -> etat.jour == etat.aujourdhui
    }
    if (!periodeCourante) {
        CocoButton(texte = "Aujourd'hui", onClick = actions.onAujourdhui, style = CocoButtonStyle.Texte)
    }
}

/** Grille du mois : 6 semaines du lundi au dimanche, une pastille par évènement (3 au plus). */
@Composable
private fun GrilleMois(etat: CalendrierUiState.Pret, onJour: (LocalDate) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val premier = etat.jour.withDayOfMonth(1).lundi()
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space1)) {
        Row(Modifier.clearAndSetSemantics { }) {
            DayOfWeek.entries.forEach { j ->
                Text(
                    text = j.getDisplayName(TextStyle.NARROW, Locale.FRENCH).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        for (semaine in 0 until 6) {
            Row {
                for (j in 0 until 7) {
                    val jour = premier.plusDays((semaine * 7 + j).toLong())
                    CaseJour(
                        jour = jour,
                        occurrences = etat.du(jour),
                        horsMois = jour.month != etat.jour.month,
                        choisi = jour == etat.jour,
                        aujourdhui = jour == etat.aujourdhui,
                        onClick = { onJour(jour) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun CaseJour(
    jour: LocalDate,
    occurrences: List<Occurrence>,
    horsMois: Boolean,
    choisi: Boolean,
    aujourdhui: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val description = buildString {
        append(TextesCalendrier.jourLong(jour))
        if (aujourdhui) append(", aujourd'hui")
        append(
            when (occurrences.size) {
                0 -> ", rien de prévu"
                1 -> ", 1 évènement"
                else -> ", ${occurrences.size} évènements"
            },
        )
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .heightIn(min = 52.dp)
            .padding(1.dp)
            .background(if (choisi) scheme.primaryContainer else Color.Transparent, RoundedCornerShape(12.dp))
            .then(if (aujourdhui && !choisi) Modifier.border(1.5.dp, scheme.primary, RoundedCornerShape(12.dp)) else Modifier)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                selected = choisi
            }
            .padding(vertical = Dimens.Space1),
    ) {
        Text(
            text = jour.dayOfMonth.toString(),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (aujourdhui) FontWeight.Bold else null,
            color = when {
                choisi -> scheme.onPrimaryContainer
                horsMois -> scheme.onSurfaceVariant.copy(alpha = 0.6f)
                else -> scheme.onSurface
            },
            modifier = Modifier.clearAndSetSemantics { },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.padding(top = 2.dp)) {
            occurrences.take(3).forEach { occ ->
                Box(
                    Modifier
                        .size(6.dp)
                        .background(Color(occ.couleur), CircleShape),
                )
            }
        }
    }
}

/** Une occurrence dans une liste : filet de couleur, horaire, titre, lieu et pour qui. */
@Composable
private fun LigneOccurrence(occ: Occurrence, jour: LocalDate, pourQui: String?, onClick: (() -> Unit)?) {
    val scheme = MaterialTheme.colorScheme
    val details = listOfNotNull(
        occ.lieu.takeIf { it.isNotBlank() },
        pourQui,
        if (occ.prive) "Privé" else null,
        occ.agendaTelephone?.let { "Téléphone : $it" },
    )
    // À l'écran, un emoji devant chaque détail ; TalkBack lit [details] en mots.
    val detailsCourts = listOfNotNull(
        occ.lieu.takeIf { it.isNotBlank() }?.let { "📍 $it" },
        pourQui?.let { "👥 $it" },
        if (occ.prive) "🔒 Privé" else null,
        occ.agendaTelephone?.let { "📱 $it" },
    )
    val horaire = TextesCalendrier.horaire(occ, jour)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .background(scheme.surfaceContainerLowest, RoundedCornerShape(14.dp))
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) {
                contentDescription = (listOf(occ.titre, horaire) + details).joinToString(", ")
            }
            .padding(Dimens.Space3),
        horizontalArrangement = Arrangement.spacedBy(Dimens.Space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(4.dp)
                .heightIn(min = 40.dp)
                .background(Color(occ.couleur), RoundedCornerShape(2.dp)),
        )
        Column(Modifier.weight(1f).clearAndSetSemantics { }) {
            Text(horaire, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            Text(occ.titre, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (detailsCourts.isNotEmpty()) {
                Text(detailsCourts.joinToString("  "), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
        }
    }
}

internal val AIDE_CALENDRIER = listOf(
    "Le calendrier est commun : un évènement ajouté ici apparaît aussi chez ta moitié.",
    "« Privé » garde un évènement sur ce téléphone seulement.",
    "Le rappel sonne seulement chez les personnes concernées.",
    "Les icônes fichier et partage importent ou exportent un agenda .ics.",
    "La roue dentée règle l'agenda du téléphone : copie de Cocooning dans ton agenda habituel, et agendas du téléphone à afficher ici. Ceux-là restent sur ce téléphone.",
)

@CocoPreviews
@Composable
private fun EcranCalendrierPreview() {
    val jour = LocalDate.of(2026, 12, 3)
    val occ = Occurrence(
        cle = "a",
        idEvenement = "a",
        titre = "Dîner chez Léa",
        lieu = "Lyon",
        debut = LocalDateTime.of(2026, 12, 3, 20, 0),
        fin = LocalDateTime.of(2026, 12, 3, 22, 30),
        journee = false,
        couleur = 0xFF7C5CC4,
        participants = listOf("*"),
    )
    CocooningTheme {
        EcranCalendrier(
            etat = CalendrierUiState.Pret(VueCalendrier.Mois, jour, jour, listOf(occ), mapOf("a" to "Nous deux")),
            actions = ActionsCalendrier(),
        )
    }
}
