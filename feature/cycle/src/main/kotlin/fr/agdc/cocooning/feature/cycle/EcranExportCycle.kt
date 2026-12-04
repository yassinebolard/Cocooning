package fr.agdc.cocooning.feature.cycle

import android.content.ActivityNotFoundException
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import fr.agdc.cocooning.core.cycle.domaine.CycleSaisi
import fr.agdc.cocooning.core.cycle.domaine.Flux
import fr.agdc.cocooning.core.cycle.domaine.Journee
import fr.agdc.cocooning.core.cycle.export.ContenuExport
import fr.agdc.cocooning.core.cycle.export.ExportCycle
import fr.agdc.cocooning.core.cycle.export.FichiersExport
import fr.agdc.cocooning.core.cycle.export.FormatExport
import fr.agdc.cocooning.core.cycle.export.PeriodeExport
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoAide
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.CocoCard
import fr.agdc.cocooning.designsystem.components.CocoFilterChip
import fr.agdc.cocooning.designsystem.components.CocoLigneInterrupteur
import fr.agdc.cocooning.designsystem.components.CocoTextField
import fr.agdc.cocooning.designsystem.components.EmptyState
import fr.agdc.cocooning.designsystem.components.ErrorState
import fr.agdc.cocooning.designsystem.components.LoadingState
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

/* Export pour un rendez-vous médical (EF-CYC-13). Le fichier reste sur le téléphone tant que madame ne le partage pas. */

internal const val TITRE_EXPORT = "Pour le médecin"

internal val AIDE_EXPORT = listOf(
    "Le fichier est préparé sur ton téléphone. Il ne part que si tu touches « Partager » et choisis l'appli.",
    "Rien n'est envoyé à ton partenaire ni au serveur Cocooning. Tes besoins et ton ressenti n'y sont pas.",
)

/** Ce que madame a choisi. Aucun nom n'est imposé : le prénom est vide par défaut. */
data class ChoixExport(
    val periode: PeriodeExport = PeriodeExport.SixMois,
    val format: FormatExport = FormatExport.Pdf,
    val avecHumeur: Boolean = false,
    val prenom: String = "",
)

sealed interface ExportCycleUi {
    data object Chargement : ExportCycleUi

    data class Erreur(val message: String) : ExportCycleUi

    /** @param apercu contenu du fichier tel qu'il serait généré maintenant. */
    data class Pret(val choix: ChoixExport, val apercu: ContenuExport, val enCours: Boolean = false) : ExportCycleUi
}

/** Fichier prêt, à proposer au partage. */
data class ExportPret(val fichier: File, val format: FormatExport)

/**
 * @param dossier `cacheDir/exports` en vrai ([FichiersExport.dossier]).
 */
class ExportCycleViewModel(
    private val dependances: DependancesCycle,
    private val dossier: File,
) : ViewModel() {

    private val choix = MutableStateFlow(ChoixExport())
    private val enCours = MutableStateFlow(false)
    private val prets = Channel<ExportPret>(Channel.BUFFERED)
    private val messages = Channel<String>(Channel.BUFFERED)

    /** Fichiers à partager, un par touche sur « Partager ». */
    val fichiers: Flow<ExportPret> = prets.receiveAsFlow()

    /** Messages courts à annoncer. */
    val annonces: Flow<String> = messages.receiveAsFlow()

    val etat: StateFlow<ExportCycleUi> = combine(
        dependances.jours,
        dependances.depot.historique(),
        dependances.journal.journees(),
        choix,
        enCours,
    ) { aujourdhui, historique, journees, c, occupe ->
        ExportCycleUi.Pret(c, contenu(historique, journees, c, aujourdhui), occupe) as ExportCycleUi
    }
        .catch { emit(ExportCycleUi.Erreur("L'export n'a pas pu se préparer. Réessaie dans un instant.")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExportCycleUi.Chargement)

    private fun contenu(historique: List<CycleSaisi>, journees: List<Journee>, c: ChoixExport, aujourdhui: LocalDate) =
        ExportCycle.preparer(
            historique = historique,
            journees = journees,
            periode = c.periode,
            aujourdhui = aujourdhui,
            genereLe = LocalDateTime.now(dependances.horloge),
            avecHumeur = c.avecHumeur,
            prenom = c.prenom,
        )

    fun choisirPeriode(p: PeriodeExport) = choix.update { it.copy(periode = p) }

    fun choisirFormat(f: FormatExport) = choix.update { it.copy(format = f) }

    fun inclureHumeur(oui: Boolean) = choix.update { it.copy(avecHumeur = oui) }

    fun changerPrenom(p: String) = choix.update { it.copy(prenom = p.take(40)) }

    /** Génère le fichier (les anciens sont effacés) puis le propose au partage. */
    fun partager() {
        val pret = etat.value as? ExportCycleUi.Pret ?: return
        if (pret.enCours || pret.apercu.vide) return
        enCours.value = true
        viewModelScope.launch {
            try {
                // Date et heure de génération réelles, au moment de la touche.
                val contenu = pret.apercu.copy(genereLe = LocalDateTime.now(dependances.horloge))
                val fichier = withContext(Dispatchers.IO) { FichiersExport.ecrire(dossier, contenu, pret.choix.format) }
                prets.send(ExportPret(fichier, pret.choix.format))
            } catch (e: Exception) {
                messages.send("Le fichier n'a pas pu être créé. Réessaie dans un instant.")
            } finally {
                enCours.value = false
            }
        }
    }

    companion object {
        fun fabrique(dependances: DependancesCycle, dossier: File): ViewModelProvider.Factory = viewModelFactory {
            initializer { ExportCycleViewModel(dependances, dossier) }
        }
    }
}

/**
 * Écran « Pour le médecin » branché à son ViewModel. Le sélecteur d'applis d'Android s'ouvre
 * quand le fichier est prêt ; rien n'est enregistré ailleurs que dans `cacheDir/exports`.
 */
@Composable
fun ExportCycleRoute(
    viewModel: ExportCycleViewModel,
    onRetour: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
    onAnnoncer: (String) -> Unit = {},
) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    val contexte = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.fichiers.collect { pret ->
            try {
                contexte.startActivity(FichiersExport.intentionPartage(contexte, pret.fichier, pret.format))
            } catch (e: ActivityNotFoundException) {
                onAnnoncer("Aucune appli ne peut recevoir ce fichier.")
            } catch (e: IllegalArgumentException) {
                // Fichier hors de cacheDir/exports : le fournisseur refuse de le servir.
                onAnnoncer("Le fichier n'a pas pu être partagé.")
            }
        }
    }
    LaunchedEffect(viewModel) { viewModel.annonces.collect(onAnnoncer) }
    EcranExportCycle(
        etat = etat,
        onPeriode = viewModel::choisirPeriode,
        onFormat = viewModel::choisirFormat,
        onHumeur = viewModel::inclureHumeur,
        onPrenom = viewModel::changerPrenom,
        onPartager = viewModel::partager,
        onRetour = onRetour,
        modifier = modifier,
        margeBas = margeBas,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EcranExportCycle(
    etat: ExportCycleUi,
    onPeriode: (PeriodeExport) -> Unit,
    onFormat: (FormatExport) -> Unit,
    onHumeur: (Boolean) -> Unit,
    onPrenom: (String) -> Unit,
    onPartager: () -> Unit,
    onRetour: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(margeBas)
            .padding(horizontal = Dimens.Space5, vertical = Dimens.Space6),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space3),
    ) {
        EnTeteCycle(
            titre = TITRE_EXPORT,
            onRetour = onRetour,
            descriptionRetour = "Revenir à mon cycle",
            aide = { CocoAide(TITRE_EXPORT, AIDE_EXPORT) },
        )
        when (etat) {
            ExportCycleUi.Chargement -> LoadingState()
            is ExportCycleUi.Erreur -> ErrorState(message = etat.message)
            is ExportCycleUi.Pret -> {
                val c = etat.choix
                TitreSection("Période")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.Space2),
                    verticalArrangement = Arrangement.spacedBy(Dimens.Space2),
                ) {
                    PeriodeExport.entries.forEach { p ->
                        CocoFilterChip(libelle = libellePeriode(p), choisi = p == c.periode, onClick = { onPeriode(p) })
                    }
                }
                TitreSection("Format")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.Space2),
                    verticalArrangement = Arrangement.spacedBy(Dimens.Space2),
                ) {
                    FormatExport.entries.forEach { f ->
                        CocoFilterChip(libelle = libelleFormat(f), choisi = f == c.format, onClick = { onFormat(f) })
                    }
                }
                if (etat.apercu.vide) {
                    EmptyState(
                        titre = "Rien à exporter",
                        message = "Aucune donnée notée sur cette période.",
                        icone = CocoIcons.Fichier,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    CocoCard(titre = "Aperçu", icone = CocoIcons.Fichier, modifier = Modifier.fillMaxWidth()) {
                        Texte(nombreDe(etat.apercu.cycles.size, "cycle", "cycles"))
                        Texte(nombreDe(etat.apercu.jours.size, "jour noté", "jours notés"))
                        Texte("Du ${ExportCycle.date(etat.apercu.du)} au ${ExportCycle.date(etat.apercu.au)}")
                    }
                    CocoLigneInterrupteur(libelle = "Inclure l'humeur", actif = c.avecHumeur, onChange = onHumeur)
                    CocoTextField(
                        valeur = c.prenom,
                        onValeurChange = onPrenom,
                        libelle = "Prénom (facultatif)",
                        modifier = Modifier.fillMaxWidth(),
                    )
                    CocoButton(
                        texte = "Partager",
                        onClick = onPartager,
                        icone = CocoIcons.Partager,
                        chargement = etat.enCours,
                        texteChargement = "Préparation…",
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun Texte(texte: String) {
    Text(texte, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

internal fun libellePeriode(p: PeriodeExport): String = when (p) {
    PeriodeExport.TroisMois -> "3 mois"
    PeriodeExport.SixMois -> "6 mois"
    PeriodeExport.DouzeMois -> "12 mois"
    PeriodeExport.Tout -> "Tout"
}

internal fun libelleFormat(f: FormatExport): String = when (f) {
    FormatExport.Pdf -> "PDF"
    FormatExport.Csv -> "CSV"
}

private fun nombreDe(n: Int, un: String, plusieurs: String): String = if (n <= 1) "$n $un" else "$n $plusieurs"

@CocoPreviews
@Composable
private fun EcranExportCyclePreview() {
    val aujourdhui = LocalDate.of(2026, 12, 1)
    val historique = listOf(
        CycleSaisi(1, LocalDate.of(2026, 9, 2), LocalDate.of(2026, 9, 6)),
        CycleSaisi(2, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 5)),
        CycleSaisi(3, LocalDate.of(2026, 10, 30), LocalDate.of(2026, 11, 3)),
        CycleSaisi(4, LocalDate.of(2026, 11, 28)),
    )
    val journees = listOf(Journee(LocalDate.of(2026, 11, 28), flux = Flux.Abondant, intensiteDouleur = 6))
    CocooningTheme {
        EcranExportCycle(
            etat = ExportCycleUi.Pret(
                ChoixExport(),
                ExportCycle.preparer(historique, journees, PeriodeExport.SixMois, aujourdhui, aujourdhui.atTime(9, 0)),
            ),
            onPeriode = {}, onFormat = {}, onHumeur = {}, onPrenom = {}, onPartager = {}, onRetour = {},
        )
    }
}
