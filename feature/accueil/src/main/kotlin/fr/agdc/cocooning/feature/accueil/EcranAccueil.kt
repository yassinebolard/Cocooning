package fr.agdc.cocooning.feature.accueil

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Surface
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import fr.agdc.cocooning.designsystem.CocoShapes
import fr.agdc.cocooning.designsystem.components.CycleRing
import fr.agdc.cocooning.designsystem.components.CycleRingPhase
import fr.agdc.cocooning.designsystem.components.PastilleEmoji
import java.time.LocalDate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.CocoCard
import fr.agdc.cocooning.designsystem.components.CocoIconButton
import fr.agdc.cocooning.designsystem.components.ErrorState
import fr.agdc.cocooning.designsystem.components.LoadingState
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/** Où mène chaque bloc de l'accueil. L'application les relie aux onglets. */
data class ActionsAccueil(
    val onOuvrirMessages: () -> Unit = {},
    val onOuvrirCycle: () -> Unit = {},
    val onOuvrirCalendrier: () -> Unit = {},
    val onOuvrirNotes: () -> Unit = {},
    val onAnnoncer: (String) -> Unit = {},
    /** L'écran Réglages (EF-ONB-19) ; nul pour ne pas montrer le bouton. */
    val onOuvrirReglages: (() -> Unit)? = null,
    /**
     * Faux tant que madame n'a pas accepté le suivi (ENF-RGPD-01) : le bouton des règles ouvre
     * alors l'onglet Cycle, qui lui demande son accord, au lieu de noter quoi que ce soit.
     */
    val accordCycle: Boolean = true,
)

/**
 * Accueil branché à son [AccueilViewModel].
 *
 * @param margeBas place laissée sous le contenu pour le bouton S.O.S flottant.
 * @param rappel bloc fourni par l'appli sous la salutation (rappel de sauvegarde), vide s'il n'a rien à dire.
 * @param humeurs cartes fournies par l'appli : humeurs reçues et partage de la sienne (EF-NTF-08).
 * @param piedDePage bloc fourni par l'appli en bas de l'accueil (accès à la sauvegarde).
 */
@Composable
fun AccueilRoute(
    viewModel: AccueilViewModel,
    actions: ActionsAccueil,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
    rappel: @Composable () -> Unit = {},
    humeurs: @Composable () -> Unit = {},
    piedDePage: @Composable () -> Unit = {},
) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    EcranAccueil(
        etat = etat,
        actions = actions,
        onBasculerRegles = {
            if (actions.accordCycle) viewModel.basculerRegles(actions.onAnnoncer) else actions.onOuvrirCycle()
        },
        modifier = modifier,
        margeBas = margeBas,
        rappel = rappel,
        humeurs = humeurs,
        piedDePage = piedDePage,
    )
}

/** Accueil sans état : tout ce qu'il affiche vient de [etat]. */
@Composable
fun EcranAccueil(
    etat: AccueilUiState,
    actions: ActionsAccueil,
    onBasculerRegles: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
    rappel: @Composable () -> Unit = {},
    humeurs: @Composable () -> Unit = {},
    piedDePage: @Composable () -> Unit = {},
) {
    when (etat) {
        AccueilUiState.Chargement -> LoadingState(modifier.padding(Dimens.Space5))
        is AccueilUiState.Erreur -> ErrorState(message = etat.message, modifier = modifier.padding(Dimens.Space5))
        is AccueilUiState.Pret ->
            ContenuAccueil(etat.donnees, actions, onBasculerRegles, modifier, margeBas, rappel, humeurs, piedDePage)
    }
}

@Composable
private fun ContenuAccueil(
    donnees: DonneesAccueil,
    actions: ActionsAccueil,
    onBasculerRegles: () -> Unit,
    modifier: Modifier,
    margeBas: PaddingValues,
    rappel: @Composable () -> Unit,
    humeurs: @Composable () -> Unit,
    piedDePage: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(margeBas)
            .padding(horizontal = Dimens.Space5, vertical = Dimens.Space6),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space3),
    ) {
        Row(Modifier.padding(bottom = Dimens.Space3), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Bonjour ${donnees.prenom}",
                    style = MaterialTheme.typography.headlineMedium,
                    color = scheme.onBackground,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = jourComplet(donnees.aujourdhui),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
            actions.onOuvrirReglages?.let { ouvrir ->
                CocoIconButton(icone = CocoIcons.Reglages, contentDescription = "Réglages", onClick = ouvrir)
            }
        }

        rappel()

        humeurs()

        donnees.cycle?.let { cycle ->
            BlocCycle(cycle, donnees.aujourdhui, onOuvrirCycle = actions.onOuvrirCycle, onBasculerRegles = onBasculerRegles)
        }

        donnees.dernierMessage?.let { message ->
            val nonLus = when (message.nonLus) {
                0 -> null
                1 -> "1 non lu"
                else -> "${message.nonLus} non lus"
            }
            CocoCard(
                titre = "Messages",
                icone = CocoIcons.Bulle,
                onClick = actions.onOuvrirMessages,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${message.auteur} · ${heure(message.heure)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    nonLus?.let { Badge(it) }
                }
                Text(
                    text = message.texte,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (donnees.dernierMessage == null && donnees.nouveauxMessages > 0) {
            val n = donnees.nouveauxMessages
            CocoCard(
                titre = if (n == 1) "1 nouveau message" else "$n nouveaux messages",
                icone = CocoIcons.Bulle,
                onClick = actions.onOuvrirMessages,
                modifier = Modifier.fillMaxWidth(),
            ) {}
        }

        donnees.prochainEvenement?.let { evenement ->
            CocoCard(
                titre = "Calendrier",
                icone = CocoIcons.Agenda,
                onClick = actions.onOuvrirCalendrier,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = buildString {
                        append(jourRelatif(evenement.jour, donnees.aujourdhui))
                        evenement.heure?.let { append(" · ").append(heure(it)) }
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                )
                Text(text = evenement.titre, style = MaterialTheme.typography.bodyLarge)
                evenement.lieu?.let {
                    LigneEmoji("📍", it, lecture = "Lieu : $it")
                }
            }
        }

        if (donnees.notesEpinglees.isNotEmpty()) {
            NotesEpinglees(donnees.notesEpinglees, onOuvrirNotes = actions.onOuvrirNotes)
        }

        piedDePage()
    }
}

/** Petit compteur en couleur, toujours avec son texte. */
@Composable
private fun Badge(texte: String) {
    Surface(
        shape = CocoShapes.Pilule,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
    ) {
        Text(
            texte,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = Dimens.Space2, vertical = 2.dp),
        )
    }
}

/** « 📍 Lyon 6e » : l'emoji est remplacé par [lecture] pour TalkBack. */
@Composable
private fun LigneEmoji(emoji: String, texte: String, lecture: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(Dimens.Space2),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clearAndSetSemantics { contentDescription = lecture },
    ) {
        Text(emoji, style = MaterialTheme.typography.bodyMedium)
        Text(texte, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Anneau à gauche, pastilles à droite ; à partir de 130 % de texte, l'un sous l'autre.
 */
@Composable
private fun CarteAnneau(
    onClick: () -> Unit,
    lecture: String,
    anneau: @Composable () -> Unit,
    titre: String? = null,
    pastilles: @Composable () -> Unit,
) {
    val empile = LocalDensity.current.fontScale >= 1.3f
    CocoCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        val infos: @Composable () -> Unit = {
            titre?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
            pastilles()
        }
        if (empile) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Dimens.Space2),
                modifier = Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = lecture },
            ) {
                anneau()
                infos()
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.Space4),
                modifier = Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = lecture },
            ) {
                Box(Modifier.width(DiametreAnneau)) { anneau() }
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space2)) { infos() }
            }
        }
    }
}

@Composable
private fun BlocCycle(
    cycle: ResumeCycle,
    aujourdhui: LocalDate,
    onOuvrirCycle: () -> Unit,
    onBasculerRegles: () -> Unit,
) {
    // Chez le partenaire : ce qu'elle partage, sans bouton des règles.
    if (cycle is ResumeCycle.Partage) {
        CartePartage(cycle, aujourdhui, onOuvrirCycle)
        return
    }
    // Première saisie : le bouton suffit, les explications sont dans l'aide de l'onglet Cycle.
    if (cycle is ResumeCycle.Suivi) {
        CarteAnneau(
            onClick = onOuvrirCycle,
            lecture = "${cycle.phase.nom}, jour ${cycle.jour}. ${texteCycle(cycle)}. Ouvrir le cycle",
            anneau = { CycleRing(cycle.segments, cycle.jour, diametreMax = DiametreAnneau, compact = true) },
        ) {
            Text("${cycle.phase.emoji} ${cycle.phase.nomCourt}", style = MaterialTheme.typography.titleMedium)
            PastilleEmoji("🩸", pastilleCycle(cycle, aujourdhui), lecture = texteCycle(cycle))
        }
    }
    if (cycle is ResumeCycle.EnPause) {
        CocoCard(
            titre = if (cycle.grossesse) "Grossesse" else "Suivi en pause",
            icone = CocoIcons.Pause,
            onClick = onOuvrirCycle,
            modifier = Modifier.fillMaxWidth(),
        ) {}
        if (cycle.grossesse) return
    }
    val enCours = (cycle as? ResumeCycle.Suivi)?.reglesEnCours == true
    // Seule action principale de l'écran (EF-CYC-01 : en un geste depuis l'accueil).
    CocoButton(
        texte = if (enCours) "Mes règles sont finies" else "Mes règles ont commencé",
        onClick = onBasculerRegles,
        icone = CocoIcons.Goutte,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun CartePartage(partage: ResumeCycle.Partage, aujourdhui: LocalDate, onOuvrirCycle: () -> Unit) {
    val lecture = listOfNotNull(titrePartage(partage), textePartage(partage), "Ouvrir le cycle").joinToString(". ")
    val pastille = pastillePartage(partage, aujourdhui)
    val phase = partage.phase
    if (phase != null) {
        CarteAnneau(
            onClick = onOuvrirCycle,
            lecture = lecture,
            titre = partage.prenom,
            anneau = { CycleRingPhase(phase, diametreMax = DiametreAnneau) },
        ) {
            pastille?.let { PastilleEmoji("🩸", it, lecture = textePartage(partage).orEmpty()) }
        }
    } else {
        CocoCard(
            titre = partage.prenom,
            icone = CocoIcons.Goutte,
            onClick = onOuvrirCycle,
            modifier = Modifier.fillMaxWidth().clearAndSetSemantics {
                contentDescription = lecture
                role = Role.Button
                onClick { onOuvrirCycle(); true }
            },
        ) {
            pastille?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

/** Cartes défilant horizontalement ; à 200 % elles s'allongent au lieu de couper leur texte. */
@Composable
private fun NotesEpinglees(notes: List<ApercuNote>, onOuvrirNotes: () -> Unit) {
    Text(
        text = "📌 Notes épinglées",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier
            .padding(top = Dimens.Space3)
            .clearAndSetSemantics {
                contentDescription = "Notes épinglées"
                heading()
            },
    )
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(Dimens.Space3),
    ) {
        notes.forEach { note ->
            CocoCard(
                titre = note.titre,
                icone = CocoIcons.Note,
                tonale = true,
                onClick = onOuvrirNotes,
                modifier = Modifier.width(LargeurNote),
            ) {
                Text(text = note.extrait, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private val LargeurNote = 220.dp
private val DiametreAnneau = 136.dp

@CocoPreviews
@Composable
private fun EcranAccueilPreview() {
    val donnees = runBlocking { AccueilRepositoryFictif(latenceMs = 0).donnees().first() }
    CocooningTheme {
        EcranAccueil(etat = AccueilUiState.Pret(donnees), actions = ActionsAccueil(), onBasculerRegles = {})
    }
}
