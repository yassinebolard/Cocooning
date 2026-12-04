package fr.agdc.cocooning.feature.donnees

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoAide
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.CocoButtonStyle
import fr.agdc.cocooning.designsystem.components.CocoCard
import fr.agdc.cocooning.designsystem.components.CocoIconButton
import fr.agdc.cocooning.designsystem.components.CocoLigneMenu
import fr.agdc.cocooning.designsystem.components.CocoTextField
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import fr.agdc.cocooning.protocole.api.AppareilDonnees
import fr.agdc.cocooning.protocole.api.DonneesServeur
import fr.agdc.cocooning.protocole.api.SauvegardeDeposee
import fr.agdc.cocooning.protocole.api.TypeReveil
import java.time.LocalDate

/** Ce que l'écran « Mes données » fait faire à l'appli. */
data class ActionsMesDonnees(
    val onExporter: () -> Unit = {},
    val onConfidentialite: () -> Unit = {},
    val onEffacer: (Effacement) -> Unit = {},
    val onReessayer: () -> Unit = {},
    val onRetour: () -> Unit = {},
)

/**
 * Réglages > Mes données (ENF-RGPD-03) : voir, exporter et effacer, en un écran.
 *
 * @param onAnnoncer message éphémère de l'appli (export fini).
 */
@Composable
fun MesDonneesRoute(
    viewModel: MesDonneesViewModel,
    onConfidentialite: () -> Unit,
    onEffacer: (Effacement) -> Unit,
    onRetour: () -> Unit,
    onAnnoncer: (String) -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    val annonce by viewModel.annonce.collectAsStateWithLifecycle()
    LaunchedEffect(annonce) {
        annonce?.let {
            onAnnoncer(it)
            viewModel.annonceVue()
        }
    }
    val choisirFichier = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) viewModel.exporter(uri)
    }
    EcranMesDonnees(
        etat = etat,
        actions = ActionsMesDonnees(
            onExporter = { choisirFichier.launch(TextesDonnees.nomExport(LocalDate.now())) },
            onConfidentialite = onConfidentialite,
            onEffacer = onEffacer,
            onReessayer = viewModel::relire,
            onRetour = onRetour,
        ),
        modifier = modifier,
        margeBas = margeBas,
    )
}

@Composable
fun EcranMesDonnees(
    etat: MesDonneesUi,
    actions: ActionsMesDonnees,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    PageDonnees(modifier, margeBas) {
        EnTeteDonnees(TextesDonnees.TITRE, actions.onRetour) {
            CocoAide(TextesDonnees.TITRE, TextesDonnees.AIDE)
        }
        CocoCard(titre = TextesDonnees.TELEPHONE, icone = CocoIcons.Telephone, modifier = Modifier.fillMaxWidth()) {
            val lignes = etat.telephone
            if (lignes == null) {
                Text(TextesDonnees.LECTURE, style = MaterialTheme.typography.bodyMedium)
            } else {
                lignes.forEach { LigneValeur(it.libelle, it.nombre.toString()) }
            }
        }
        CocoCard(titre = TextesDonnees.SERVEUR, icone = CocoIcons.Cadenas, modifier = Modifier.fillMaxWidth()) {
            when (val serveur = etat.serveur) {
                EtatServeur.Chargement -> Text(TextesDonnees.LECTURE, style = MaterialTheme.typography.bodyMedium)
                EtatServeur.SansCompte -> Text(TextesDonnees.SANS_COMPTE, style = MaterialTheme.typography.bodyMedium)
                EtatServeur.Injoignable -> {
                    Text(TextesDonnees.INJOIGNABLE, style = MaterialTheme.typography.bodyMedium)
                    CocoButton(TextesDonnees.REESSAYER, actions.onReessayer, style = CocoButtonStyle.Tonal, compact = true)
                }
                is EtatServeur.Connu -> TextesDonnees.lignesServeur(serveur.donnees).forEach { (libelle, valeur) ->
                    LigneValeur(libelle, valeur)
                }
            }
        }
        CocoButton(
            texte = TextesDonnees.EXPORTER,
            onClick = actions.onExporter,
            style = CocoButtonStyle.Tonal,
            icone = CocoIcons.Partager,
            chargement = etat.exportEnCours,
            texteChargement = TextesDonnees.EXPORT_EN_COURS,
            modifier = Modifier.fillMaxWidth(),
        )
        Column {
            CocoLigneMenu(CocoIcons.Fichier, TextesDonnees.CONFIDENTIALITE, actions.onConfidentialite)
            if (etat.cycleEffacable) {
                CocoLigneMenu(CocoIcons.Goutte, TextesDonnees.EFFACER_CYCLE, { actions.onEffacer(Effacement.Cycle) }, valeur = TextesDonnees.DEFINITIF)
            }
            CocoLigneMenu(
                icone = CocoIcons.Effacer,
                libelle = TextesDonnees.EFFACER_COMPTE,
                onClick = { actions.onEffacer(Effacement.Compte) },
                valeur = TextesDonnees.DEFINITIF,
                attention = true,
            )
        }
    }
}

/**
 * Confirmation d'un effacement : ce qui disparaît, le mot à taper, le code du verrou s'il est
 * actif, puis un bouton rouge qui ne s'allume qu'après. Rien ne part d'un appui de trop.
 */
@Composable
fun EffacementRoute(
    viewModel: EffacementViewModel,
    onRetour: () -> Unit,
    onFait: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    LaunchedEffect(etat.fait) { if (etat.fait) onFait() }
    EcranEffacement(
        etat = etat,
        onMot = viewModel::changerMot,
        onCode = viewModel::changerCode,
        onEffacer = viewModel::effacer,
        onRetour = onRetour,
        modifier = modifier,
        margeBas = margeBas,
    )
}

@Composable
fun EcranEffacement(
    etat: EffacementUi,
    onMot: (String) -> Unit,
    onCode: (String) -> Unit,
    onEffacer: () -> Unit,
    onRetour: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    val titre = TextesEffacement.titre(etat.quoi)
    PageDonnees(modifier, margeBas) {
        EnTeteDonnees(titre, onRetour.takeUnless { etat.enCours }) {
            CocoAide(titre, TextesEffacement.aide(etat.quoi))
        }
        CocoCard(titre = TextesEffacement.DISPARAIT, icone = CocoIcons.Effacer, modifier = Modifier.fillMaxWidth()) {
            TextesEffacement.disparait(etat.quoi).forEach { Puce(it) }
        }
        TextesEffacement.resteChez(etat.quoi, etat.partenaire)?.let { reste ->
            CocoCard(titre = reste, tonale = true, modifier = Modifier.fillMaxWidth()) {
                TextesEffacement.RESTE.forEach { Puce(it) }
            }
        }
        CocoTextField(
            valeur = etat.mot,
            onValeurChange = onMot,
            libelle = TextesEffacement.CHAMP_MOT,
            enabled = !etat.enCours,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                autoCorrectEnabled = false,
                imeAction = if (etat.codeExige) ImeAction.Next else ImeAction.Done,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        if (etat.codeExige) {
            CocoTextField(
                valeur = etat.code,
                onValeurChange = onCode,
                libelle = TextesEffacement.CHAMP_CODE,
                enabled = !etat.enCours,
                masque = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        etat.erreur?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }
        CocoButton(
            texte = TextesEffacement.BOUTON,
            onClick = onEffacer,
            style = CocoButtonStyle.Destructif,
            icone = CocoIcons.Effacer,
            enabled = etat.possible,
            chargement = etat.enCours,
            texteChargement = TextesEffacement.EN_COURS,
            modifier = Modifier.fillMaxWidth(),
        )
        if (!etat.enCours) {
            CocoButton(
                texte = TextesEffacement.ANNULER,
                onClick = onRetour,
                style = CocoButtonStyle.Texte,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Politique de confidentialité (ENF-RGPD-06), lisible depuis la bienvenue et depuis « Mes données ». */
@Composable
fun EcranConfidentialite(
    onRetour: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    PageDonnees(modifier, margeBas) {
        EnTeteDonnees(TextesConfidentialite.TITRE, onRetour, sousTitre = TextesConfidentialite.RESUME)
        TextesConfidentialite.RUBRIQUES.forEach { rubrique ->
            Text(
                rubrique.titre,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier
                    .padding(top = Dimens.Space3)
                    .semantics { heading() },
            )
            rubrique.paragraphes.forEach {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground)
            }
        }
    }
}

/**
 * Accord de madame avant le suivi de son cycle (ENF-RGPD-01) : trois points courts, le détail
 * derrière « ? », et un geste clair pour accepter.
 */
@Composable
fun EcranConsentementCycle(
    onAccepter: () -> Unit,
    onPlusTard: () -> Unit,
    onConfidentialite: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    PageDonnees(modifier, margeBas) {
        EnTeteDonnees(TextesConsentement.TITRE, null, sousTitre = TextesConsentement.INTRO) {
            CocoAide(TextesConsentement.TITRE, TextesConsentement.AIDE)
        }
        CocoCard(icone = CocoIcons.Cadenas, titre = TextesConsentement.CARTE, modifier = Modifier.fillMaxWidth()) {
            TextesConsentement.POINTS.forEach { Puce(it) }
        }
        CocoButton(texte = TextesConsentement.ACCEPTER, onClick = onAccepter, icone = CocoIcons.Coche, modifier = Modifier.fillMaxWidth())
        CocoButton(
            texte = TextesConsentement.PLUS_TARD,
            onClick = onPlusTard,
            style = CocoButtonStyle.Texte,
            modifier = Modifier.fillMaxWidth(),
        )
        CocoLigneMenu(CocoIcons.Fichier, TextesDonnees.CONFIDENTIALITE, onConfidentialite)
    }
}

/** Titre d'écran, lu comme un titre par TalkBack, avec « Revenir » et un bouton d'aide. */
@Composable
internal fun EnTeteDonnees(
    titre: String,
    onRetour: (() -> Unit)?,
    sousTitre: String? = null,
    aide: @Composable () -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
        if (onRetour != null) {
            CocoIconButton(icone = CocoIcons.Fermer, contentDescription = "Revenir", onClick = onRetour)
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = titre,
                style = MaterialTheme.typography.headlineMedium,
                color = scheme.onBackground,
                modifier = Modifier.semantics { heading() },
            )
            if (sousTitre != null) {
                Text(text = sousTitre, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            }
        }
        aide()
    }
}

/** Libellé à gauche, valeur à droite ; à 200 % la valeur passe dessous plutôt que d'être coupée. */
@Composable
private fun LigneValeur(libelle: String, valeur: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
        Text(libelle, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(
            valeur,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun Puce(texte: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
        Text("•", style = MaterialTheme.typography.bodyMedium)
        Text(texte, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun PageDonnees(modifier: Modifier, margeBas: PaddingValues, contenu: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(margeBas)
            .padding(horizontal = Dimens.Space5, vertical = Dimens.Space6),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space3),
        content = contenu,
    )
}

internal val DonneesApercu = DonneesServeur(
    membre = "m",
    inscritLe = 1_795_000_000_000,
    membresEspace = 2,
    appareils = listOf(AppareilDonnees(1, 1_795_000_000_000, true, TypeReveil.Fcm)),
    sauvegarde = SauvegardeDeposee(3_400_000, 1_796_100_000_000),
    messagesEnAttente = 0,
    medias = 3,
    octetsMedias = 12_500_000,
    notesCommunes = 14,
    evenementsCommuns = 6,
)

@CocoPreviews
@Composable
private fun MesDonneesPreview() {
    CocooningTheme {
        EcranMesDonnees(
            MesDonneesUi(
                telephone = listOf(Quantite("Messages", 1240), Quantite("Notes", 14), Quantite("Jours du cycle", 212)),
                serveur = EtatServeur.Connu(DonneesApercu),
                cycleEffacable = true,
            ),
            ActionsMesDonnees(),
        )
    }
}

@CocoPreviews
@Composable
private fun EffacementPreview() {
    CocooningTheme {
        EcranEffacement(
            EffacementUi(Effacement.Compte, mot = "effacer", codeExige = true, partenaire = "Myla"),
            onMot = {}, onCode = {}, onEffacer = {}, onRetour = {},
        )
    }
}

@CocoPreviews
@Composable
private fun ConsentementPreview() {
    CocooningTheme { EcranConsentementCycle(onAccepter = {}, onPlusTard = {}, onConfidentialite = {}) }
}
