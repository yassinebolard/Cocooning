package fr.agdc.cocooning.feature.cycle

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import fr.agdc.cocooning.core.cycle.domaine.CycleSaisi
import fr.agdc.cocooning.core.cycle.domaine.DureeCycleGraphique
import fr.agdc.cocooning.core.cycle.domaine.Evolution
import fr.agdc.cocooning.core.cycle.domaine.EvolutionCycle
import fr.agdc.cocooning.core.cycle.domaine.Humeur
import fr.agdc.cocooning.core.cycle.domaine.Journee
import fr.agdc.cocooning.core.cycle.domaine.PeriodeGraphique
import fr.agdc.cocooning.core.cycle.domaine.SerieJours
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoAide
import fr.agdc.cocooning.designsystem.components.CocoCard
import fr.agdc.cocooning.designsystem.components.CocoFilterChip
import fr.agdc.cocooning.designsystem.components.ErrorState
import fr.agdc.cocooning.designsystem.components.LoadingState
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

sealed interface GraphiquesCycleUi {
    data object Chargement : GraphiquesCycleUi

    data class Pret(val evolution: EvolutionCycle) : GraphiquesCycleUi

    data class Erreur(val message: String) : GraphiquesCycleUi
}

/** Graphiques du cycle (EF-CYC-10), calculés sur ce téléphone seulement. */
class GraphiquesCycleViewModel(dependances: DependancesCycle) : ViewModel() {

    private val periode = MutableStateFlow(PeriodeGraphique.TroisMois)

    val etat: StateFlow<GraphiquesCycleUi> = combine(
        dependances.jours,
        dependances.depot.historique(),
        dependances.depot.parametres(),
        dependances.journal.journees(),
        periode,
    ) { aujourdhui, historique, parametres, journees, choisie ->
        GraphiquesCycleUi.Pret(
            Evolution.calculer(historique, journees, choisie, aujourdhui, parametres.dureeRegles),
        ) as GraphiquesCycleUi
    }
        .catch { emit(GraphiquesCycleUi.Erreur("Les graphiques n'ont pas pu se charger. Réessaie dans un instant.")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GraphiquesCycleUi.Chargement)

    fun choisirPeriode(choisie: PeriodeGraphique) {
        periode.value = choisie
    }

    companion object {
        fun fabrique(dependances: DependancesCycle): ViewModelProvider.Factory = viewModelFactory {
            initializer { GraphiquesCycleViewModel(dependances) }
        }
    }
}

@Composable
fun GraphiquesCycleRoute(
    viewModel: GraphiquesCycleViewModel,
    onRetour: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    EcranGraphiquesCycle(etat, onPeriode = viewModel::choisirPeriode, onRetour = onRetour, modifier = modifier, margeBas = margeBas)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EcranGraphiquesCycle(
    etat: GraphiquesCycleUi,
    onPeriode: (PeriodeGraphique) -> Unit,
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
            titre = "Graphiques",
            onRetour = onRetour,
            descriptionRetour = "Revenir à mon cycle",
            aide = { CocoAide("Graphiques", AIDE_GRAPHIQUES) },
        )
        when (etat) {
            GraphiquesCycleUi.Chargement -> LoadingState()
            is GraphiquesCycleUi.Erreur -> ErrorState(message = etat.message)
            is GraphiquesCycleUi.Pret -> {
                val e = etat.evolution
                CarteDurees(e)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
                    PeriodeGraphique.entries.forEach { p ->
                        CocoFilterChip(libelle = libellePeriode(p), choisi = p == e.periode, onClick = { onPeriode(p) })
                    }
                }
                LegendeRegles()
                CarteSerie("Humeur", CocoIcons.VisageBien, e.humeur, e, MaterialTheme.colorScheme.primary)
                CarteSerie("Énergie", CocoIcons.Eclair, e.energie, e, CocooningTheme.cocoon.succes)
                CarteSerie("Douleur", CocoIcons.Douleur, e.douleur, e, CocooningTheme.cocoon.vigilance)
            }
        }
    }
}

@Composable
private fun CarteDurees(e: EvolutionCycle) {
    CocoCard(titre = "Durée des cycles", icone = CocoIcons.Cycle, modifier = Modifier.fillMaxWidth()) {
        if (e.durees.isEmpty()) {
            TexteSecondaire("Pas encore de cycle complet")
        } else {
            e.moyenneDuree?.let { TexteSecondaire("Moyenne : ${nombre(it)} j") }
            GraphiqueDurees(e.durees, e.moyenneDuree, descriptionDurees(e.durees, e.moyenneDuree))
        }
    }
}

@Composable
private fun CarteSerie(titre: String, icone: ImageVector, serie: SerieJours, e: EvolutionCycle, couleur: Color) {
    CocoCard(titre = titre, icone = icone, modifier = Modifier.fillMaxWidth()) {
        if (serie.vide) {
            TexteSecondaire("Rien de noté")
        } else {
            TexteSecondaire("Moyenne : ${nombre(serie.moyenne!!)} / ${serie.echelle.last}")
            GraphiqueJours(serie, e, couleur, descriptionSerie(titre, serie, e))
        }
    }
}

@Composable
private fun TexteSecondaire(texte: String) {
    Text(texte, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun LegendeRegles() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.Space2),
        modifier = Modifier.clearAndSetSemantics { },
    ) {
        Box(
            Modifier
                .size(16.dp)
                .background(CocooningTheme.cocoon.phaseMenstruelle.copy(alpha = ALPHA_REGLES), RoundedCornerShape(4.dp))
                .border(1.dp, CocooningTheme.cocoon.phaseMenstruelle, RoundedCornerShape(4.dp)),
        )
        Text("Règles", style = MaterialTheme.typography.bodyMedium)
    }
}

private const val ALPHA_REGLES = 0.45f

/** Plus haut quand la police est agrandie, pour que les étiquettes ne mangent pas la courbe. */
@Composable
private fun hauteurGraphique() = 150.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.6f)

/** Humeur, énergie ou douleur au jour le jour, sur fond des jours de règles. */
@Composable
private fun GraphiqueJours(serie: SerieJours, e: EvolutionCycle, couleur: Color, description: String) {
    val mesure = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val grille = MaterialTheme.colorScheme.outlineVariant
    val regles = CocooningTheme.cocoon.phaseMenstruelle.copy(alpha = ALPHA_REGLES)
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(hauteurGraphique())
            .clearAndSetSemantics { contentDescription = description },
    ) {
        val haut = serie.echelle.last.toString()
        val bas = serie.echelle.first.toString()
        val margeGauche = maxOf(mesure.measure(haut, style).size.width, mesure.measure(bas, style).size.width) + 6.dp.toPx()
        val hauteurTexte = mesure.measure("0", style).size.height.toFloat()
        val zone = Zone(margeGauche, hauteurTexte / 2, size.width, size.height - hauteurTexte - 4.dp.toPx())
        val jours = (e.periode.jours - 1).coerceAtLeast(1).toFloat()
        val largeurJour = zone.largeur / jours
        fun x(d: LocalDate) = zone.gauche + ChronoUnit.DAYS.between(e.du, d) * largeurJour
        fun y(v: Int) = zone.bas - (v - serie.echelle.first).toFloat() / (serie.echelle.last - serie.echelle.first) * zone.hauteur

        e.regles.forEach { r ->
            val g = (x(r.start) - largeurJour / 2).coerceAtLeast(zone.gauche)
            val d = (x(r.endInclusive) + largeurJour / 2).coerceAtMost(zone.droite)
            drawRect(regles, Offset(g, zone.haut), Size(d - g, zone.hauteur))
        }
        listOf(serie.echelle.first, (serie.echelle.first + serie.echelle.last) / 2, serie.echelle.last).forEach { v ->
            drawLine(grille, Offset(zone.gauche, y(v)), Offset(zone.droite, y(v)), 1.dp.toPx())
        }
        etiquette(mesure, haut, style, Offset(0f, y(serie.echelle.last) - hauteurTexte / 2))
        etiquette(mesure, bas, style, Offset(0f, y(serie.echelle.first) - hauteurTexte / 2))
        val debut = DateCourte.format(e.du)
        val fin = DateCourte.format(e.au)
        etiquette(mesure, debut, style, Offset(zone.gauche, zone.bas + 4.dp.toPx()))
        val largeurFin = mesure.measure(fin, style).size.width
        etiquette(mesure, fin, style, Offset(zone.droite - largeurFin, zone.bas + 4.dp.toPx()))

        val rayon = if (e.periode == PeriodeGraphique.SixMois) 2.5.dp.toPx() else 3.5.dp.toPx()
        serie.morceaux().forEach { morceau ->
            if (morceau.size > 1) {
                val chemin = Path()
                morceau.forEachIndexed { i, p ->
                    if (i == 0) chemin.moveTo(x(p.date), y(p.valeur)) else chemin.lineTo(x(p.date), y(p.valeur))
                }
                drawPath(chemin, couleur, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            morceau.forEach { p -> drawCircle(couleur, rayon, Offset(x(p.date), y(p.valeur))) }
        }
    }
}

/** Une barre par cycle terminé, la moyenne en pointillés. Une durée écartée est une barre vide. */
@Composable
private fun GraphiqueDurees(durees: List<DureeCycleGraphique>, moyenne: Double?, description: String) {
    val mesure = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val pleine = MaterialTheme.colorScheme.primary
    val ecartee = MaterialTheme.colorScheme.outline
    val ligne = MaterialTheme.colorScheme.onSurface
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(hauteurGraphique())
            .clearAndSetSemantics { contentDescription = description },
    ) {
        val hauteurTexte = mesure.measure("0", style).size.height.toFloat()
        val zone = Zone(0f, hauteurTexte + 2.dp.toPx(), size.width, size.height - hauteurTexte - 4.dp.toPx())
        val maxi = maxOf(durees.maxOf { it.jours }, 35).toFloat()
        val pas = zone.largeur / CYCLES_MAX_AFFICHES
        val largeurBarre = pas * 0.6f
        // Une étiquette sur deux ou trois quand elles ne tiennent pas toutes (police agrandie),
        // en partant du cycle le plus récent ; TalkBack lit tout.
        val pasValeurs = pasEtiquettes(mesure.measure("88", style).size.width, pas)
        val pasMois = pasEtiquettes(mesure.measure("sept.", style).size.width, pas)
        fun y(v: Number) = zone.bas - v.toFloat() / maxi * zone.hauteur

        // La moyenne passe sous les barres et leurs valeurs.
        moyenne?.let {
            drawLine(
                ligne,
                Offset(zone.gauche, y(it)),
                Offset(zone.droite, y(it)),
                1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
            )
        }

        durees.forEachIndexed { i, d ->
            val centre = zone.gauche + pas * (i + 0.5f)
            val haut = y(d.jours)
            val coin = CornerRadius(3.dp.toPx())
            if (d.retenu) {
                drawRoundRect(pleine, Offset(centre - largeurBarre / 2, haut), Size(largeurBarre, zone.bas - haut), coin)
            } else {
                val trait = 1.5.dp.toPx()
                drawRoundRect(
                    ecartee,
                    Offset(centre - largeurBarre / 2 + trait / 2, haut + trait / 2),
                    Size(largeurBarre - trait, zone.bas - haut - trait),
                    coin,
                    style = Stroke(trait),
                )
            }
            val depuisLaFin = durees.lastIndex - i
            if (depuisLaFin % pasValeurs == 0) {
                val t = d.jours.toString()
                val l = mesure.measure(t, style).size.width
                etiquette(mesure, t, style, Offset(centre - l / 2, haut - hauteurTexte - 2.dp.toPx()))
            }
            if (depuisLaFin % pasMois == 0) {
                val t = MoisCourt.format(d.debut)
                val l = mesure.measure(t, style).size.width
                etiquette(mesure, t, style, Offset(centre - l / 2, zone.bas + 4.dp.toPx()))
            }
        }
        drawLine(ecartee, Offset(zone.gauche, zone.bas), Offset(zone.droite, zone.bas), 1.dp.toPx())
    }
}

/** Une étiquette toutes les combien de barres pour qu'elles ne se chevauchent pas. */
internal fun pasEtiquettes(largeurEtiquette: Int, largeurBarre: Float): Int =
    if (largeurBarre <= 0f) 1 else kotlin.math.ceil(largeurEtiquette / (largeurBarre * 0.9f)).toInt().coerceAtLeast(1)

/** Les barres gardent la même largeur quel que soit le nombre de cycles. */
private const val CYCLES_MAX_AFFICHES = Evolution.CYCLES_MONTRES

private class Zone(val gauche: Float, val haut: Float, val droite: Float, val bas: Float) {
    val largeur get() = droite - gauche
    val hauteur get() = bas - haut
}

private fun DrawScope.etiquette(mesure: TextMeasurer, texte: String, style: TextStyle, position: Offset) {
    drawText(mesure, texte, position, style)
}

private val Francais = Locale.FRENCH
private val DateCourte = DateTimeFormatter.ofPattern("d MMM", Francais)
private val MoisCourt = DateTimeFormatter.ofPattern("MMM", Francais)
private val DateLongue = DateTimeFormatter.ofPattern("d MMMM", Francais)
private val MoisLong = DateTimeFormatter.ofPattern("MMMM", Francais)

internal fun libellePeriode(p: PeriodeGraphique): String = when (p) {
    PeriodeGraphique.UnMois -> "1 mois"
    PeriodeGraphique.TroisMois -> "3 mois"
    PeriodeGraphique.SixMois -> "6 mois"
}

/** 28.0 devient « 28 », 3.4 devient « 3,4 ». */
internal fun nombre(valeur: Double): String =
    if (valeur % 1.0 == 0.0) valeur.toInt().toString() else String.format(Francais, "%.1f", valeur)

/** Ce que TalkBack lit pour une courbe : période, nombre de jours notés, moyenne, plus bas et plus haut. */
internal fun descriptionSerie(titre: String, serie: SerieJours, e: EvolutionCycle): String = buildString {
    append("$titre du ${DateLongue.format(e.du)} au ${DateLongue.format(e.au)}. ")
    if (serie.vide) {
        append("Rien de noté.")
        return@buildString
    }
    val sur = serie.echelle.last
    append("${jours(serie.points.size)} noté${if (serie.points.size > 1) "s" else ""}. ")
    append("Moyenne ${nombre(serie.moyenne!!)} sur $sur, ")
    append("de ${serie.minimum} à ${serie.maximum}.")
}

/** Ce que TalkBack lit pour les durées : chaque cycle, dans l'ordre, puis la moyenne. */
internal fun descriptionDurees(durees: List<DureeCycleGraphique>, moyenne: Double?): String = buildString {
    append("Durée des cycles. ")
    durees.forEach { d ->
        val mois = MoisLong.format(d.debut)
        val de = if (mois.first() in "aeiou") "d'" else "de "
        append("Cycle $de$mois : ${jours(d.jours)}")
        if (!d.retenu) append(", hors moyenne")
        append(". ")
    }
    moyenne?.let { append("Moyenne ${nombre(it)} jours.") }
}.trim()

@CocoPreviews
@Composable
private fun EcranGraphiquesCyclePreview() {
    val aujourdhui = LocalDate.of(2026, 11, 30)
    val historique = listOf(
        CycleSaisi(1, LocalDate.of(2026, 6, 2), LocalDate.of(2026, 6, 6)),
        CycleSaisi(2, LocalDate.of(2026, 6, 30), LocalDate.of(2026, 7, 4)),
        CycleSaisi(3, LocalDate.of(2026, 7, 29), LocalDate.of(2026, 8, 2)),
        CycleSaisi(4, LocalDate.of(2026, 8, 25), LocalDate.of(2026, 8, 29)),
        CycleSaisi(5, LocalDate.of(2026, 9, 23), LocalDate.of(2026, 9, 27)),
        CycleSaisi(6, LocalDate.of(2026, 10, 21), LocalDate.of(2026, 10, 25)),
        CycleSaisi(7, LocalDate.of(2026, 11, 18), LocalDate.of(2026, 11, 22)),
    )
    val journees = (0 until 90 step 2).map { i ->
        val d = aujourdhui.minusDays(i.toLong())
        Journee(
            date = d,
            humeur = Humeur.entries[(i / 4) % 5],
            energie = 1 + (i / 3) % 5,
            intensiteDouleur = (i * 7) % 11,
        )
    }
    CocooningTheme {
        EcranGraphiquesCycle(
            etat = GraphiquesCycleUi.Pret(Evolution.calculer(historique, journees, PeriodeGraphique.TroisMois, aujourdhui)),
            onPeriode = {},
            onRetour = {},
        )
    }
}
