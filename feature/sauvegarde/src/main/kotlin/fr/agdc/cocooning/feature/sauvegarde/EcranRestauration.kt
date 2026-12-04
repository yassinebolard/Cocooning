package fr.agdc.cocooning.feature.sauvegarde

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.agdc.cocooning.designsystem.EcranProtege
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoAide
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.CocoButtonStyle
import fr.agdc.cocooning.designsystem.components.CocoCard
import fr.agdc.cocooning.designsystem.components.ErrorState
import fr.agdc.cocooning.designsystem.icons.CocoIcons

/**
 * Restauration au premier lancement (EF-CPT-08 et 09), branchée à son [RestaurationViewModel] :
 * avec la phrase (sauvegarde du serveur), par le QR code de l'ancien téléphone, ou depuis un fichier.
 *
 * @param onRetour revient à l'accueil du premier lancement.
 * @param onRedemarrer redémarre l'appli pour que les bases restaurées soient rouvertes.
 * @param serveurDisponible faux si l'appli ne sait pas joindre le serveur : fichier seulement.
 */
@Composable
fun RestaurationRoute(
    viewModel: RestaurationViewModel,
    onRetour: () -> Unit,
    onRedemarrer: () -> Unit,
    modifier: Modifier = Modifier,
    serveurDisponible: Boolean = true,
) {
    val formulaire by viewModel.formulaire.collectAsStateWithLifecycle()
    // La phrase de récupération se tape ici : jamais de capture d'écran (ENF-SEC-08).
    EcranProtege(actif = true)
    // Tout type de fichier : selon l'endroit où il a été rangé, le type annoncé varie.
    val choixFichier = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        viewModel.fichierChoisi(uri?.toString())
    }
    val lecteurQr = rememberLecteurQrTransfert(viewModel::qrLu)
    BackHandler(enabled = formulaire.etape.occupe) {}
    BackHandler(enabled = !formulaire.etape.occupe && formulaire.etape != EtapeRestauration.Termine) {
        if (!viewModel.revenirAuxSources()) onRetour()
    }
    EcranRestauration(
        formulaire = formulaire,
        actions = ActionsRestauration(
            onSource = { source ->
                when {
                    !serveurDisponible || source == SourceRestauration.Fichier -> {
                        viewModel.choisirSource(SourceRestauration.Fichier)
                        choixFichier.launch(arrayOf("*/*"))
                    }
                    source == SourceRestauration.AncienTelephone -> {
                        viewModel.choisirSource(source)
                        lecteurQr()
                    }
                    else -> viewModel.choisirSource(source)
                }
            },
            onChoisirFichier = { choixFichier.launch(arrayOf("*/*")) },
            onScanner = lecteurQr,
            onPhrase = viewModel::changerPhrase,
            onAfficher = viewModel::basculerAffichage,
            onRestaurer = viewModel::restaurer,
            onChangerDeFichier = viewModel::changerDeFichier,
            onRetour = { if (!viewModel.revenirAuxSources()) onRetour() },
            onRedemarrer = onRedemarrer,
        ),
        modifier = modifier,
        serveurDisponible = serveurDisponible,
    )
}

data class ActionsRestauration(
    val onSource: (SourceRestauration) -> Unit = {},
    val onChoisirFichier: () -> Unit = {},
    val onScanner: () -> Unit = {},
    val onPhrase: (String) -> Unit = {},
    val onAfficher: () -> Unit = {},
    val onRestaurer: () -> Unit = {},
    val onChangerDeFichier: () -> Unit = {},
    val onRetour: () -> Unit = {},
    val onRedemarrer: () -> Unit = {},
)

@Composable
fun EcranRestauration(
    formulaire: FormulaireRestauration,
    actions: ActionsRestauration,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
    serveurDisponible: Boolean = true,
) {
    val f = formulaire
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(margeBas)
            .padding(horizontal = Dimens.Space5, vertical = Dimens.Space6),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space4),
    ) {
        if (f.etape == EtapeRestauration.Termine) {
            Reussite(titre = "Données retrouvées", texte = "Cocooning redémarre pour les rouvrir.")
            CocoButton(texte = "Redémarrer", onClick = actions.onRedemarrer, modifier = Modifier.fillMaxWidth())
            return@Column
        }

        val occupe = f.etape.occupe
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                EnTeteSauvegarde(
                    titre = "Restaurer",
                    onRetour = actions.onRetour.takeUnless { occupe },
                    descriptionRetour = "Revenir sans restaurer",
                )
            }
            CocoAide(titre = "Restaurer", paragraphes = AIDE_RESTAURATION)
        }

        when (f.source) {
            null -> ChoixSource(actions.onSource, serveurDisponible)
            SourceRestauration.AncienTelephone -> {
                f.erreurFichier?.let { ErrorState(message = it) }
                f.erreur?.let { ErrorState(message = it) }
                CocoButton(
                    texte = "Scanner le QR code",
                    onClick = actions.onScanner,
                    icone = CocoIcons.AppareilPhoto,
                    chargement = occupe,
                    texteChargement = if (f.etape == EtapeRestauration.Restauration) "Remise en place…" else "Réception…",
                    modifier = Modifier.fillMaxWidth(),
                )
                Paragraphe("Sur l'ancien : Réglages, Sauvegarde, Nouveau téléphone.")
            }
            SourceRestauration.Phrase -> SaisiePhrase(f, actions, occupe)
            SourceRestauration.Fichier -> {
                val fichierPret = f.etape == EtapeRestauration.Saisie ||
                    f.etape == EtapeRestauration.Verification ||
                    f.etape == EtapeRestauration.Restauration
                if (!fichierPret) {
                    f.erreurFichier?.let { ErrorState(message = it) }
                    CocoButton(
                        texte = "Choisir le fichier",
                        onClick = actions.onChoisirFichier,
                        icone = CocoIcons.Fichier,
                        chargement = f.etape == EtapeRestauration.LectureFichier,
                        texteChargement = "Lecture…",
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    CocoCard(titre = "Fichier", icone = CocoIcons.Fichier, tonale = true, modifier = Modifier.fillMaxWidth()) {
                        Text(text = f.nomFichier ?: "Sauvegarde Cocooning", style = MaterialTheme.typography.bodyLarge)
                        CocoButton(
                            texte = "Autre fichier",
                            onClick = actions.onChangerDeFichier,
                            style = CocoButtonStyle.Texte,
                            enabled = !occupe,
                        )
                    }
                    SaisiePhrase(f, actions, occupe)
                }
            }
        }
    }
}

@Composable
private fun ChoixSource(onSource: (SourceRestauration) -> Unit, serveurDisponible: Boolean) {
    if (serveurDisponible) {
        CocoButton(
            texte = "Avec ma phrase",
            onClick = { onSource(SourceRestauration.Phrase) },
            icone = CocoIcons.Cadenas,
            modifier = Modifier.fillMaxWidth(),
        )
        CocoButton(
            texte = "Ancien téléphone",
            onClick = { onSource(SourceRestauration.AncienTelephone) },
            icone = CocoIcons.Telephone,
            style = CocoButtonStyle.Tonal,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    CocoButton(
        texte = "Fichier",
        onClick = { onSource(SourceRestauration.Fichier) },
        icone = CocoIcons.Fichier,
        style = CocoButtonStyle.Contour,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun SaisiePhrase(f: FormulaireRestauration, actions: ActionsRestauration, occupe: Boolean) {
    ChampPhrase(
        valeur = f.phrase,
        onValeurChange = actions.onPhrase,
        libelle = "Phrase",
        afficher = f.afficher,
        erreur = f.erreurPhrase,
        enabled = !occupe,
        imeAction = ImeAction.Done,
        onValider = actions.onRestaurer,
    )
    BoutonAffichage(afficher = f.afficher, onBasculer = actions.onAfficher, enabled = !occupe)
    f.erreur?.let { ErrorState(message = it) }
    CocoButton(
        texte = "Restaurer",
        onClick = actions.onRestaurer,
        chargement = occupe,
        texteChargement = if (f.etape == EtapeRestauration.Restauration) "Remise en place…" else "Vérification…",
        modifier = Modifier.fillMaxWidth(),
    )
}

internal val AIDE_RESTAURATION = listOf(
    "Avec ma phrase : la sauvegarde automatique du serveur, ouverte avec la phrase choisie sur l'ancien téléphone.",
    "Ancien téléphone : s'il marche encore, il affiche un QR code (Réglages, Sauvegarde, Nouveau téléphone). Pas de phrase à taper.",
    "Fichier : une sauvegarde exportée à la main, qui finit par « .${ExportViewModel.EXTENSION} ».",
    "Les majuscules et les espaces en trop de la phrase ne comptent pas. Rien n'est modifié tant qu'elle n'est pas vérifiée.",
    "L'ancien téléphone sera déconnecté, et ton partenaire verra que ton code de sécurité a changé.",
)

@CocoPreviews
@Composable
private fun EcranRestaurationPreview() {
    CocooningTheme {
        EcranRestauration(
            formulaire = FormulaireRestauration(
                source = SourceRestauration.Phrase,
                etape = EtapeRestauration.Saisie,
                phrase = "parapluie violet",
                afficher = true,
                erreurPhrase = RestaurationViewModel.AUCUNE_SAUVEGARDE,
            ),
            actions = ActionsRestauration(),
        )
    }
}

@CocoPreviews
@Composable
private fun EcranRestaurationChoixPreview() {
    CocooningTheme {
        EcranRestauration(formulaire = FormulaireRestauration(), actions = ActionsRestauration())
    }
}
