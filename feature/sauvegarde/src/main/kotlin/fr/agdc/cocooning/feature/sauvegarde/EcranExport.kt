package fr.agdc.cocooning.feature.sauvegarde

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import fr.agdc.cocooning.designsystem.components.CocoAide
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.EcranProtege
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.ErrorState
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import java.time.LocalDate

/**
 * Création de la phrase de récupération et export du fichier de sauvegarde, branché à son
 * [ExportViewModel]. Le fichier est rangé par l'utilisateur via le sélecteur d'Android.
 */
@Composable
fun ExportRoute(
    viewModel: ExportViewModel,
    onTermine: () -> Unit,
    onRetour: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    val formulaire by viewModel.formulaire.collectAsStateWithLifecycle()
    // La phrase de récupération s'affiche ici (bouton « Afficher », phrase proposée) : elle ouvre
    // toutes les sauvegardes, jamais de capture d'écran ni d'aperçu dans les applis récentes (ENF-SEC-08).
    EcranProtege(actif = true)
    val choixFichier = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(ExportViewModel.TYPE_MIME),
    ) { uri -> viewModel.exporterVers(uri?.toString()) }
    // Pas de retour pendant le chiffrement : l'écriture irait au bout sans personne pour la voir.
    BackHandler(enabled = formulaire.etape == EtapeExport.Ecriture) {}
    EcranExport(
        formulaire = formulaire,
        actions = ActionsExport(
            onPhrase = viewModel::changerPhrase,
            onConfirmation = viewModel::changerConfirmation,
            onAfficher = viewModel::basculerAffichage,
            onCompris = viewModel::indiquerCompris,
            onExporter = {
                if (viewModel.pretPourChoisirFichier()) choixFichier.launch(formulaire.nomFichierPropose)
            },
            onActiver = viewModel::activer,
            onTermine = onTermine,
            onRetour = onRetour,
        ),
        modifier = modifier,
        margeBas = margeBas,
    )
}

data class ActionsExport(
    val onPhrase: (String) -> Unit = {},
    val onConfirmation: (String) -> Unit = {},
    val onAfficher: () -> Unit = {},
    val onCompris: (Boolean) -> Unit = {},
    val onExporter: () -> Unit = {},
    val onActiver: () -> Unit = {},
    val onTermine: () -> Unit = {},
    val onRetour: () -> Unit = {},
)

@Composable
fun EcranExport(
    formulaire: FormulaireExport,
    actions: ActionsExport,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    val f = formulaire
    val automatique = f.mode == ModePhrase.Automatique
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(margeBas)
            .padding(horizontal = Dimens.Space5, vertical = Dimens.Space6),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space4),
    ) {
        if (f.etape == EtapeExport.Termine) {
            when {
                !automatique -> Reussite(titre = "Fichier enregistré", texte = "Range-le hors de ce téléphone.")
                f.envoiDiffere -> Reussite(titre = "Sauvegarde activée", texte = "Premier envoi dès que le réseau revient.")
                else -> Reussite(titre = "Sauvegarde activée", texte = "Elle se refera chaque jour.")
            }
            CocoButton(texte = "Terminer", onClick = actions.onTermine, modifier = Modifier.fillMaxWidth())
            return@Column
        }

        val occupe = f.etape == EtapeExport.Ecriture
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                EnTeteSauvegarde(
                    titre = if (automatique) "Ma phrase" else "Exporter",
                    onRetour = actions.onRetour.takeUnless { occupe },
                    descriptionRetour = "Fermer sans sauvegarder",
                )
            }
            CocoAide(
                titre = if (automatique) "Sauvegarde automatique" else "Fichier de sauvegarde",
                paragraphes = if (automatique) AIDE_AUTOMATIQUE else AIDE_FICHIER,
            )
        }
        f.dernierExport?.takeUnless { automatique }?.let { Paragraphe("Dernière : ${dateLongue(it)}") }

        Avertissement(
            titre = "Phrase oubliée, données perdues",
            texte = "Personne ne pourra la retrouver, pas même Cocooning.",
            icone = CocoIcons.Cadenas,
        )

        ChampPhrase(
            valeur = f.phrase,
            onValeurChange = actions.onPhrase,
            libelle = "Phrase",
            afficher = f.afficher,
            enabled = !occupe,
        )
        IndicateurRobustesse(phrase = f.phrase, robustesse = f.robustesse)

        ChampPhrase(
            valeur = f.confirmation,
            onValeurChange = actions.onConfirmation,
            libelle = "Encore une fois",
            afficher = f.afficher,
            erreur = f.erreurConfirmation,
            enabled = !occupe,
            imeAction = ImeAction.Done,
        )
        BoutonAffichage(afficher = f.afficher, onBasculer = actions.onAfficher, enabled = !occupe)

        CaseACocher(texte = "J'ai noté ma phrase", coche = f.compris, onChange = actions.onCompris, enabled = !occupe)

        if (f.manques.isNotEmpty()) {
            ErrorState(message = "Il manque " + enumeration(f.manques) + ".")
        }
        f.erreur?.let { ErrorState(message = it) }

        CocoButton(
            texte = if (automatique) "Activer" else "Enregistrer le fichier",
            onClick = if (automatique) actions.onActiver else actions.onExporter,
            icone = if (automatique) CocoIcons.Cadenas else CocoIcons.Fichier,
            chargement = occupe,
            texteChargement = "Chiffrement…",
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private val AIDE_COMMUNE = listOf(
    "Choisis une phrase longue et difficile à deviner, même pour un proche : quelqu'un qui obtiendrait " +
        "la sauvegarde pourrait essayer des phrases sans limite.",
    "Les majuscules et les espaces en trop ne comptent pas. Écris-la sur papier et range-la en lieu sûr.",
)

internal val AIDE_AUTOMATIQUE = listOf(
    "Chaque jour, tes messages, ton cycle, tes notes et ton calendrier partent chiffrés sur le serveur " +
        "Cocooning. Il ne peut pas les lire.",
    "Sur un nouveau téléphone, ta phrase suffit pour tout retrouver. Sans elle, personne ne peut ouvrir " +
        "la sauvegarde.",
) + AIDE_COMMUNE

internal val AIDE_FICHIER = listOf(
    "Le fichier contient tes données chiffrées par ta phrase. Range-le hors de ce téléphone : ordinateur, " +
        "clé USB ou Drive.",
    "Ce qui sera saisi après aujourd'hui n'y sera pas.",
) + AIDE_COMMUNE

/** « a », « a et b », « a, b et c ». */
internal fun enumeration(elements: List<String>): String =
    if (elements.size <= 1) elements.joinToString() else elements.dropLast(1).joinToString(", ") + " et " + elements.last()

private val MOIS = listOf(
    "janvier", "février", "mars", "avril", "mai", "juin",
    "juillet", "août", "septembre", "octobre", "novembre", "décembre",
)

/** « 27 novembre 2026 ». */
internal fun dateLongue(jour: LocalDate): String =
    "${if (jour.dayOfMonth == 1) "1er" else jour.dayOfMonth} ${MOIS[jour.monthValue - 1]} ${jour.year}"

@CocoPreviews
@Composable
private fun EcranExportPreview() {
    CocooningTheme {
        EcranExport(
            formulaire = FormulaireExport(
                phrase = "parapluie violet mange trois",
                confirmation = "parapluie violet",
                afficher = true,
            ),
            actions = ActionsExport(),
        )
    }
}

@CocoPreviews
@Composable
private fun EcranPhraseAutomatiquePreview() {
    CocooningTheme {
        EcranExport(
            formulaire = FormulaireExport(mode = ModePhrase.Automatique, phrase = "parapluie violet mange trois"),
            actions = ActionsExport(),
        )
    }
}

@CocoPreviews
@Composable
private fun EcranExportTerminePreview() {
    CocooningTheme {
        EcranExport(formulaire = FormulaireExport(etape = EtapeExport.Termine), actions = ActionsExport())
    }
}

