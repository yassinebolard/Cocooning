package fr.agdc.cocooning.feature.cycle

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.agdc.cocooning.core.cycle.domaine.Antidouleur
import fr.agdc.cocooning.core.cycle.domaine.Concentration
import fr.agdc.cocooning.core.cycle.domaine.Emotion
import fr.agdc.cocooning.core.cycle.domaine.Flux
import fr.agdc.cocooning.core.cycle.domaine.Glaire
import fr.agdc.cocooning.core.cycle.domaine.Humeur
import fr.agdc.cocooning.core.cycle.domaine.Journee
import fr.agdc.cocooning.core.cycle.domaine.PartageJour
import fr.agdc.cocooning.core.cycle.domaine.Question
import fr.agdc.cocooning.core.cycle.domaine.Questionnaire
import fr.agdc.cocooning.core.cycle.domaine.ReglagesQuestionnaire
import fr.agdc.cocooning.core.cycle.domaine.SigneCorps
import fr.agdc.cocooning.core.cycle.domaine.Sommeil
import fr.agdc.cocooning.core.cycle.domaine.TestLh
import fr.agdc.cocooning.core.cycle.domaine.ZoneDouleur
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CarteAide3114
import fr.agdc.cocooning.designsystem.components.CocoAide
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.CocoButtonStyle
import fr.agdc.cocooning.designsystem.components.CocoFilterChip
import fr.agdc.cocooning.designsystem.components.CocoIconButton
import fr.agdc.cocooning.designsystem.components.ErrorState
import fr.agdc.cocooning.designsystem.components.LoadingState
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import java.time.LocalDate

/** Ce que l'écran du questionnaire fait de ses boutons. */
data class ActionsQuestionnaire(
    val onModifier: ((Journee) -> Journee) -> Unit = {},
    val onPasser: () -> Unit = {},
    val onTerminer: () -> Unit = {},
    val onReglages: () -> Unit = {},
    val onRetour: () -> Unit = {},
    val onPartager: (avecHumeur: Boolean) -> Unit = {},
)

/** Questionnaire branché à son ViewModel. [onFermer] revient à l'écran précédent. */
@Composable
fun QuestionnaireRoute(
    viewModel: QuestionnaireViewModel,
    onFermer: () -> Unit,
    onReglages: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    EcranQuestionnaire(
        etat = etat,
        actions = ActionsQuestionnaire(
            onModifier = viewModel::modifier,
            onPasser = { viewModel.passer(onFermer) },
            onTerminer = { viewModel.terminer(onFermer) },
            onReglages = onReglages,
            onRetour = { viewModel.terminer(onFermer) },
            onPartager = viewModel::partager,
        ),
        modifier = modifier,
        margeBas = margeBas,
    )
}

/**
 * Questionnaire quotidien (EF-CYC-06 à 08) : des touches, pas de phrases. Les questions suivent
 * la phase du jour (EF-CYC-07) ; chaque réponse s'enregistre aussitôt.
 */
@Composable
fun EcranQuestionnaire(
    etat: QuestionnaireUiState,
    actions: ActionsQuestionnaire,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    when (etat) {
        QuestionnaireUiState.Chargement -> LoadingState(modifier.padding(Dimens.Space5))
        is QuestionnaireUiState.Erreur -> ErrorState(message = etat.message, modifier = modifier.padding(Dimens.Space5))
        is QuestionnaireUiState.Pret ->
            if (etat.aide3114) {
                AideApresQuestionnaire(actions.onTerminer, modifier, margeBas)
            } else {
                ContenuQuestionnaire(etat, actions, modifier, margeBas)
            }
    }
}

@Composable
private fun ContenuQuestionnaire(
    etat: QuestionnaireUiState.Pret,
    actions: ActionsQuestionnaire,
    modifier: Modifier,
    margeBas: PaddingValues,
) {
    val j = etat.journee
    val modifier2 = actions.onModifier
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(margeBas)
            .padding(horizontal = Dimens.Space5, vertical = Dimens.Space6),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space2),
    ) {
        EnTeteCycle(
            titre = titreJour(etat.date, etat.aujourdhui),
            onRetour = actions.onRetour,
            descriptionRetour = "Fermer",
            aide = {
                Row {
                    CocoIconButton(icone = CocoIcons.Reglages, contentDescription = "Réglages du questionnaire", onClick = actions.onReglages)
                    CocoAide("Point du jour", AIDE_QUESTIONNAIRE)
                }
            },
        )

        etat.questions.forEach { question ->
            TitreSection(titre(question))
            when (question) {
                Question.Humeur -> RangeeHumeur(j.humeur) { h -> modifier2 { it.copy(humeur = if (it.humeur == h) null else h) } }
                Question.Emotions -> ChoixMultiples(Emotion.entries, j.emotions, ::libelle) { e ->
                    modifier2 { it.copy(emotions = it.emotions.bascule(e)) }
                }
                Question.Energie -> RangeeNiveaux("Énergie", Journee.ENERGIE, j.energie) { n ->
                    modifier2 { it.copy(energie = if (it.energie == n) null else n) }
                }
                Question.Sommeil -> ChoixUnique(Sommeil.entries, j.sommeil, ::libelle) { s ->
                    modifier2 { it.copy(sommeil = if (it.sommeil == s) null else s) }
                }
                Question.Douleur -> Douleur(j, Questionnaire.demanderAntidouleur(etat.questions, j), modifier2)
                Question.Flux -> {
                    ChoixUnique(Flux.entries, j.flux, ::libelle) { f -> modifier2 { it.copy(flux = if (it.flux == f) null else f) } }
                    CocoFilterChip(libelle = "Caillots", choisi = j.caillots, onClick = { modifier2 { it.copy(caillots = !it.caillots) } })
                }
                Question.Corps -> ChoixMultiples(SigneCorps.entries, j.corps, ::libelle) { s ->
                    modifier2 { it.copy(corps = it.corps.bascule(s)) }
                }
                Question.Concentration -> ChoixUnique(Concentration.entries, j.concentration, ::libelle) { c ->
                    modifier2 { it.copy(concentration = if (it.concentration == c) null else c) }
                }
                Question.Temperature -> Temperature(j.temperature, etat.derniereTemperature, modifier2)
                Question.Glaire -> ChoixUnique(Glaire.entries, j.glaire, ::libelle) { g ->
                    modifier2 { it.copy(glaire = if (it.glaire == g) null else g) }
                }
                Question.TestLh -> ChoixUnique(TestLh.entries, j.testLh, ::libelle) { t ->
                    modifier2 { it.copy(testLh = if (it.testLh == t) null else t) }
                }
                Question.Besoins -> ChoixMultiples(BESOINS.map { it.first }, j.besoins, { code -> BESOINS.first { it.first == code }.second }) { code ->
                    modifier2 { it.copy(besoins = it.besoins.bascule(code)) }
                }
            }
        }

        if (etat.partageable) Partage(etat, actions.onPartager)

        etat.erreur?.let { TexteSousChamp(it, erreur = true) }

        CocoButton(
            texte = "Terminé",
            onClick = actions.onTerminer,
            icone = CocoIcons.Coche,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Dimens.Space4),
        )
        if (!j.passee && !j.remplie) {
            CocoButton(texte = "Passer ce jour", onClick = actions.onPasser, style = CocoButtonStyle.Texte, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** Envoi volontaire, seulement sur une touche (section 5.4). */
@Composable
private fun Partage(etat: QuestionnaireUiState.Pret, onPartager: (Boolean) -> Unit) {
    val lui = etat.partenaire ?: "lui"
    TitreSection("Partager avec $lui")
    val besoins = etat.journee.besoins.isNotEmpty()
    if (besoins) {
        CocoButton(
            texte = "Mes besoins",
            onClick = { onPartager(false) },
            style = CocoButtonStyle.Tonal,
            icone = CocoIcons.Envoyer,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "Envoyer mes besoins à $lui" },
        )
    }
    if (etat.journee.emotions.any { it in PartageJour.EMOTIONS }) {
        val quoi = if (besoins) "mes besoins et mes émotions" else "mes émotions"
        CocoButton(
            texte = if (besoins) "Besoins et émotions" else "Mes émotions",
            onClick = { onPartager(true) },
            style = CocoButtonStyle.Contour,
            icone = CocoIcons.Envoyer,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "Envoyer $quoi à $lui" },
        )
    }
    etat.envoye?.let {
        Text(
            it,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

private fun <T> Set<T>.bascule(valeur: T): Set<T> = if (valeur in this) this - valeur else this + valeur

/** Cinq visages, de très mal à très bien. Un second appui retire le choix. */
@Composable
private fun RangeeHumeur(choisie: Humeur?, onChoisir: (Humeur) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space1)) {
        Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
            Humeur.entries.forEach { h ->
                PastilleChoix(
                    choisie = h == choisie,
                    description = "Humeur : ${libelle(h)}",
                    onClick = { onChoisir(h) },
                ) { couleur -> Icon(icone(h), contentDescription = null, tint = couleur, modifier = Modifier.size(28.dp)) }
            }
        }
        Text(
            text = choisie?.let(::libelle) ?: " ",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

/** Niveaux de 1 à 5, en touches numérotées. */
@Composable
private fun RangeeNiveaux(nom: String, plage: IntRange, choisi: Int?, onChoisir: (Int) -> Unit) {
    Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
        plage.forEach { n ->
            PastilleChoix(choisie = n == choisi, description = "$nom : $n sur ${plage.last}", onClick = { onChoisir(n) }) { couleur ->
                Text(n.toString(), style = MaterialTheme.typography.titleMedium, color = couleur, textAlign = TextAlign.Center)
            }
        }
    }
}

/** Touche ronde de 48 dp au moins, remplie quand elle est choisie. */
@Composable
private fun PastilleChoix(
    choisie: Boolean,
    description: String,
    onClick: () -> Unit,
    contenu: @Composable (androidx.compose.ui.graphics.Color) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = if (choisie) scheme.primary else scheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, if (choisie) scheme.primary else scheme.outlineVariant),
        modifier = Modifier
            .sizeIn(minWidth = 52.dp, minHeight = 52.dp)
            .selectable(selected = choisie, onClick = onClick, role = Role.RadioButton)
            .semantics { contentDescription = description },
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.sizeIn(minWidth = 52.dp, minHeight = 52.dp)) {
            contenu(if (choisie) scheme.onPrimary else scheme.onSurface)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChoixUnique(choix: List<T>, choisi: T?, libelle: (T) -> String, onChoisir: (T) -> Unit) {
    FlowRow(
        modifier = Modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(Dimens.Space2),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space2),
    ) {
        choix.forEach { c -> CocoFilterChip(libelle = libelle(c), choisi = c == choisi, onClick = { onChoisir(c) }) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChoixMultiples(choix: List<T>, choisis: Set<T>, libelle: (T) -> String, onBasculer: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.Space2), verticalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
        choix.forEach { c -> CocoFilterChip(libelle = libelle(c), choisi = c in choisis, onClick = { onBasculer(c) }) }
    }
}

/** Après « Terminé », quand les réponses évoquent une détresse importante (section 5.5). */
@Composable
private fun AideApresQuestionnaire(onFermer: () -> Unit, modifier: Modifier, margeBas: PaddingValues) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(margeBas)
            .padding(horizontal = Dimens.Space5, vertical = Dimens.Space6),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space4),
    ) {
        CarteAide3114(onFermer = onFermer, modifier = Modifier.fillMaxWidth())
        CocoButton(texte = "Fermer", onClick = onFermer, style = CocoButtonStyle.Texte, modifier = Modifier.fillMaxWidth())
    }
}

/**
 * Zones touchées, puis l'intensité de 0 à 10 dès qu'une zone est choisie. Pendant les règles,
 * une douleur forte ajoute « Calmée par un antidouleur ? » ([avecAntidouleur]).
 */
@Composable
private fun Douleur(j: Journee, avecAntidouleur: Boolean, modifier: ((Journee) -> Journee) -> Unit) {
    ChoixMultiples(ZoneDouleur.entries, j.douleurs, ::libelle) { z ->
        modifier {
            val zones = it.douleurs.bascule(z)
            it.copy(douleurs = zones, intensiteDouleur = if (zones.isEmpty()) null else it.intensiteDouleur)
        }
    }
    if (j.douleurs.isNotEmpty() || j.intensiteDouleur != null) {
        val valeur = j.intensiteDouleur ?: 0
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
            Slider(
                value = valeur.toFloat(),
                onValueChange = { v -> modifier { it.copy(intensiteDouleur = v.toInt()) } },
                valueRange = Journee.INTENSITE.first.toFloat()..Journee.INTENSITE.last.toFloat(),
                steps = Journee.INTENSITE.last - Journee.INTENSITE.first - 1,
                modifier = Modifier
                    .weight(1f)
                    .semantics {
                        contentDescription = "Intensité de la douleur"
                        stateDescription = "$valeur sur ${Journee.INTENSITE.last}"
                    },
            )
            Text(
                text = "$valeur/${Journee.INTENSITE.last}",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.widthIn(min = 48.dp),
            )
        }
    }
    if (avecAntidouleur) {
        Text(QUESTION_ANTIDOULEUR, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = Dimens.Space2))
        ChoixUnique(Antidouleur.entries, j.antidouleur, ::libelle) { a ->
            modifier { it.copy(antidouleur = if (it.antidouleur == a) null else a) }
        }
    }
}

/** Compteur au 0,05 °C près ; vide tant que madame n'a rien noté. */
@Composable
private fun Temperature(valeur: Int?, derniere: Int?, modifier: ((Journee) -> Journee) -> Unit) {
    if (valeur == null) {
        CocoButton(
            texte = "Noter",
            onClick = { modifier { it.copy(temperature = derniere ?: Journee.TEMPERATURE_DEPART) } },
            style = CocoButtonStyle.Contour,
            icone = CocoIcons.Thermometre,
        )
        return
    }
    val pas = Journee.PAS_TEMPERATURE
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
        CocoIconButton(
            icone = CocoIcons.Moins,
            contentDescription = "Température : moins",
            onClick = { modifier { it.copy(temperature = (it.temperature ?: valeur) - pas) } },
            enabled = valeur > Journee.TEMPERATURE.first,
            tonal = true,
        )
        Text(
            text = temperature(valeur),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .widthIn(min = Dimens.Space12 * 2)
                .semantics {
                    contentDescription = temperatureParlee(valeur)
                    liveRegion = LiveRegionMode.Polite
                },
        )
        CocoIconButton(
            icone = CocoIcons.Plus,
            contentDescription = "Température : plus",
            onClick = { modifier { it.copy(temperature = (it.temperature ?: valeur) + pas) } },
            enabled = valeur < Journee.TEMPERATURE.last,
            tonal = true,
        )
        CocoIconButton(
            icone = CocoIcons.Effacer,
            contentDescription = "Effacer la température",
            onClick = { modifier { it.copy(temperature = null) } },
        )
    }
}

@CocoPreviews
@Composable
private fun EcranQuestionnairePreview() {
    val jour = LocalDate.of(2026, 11, 30)
    CocooningTheme {
        EcranQuestionnaire(
            etat = QuestionnaireUiState.Pret(
                date = jour,
                aujourdhui = jour,
                questions = listOf(
                    Question.Humeur, Question.Emotions, Question.Energie, Question.Sommeil,
                    Question.Douleur, Question.Corps, Question.Temperature, Question.Glaire,
                ),
                journee = Journee(
                    jour,
                    humeur = Humeur.Bien,
                    emotions = setOf(Emotion.Sereine),
                    energie = 3,
                    douleurs = setOf(ZoneDouleur.Ventre),
                    intensiteDouleur = 4,
                    temperature = 3665,
                ),
                reglages = ReglagesQuestionnaire(signesOvulation = true),
                derniereTemperature = 3650,
            ),
            actions = ActionsQuestionnaire(),
        )
    }
}
