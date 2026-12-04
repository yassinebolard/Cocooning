package fr.agdc.cocooning.feature.cycle

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import fr.agdc.cocooning.core.cycle.domaine.CalendrierCycle
import fr.agdc.cocooning.core.cycle.domaine.CycleSaisi
import fr.agdc.cocooning.core.cycle.domaine.Journee
import fr.agdc.cocooning.core.cycle.domaine.ParametresCycle
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoAide
import fr.agdc.cocooning.designsystem.components.CocoIconButton
import fr.agdc.cocooning.designsystem.components.ErrorState
import fr.agdc.cocooning.designsystem.components.LoadingState
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

sealed interface CalendrierCycleUi {
    data object Chargement : CalendrierCycleUi

    data class Pret(
        val aujourdhui: LocalDate,
        val mois: YearMonth,
        val marques: Map<LocalDate, CalendrierCycle.Marque>,
        val premierMois: YearMonth,
        val dernierMois: YearMonth,
    ) : CalendrierCycleUi

    data class Erreur(val message: String) : CalendrierCycleUi
}

/** Calendrier du cycle (EF-CYC-09), mois par mois. */
class CalendrierCycleViewModel(dependances: DependancesCycle) : ViewModel() {

    private val mois = MutableStateFlow<YearMonth?>(null)

    val etat: StateFlow<CalendrierCycleUi> = combine(
        dependances.jours,
        dependances.depot.historique(),
        dependances.depot.parametres(),
        combine(dependances.journal.journees(), dependances.journal.reglages(), ::Pair),
        mois,
    ) { aujourdhui, historique, parametres, (journees, reglages), choisi ->
        val courant = YearMonth.from(aujourdhui)
        val premier = historique.minOfOrNull { YearMonth.from(it.debut) }?.coerceAtMost(courant) ?: courant
        val dernier = courant.plusMonths(CalendrierCycle.MOIS_PREVUS)
        CalendrierCycleUi.Pret(
            aujourdhui = aujourdhui,
            mois = (choisi ?: courant).coerceIn(premier, dernier),
            marques = CalendrierCycle.marques(historique, parametres, journees, reglages.signesOvulation, aujourdhui),
            premierMois = premier,
            dernierMois = dernier,
        ) as CalendrierCycleUi
    }
        .catch { emit(CalendrierCycleUi.Erreur("Le calendrier n'a pas pu se charger. Réessaie dans un instant.")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CalendrierCycleUi.Chargement)

    fun changerMois(decalage: Long) {
        val pret = etat.value as? CalendrierCycleUi.Pret ?: return
        mois.value = pret.mois.plusMonths(decalage).coerceIn(pret.premierMois, pret.dernierMois)
    }

    companion object {
        fun fabrique(dependances: DependancesCycle): ViewModelProvider.Factory = viewModelFactory {
            initializer { CalendrierCycleViewModel(dependances) }
        }
    }
}

@Composable
fun CalendrierCycleRoute(
    viewModel: CalendrierCycleViewModel,
    onJour: (LocalDate) -> Unit,
    onRetour: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    EcranCalendrierCycle(etat, onMois = viewModel::changerMois, onJour = onJour, onRetour = onRetour, modifier = modifier, margeBas = margeBas)
}

private val Francais = Locale.FRENCH
private val NomMois = DateTimeFormatter.ofPattern("MMMM yyyy", Francais)
private val JourComplet = DateTimeFormatter.ofPattern("EEEE d MMMM", Francais)

@Composable
fun EcranCalendrierCycle(
    etat: CalendrierCycleUi,
    onMois: (Long) -> Unit,
    onJour: (LocalDate) -> Unit,
    onRetour: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(margeBas)
            .padding(horizontal = Dimens.Space4, vertical = Dimens.Space6),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space3),
    ) {
        EnTeteCycle(
            titre = "Calendrier",
            onRetour = onRetour,
            descriptionRetour = "Revenir à mon cycle",
            aide = { CocoAide("Calendrier", AIDE_CALENDRIER) },
        )
        when (etat) {
            CalendrierCycleUi.Chargement -> LoadingState()
            is CalendrierCycleUi.Erreur -> ErrorState(message = etat.message)
            is CalendrierCycleUi.Pret -> {
                EnTeteMois(etat, onMois)
                GrilleMois(etat, onJour)
                Legende()
            }
        }
    }
}

@Composable
private fun EnTeteMois(etat: CalendrierCycleUi.Pret, onMois: (Long) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CocoIconButton(
            icone = CocoIcons.Chevron,
            contentDescription = "Mois précédent",
            onClick = { onMois(-1) },
            enabled = etat.mois > etat.premierMois,
            modifier = Modifier.rotate(180f),
        )
        Text(
            text = NomMois.format(etat.mois).replaceFirstChar { it.titlecase(Francais) },
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
        CocoIconButton(
            icone = CocoIcons.Chevron,
            contentDescription = "Mois suivant",
            onClick = { onMois(1) },
            enabled = etat.mois < etat.dernierMois,
        )
    }
}

@Composable
private fun GrilleMois(etat: CalendrierCycleUi.Pret, onJour: (LocalDate) -> Unit) {
    val premier = etat.mois.atDay(1)
    val decalage = premier.dayOfWeek.value - DayOfWeek.MONDAY.value
    val nbJours = etat.mois.lengthOfMonth()
    val semaines = (decalage + nbJours + 6) / 7
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space1)) {
        Row(Modifier.clearAndSetSemantics { }) {
            listOf("L", "M", "M", "J", "V", "S", "D").forEach { initiale ->
                Text(
                    initiale,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        repeat(semaines) { semaine ->
            Row {
                repeat(7) { colonne ->
                    val numero = semaine * 7 + colonne - decalage + 1
                    Box(Modifier.weight(1f)) {
                        if (numero in 1..nbJours) {
                            val jour = etat.mois.atDay(numero)
                            CaseJour(jour, etat.marques[jour], etat.aujourdhui, onJour)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CaseJour(jour: LocalDate, marque: CalendrierCycle.Marque?, aujourdhui: LocalDate, onJour: (LocalDate) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val cocoon = CocooningTheme.cocoon
    val passe = !jour.isAfter(aujourdhui)
    val (fond, texte) = when {
        marque?.regles == CalendrierCycle.Regles.Saisies -> cocoon.phaseMenstruelle to cocoon.onPhase
        marque?.fertile == true -> cocoon.phaseOvulatoire to cocoon.onPhase
        else -> Color.Transparent to scheme.onSurface
    }
    val bordure = when {
        jour == aujourdhui -> BorderStroke(3.dp, scheme.onSurface)
        marque?.regles == CalendrierCycle.Regles.Prevues -> BorderStroke(2.dp, cocoon.phaseMenstruelle)
        // L'ovulation se distingue du reste de la fenêtre par un trait, pas seulement par la couleur.
        marque?.ovulation == true -> BorderStroke(2.dp, scheme.outline)
        else -> null
    }
    val description = descriptionJour(jour, marque, aujourdhui)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .then(if (passe) Modifier.clickable(role = Role.Button, onClickLabel = "Noter ce jour") { onJour(jour) } else Modifier)
            .clearAndSetSemantics { contentDescription = description },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .padding(top = 2.dp)
                .fillMaxWidth(0.86f)
                .aspectRatio(1f)
                .clip(CircleShape)
                .background(fond)
                .then(if (bordure != null) Modifier.border(bordure, CircleShape) else Modifier),
        ) {
            Text(
                text = jour.dayOfMonth.toString(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (jour == aujourdhui) FontWeight.Bold else FontWeight.Normal,
                color = texte,
            )
        }
        Box(
            Modifier
                .padding(vertical = 2.dp)
                .size(5.dp)
                .clip(CircleShape)
                .background(if (marque?.notee == true) scheme.onSurfaceVariant else Color.Transparent),
        )
    }
}

/** Ce que TalkBack lit pour un jour : « Lundi 3 novembre, règles, noté ». */
internal fun descriptionJour(jour: LocalDate, marque: CalendrierCycle.Marque?, aujourdhui: LocalDate): String = buildList {
    add(JourComplet.format(jour).replaceFirstChar { it.titlecase(Francais) })
    if (jour == aujourdhui) add("aujourd'hui")
    when (marque?.regles) {
        CalendrierCycle.Regles.Saisies -> add("règles")
        CalendrierCycle.Regles.Prevues -> add("règles prévues")
        null -> {}
    }
    if (marque?.ovulation == true) {
        add(if (marque.ovulationParSignes) "ovulation repérée par tes signes" else "ovulation estimée")
    } else if (marque?.fertile == true) {
        add("fenêtre fertile estimée")
    }
    if (marque?.notee == true) add("noté")
}.joinToString(", ")

@Composable
private fun Legende() {
    val cocoon = CocooningTheme.cocoon
    Column(
        verticalArrangement = Arrangement.spacedBy(Dimens.Space2),
        modifier = Modifier.padding(top = Dimens.Space3),
    ) {
        LigneLegende("Règles") { Modifier.background(cocoon.phaseMenstruelle) }
        LigneLegende("Règles prévues") { Modifier.border(2.dp, cocoon.phaseMenstruelle, CircleShape) }
        LigneLegende("Fenêtre fertile") { Modifier.background(cocoon.phaseOvulatoire) }
        LigneLegende("Ovulation") {
            Modifier
                .background(cocoon.phaseOvulatoire)
                .border(2.dp, MaterialTheme.colorScheme.outline, CircleShape)
        }
    }
}

@Composable
private fun LigneLegende(libelle: String, forme: @Composable () -> Modifier) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
        Box(
            Modifier
                .size(20.dp)
                .clip(CircleShape)
                .then(forme()),
        )
        Text(libelle, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.weight(1f))
    }
}

@CocoPreviews
@Composable
private fun EcranCalendrierCyclePreview() {
    val aujourdhui = LocalDate.of(2026, 11, 20)
    val historique = listOf(
        CycleSaisi(1, LocalDate.of(2026, 10, 4), LocalDate.of(2026, 10, 8)),
        CycleSaisi(2, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 5)),
    )
    val journees = listOf(Journee(LocalDate.of(2026, 11, 3), energie = 2), Journee(LocalDate.of(2026, 11, 12), energie = 4))
    CocooningTheme {
        EcranCalendrierCycle(
            etat = CalendrierCycleUi.Pret(
                aujourdhui = aujourdhui,
                mois = YearMonth.of(2026, 11),
                marques = CalendrierCycle.marques(historique, ParametresCycle(), journees, false, aujourdhui),
                premierMois = YearMonth.of(2026, 10),
                dernierMois = YearMonth.of(2027, 5),
            ),
            onMois = {},
            onJour = {},
            onRetour = {},
        )
    }
}
