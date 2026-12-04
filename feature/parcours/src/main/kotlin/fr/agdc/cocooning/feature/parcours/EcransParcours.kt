package fr.agdc.cocooning.feature.parcours

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.agdc.cocooning.core.profil.Prenom
import fr.agdc.cocooning.core.profil.Sexe
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.CocoButtonStyle
import fr.agdc.cocooning.designsystem.components.CocoCard
import fr.agdc.cocooning.designsystem.components.CocoFilterChip
import fr.agdc.cocooning.designsystem.components.CocoTextField
import fr.agdc.cocooning.designsystem.icons.CocoIcons

/**
 * Le parcours du premier lancement, branché à son [ParcoursViewModel].
 *
 * @param onTermine fin du parcours ; vrai pour ouvrir directement la saisie du cycle.
 * @param onRetourBienvenue retour système depuis la première étape.
 * @param codeSecurite écran de comparaison du code de sécurité (EF-ONB-06), fourni par l'appli.
 * @param sauvegarde écran de création de la sauvegarde, fourni par l'appli.
 */
@Composable
fun ParcoursRoute(
    viewModel: ParcoursViewModel,
    onTermine: (ouvrirCycle: Boolean) -> Unit,
    onRetourBienvenue: () -> Unit,
    codeSecurite: @Composable (onRetour: () -> Unit) -> Unit,
    sauvegarde: @Composable (onTermine: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    var sousEcran by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(etat.termine) { if (etat.termine) onTermine(etat.ouvrirCycle) }

    when (sousEcran) {
        SOUS_ECRAN_CODE -> {
            BackHandler { sousEcran = null }
            codeSecurite { sousEcran = null }
            return
        }
        SOUS_ECRAN_SAUVEGARDE -> {
            BackHandler { sousEcran = null }
            sauvegarde {
                sousEcran = null
                viewModel.sauvegardeTraitee()
            }
            return
        }
    }

    BackHandler { if (!viewModel.retour()) onRetourBienvenue() }

    val lireQr = rememberLecteurQr(viewModel::codeLu)
    EcranParcours(
        etat = etat,
        actions = ActionsParcours(
            onPrenom = viewModel::changerPrenom,
            onSexe = viewModel::choisirSexe,
            onValiderProfil = viewModel::validerProfil,
            onCreerEspace = viewModel::creerEspace,
            onOuvrirRejoindre = viewModel::ouvrirRejoindre,
            onPlusTard = viewModel::plusTard,
            onNouveauCode = viewModel::nouveauCode,
            onContinuerInvitation = viewModel::continuerApresInvitation,
            onSaisieCode = viewModel::changerSaisieCode,
            onScanner = lireQr,
            onRejoindre = viewModel::rejoindre,
            onComparerCode = { sousEcran = SOUS_ECRAN_CODE },
            onContinuerAppairage = viewModel::continuerApresAppairage,
            onNotificationsTraitees = viewModel::notificationsTraitees,
            onSauvegarder = { sousEcran = SOUS_ECRAN_SAUVEGARDE },
            onSauvegardePlusTard = viewModel::sauvegardeTraitee,
            onTerminer = viewModel::terminer,
        ),
        modifier = modifier,
    )
}

private const val SOUS_ECRAN_CODE = "code"
private const val SOUS_ECRAN_SAUVEGARDE = "sauvegarde"

data class ActionsParcours(
    val onPrenom: (String) -> Unit = {},
    val onSexe: (Sexe) -> Unit = {},
    val onValiderProfil: () -> Unit = {},
    val onCreerEspace: () -> Unit = {},
    val onOuvrirRejoindre: () -> Unit = {},
    val onPlusTard: () -> Unit = {},
    val onNouveauCode: () -> Unit = {},
    val onContinuerInvitation: () -> Unit = {},
    val onSaisieCode: (String) -> Unit = {},
    val onScanner: () -> Unit = {},
    val onRejoindre: () -> Unit = {},
    val onComparerCode: () -> Unit = {},
    val onContinuerAppairage: () -> Unit = {},
    val onNotificationsTraitees: () -> Unit = {},
    val onSauvegarder: () -> Unit = {},
    val onSauvegardePlusTard: () -> Unit = {},
    val onTerminer: (ouvrirCycle: Boolean) -> Unit = {},
)

/** Le parcours sans état : tout ce qu'il affiche vient de [etat]. */
@Composable
fun EcranParcours(etat: ParcoursUi, actions: ActionsParcours, modifier: Modifier = Modifier) {
    when (etat.etape) {
        null -> Unit
        EtapeParcours.Profil -> EtapeProfil(etat, actions, modifier)
        EtapeParcours.Espace -> EtapeEspace(etat, actions, modifier)
        EtapeParcours.Invitation -> EtapeInvitation(etat, actions, modifier)
        EtapeParcours.Rejoindre -> EtapeRejoindre(etat, actions, modifier)
        EtapeParcours.Appairage -> EtapeAppairage(etat, actions, modifier)
        EtapeParcours.Notifications -> EtapeNotifications(actions, modifier)
        EtapeParcours.Sauvegarde -> EtapeSauvegarde(actions, modifier)
        EtapeParcours.Fin -> EtapeFin(etat, actions, modifier)
    }
}

@Composable
private fun Page(
    titre: String,
    sousTitre: String,
    modifier: Modifier,
    contenu: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Dimens.Space5, vertical = Dimens.Space8),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space4),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
            Text(
                text = titre,
                style = MaterialTheme.typography.headlineMedium,
                color = scheme.onBackground,
                modifier = Modifier.semantics { heading() },
            )
            Text(text = sousTitre, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
        }
        contenu()
    }
}

@Composable
private fun Erreur(texte: String?) {
    if (texte == null) return
    Text(
        text = texte,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun EtapeProfil(etat: ParcoursUi, actions: ActionsParcours, modifier: Modifier) {
    Page(
        titre = "Faisons connaissance",
        sousTitre = "Visible par ton partenaire.",
        modifier = modifier,
    ) {
        CocoTextField(
            valeur = etat.prenomSaisi,
            onValeurChange = actions.onPrenom,
            libelle = "Ton prénom",
            aide = "${Prenom.normaliser(etat.prenomSaisi).length} sur ${Prenom.MAX} caractères",
            erreur = etat.erreurPrenom,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = "Tu es",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
            CocoFilterChip(libelle = "Une femme", choisi = etat.sexe == Sexe.Femme, onClick = { actions.onSexe(Sexe.Femme) })
            CocoFilterChip(libelle = "Un homme", choisi = etat.sexe == Sexe.Homme, onClick = { actions.onSexe(Sexe.Homme) })
        }
        Text(
            text = "Pour un homme, l'onglet Cycle montre ce que sa partenaire partage.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        CocoButton(
            texte = "Continuer",
            onClick = actions.onValiderProfil,
            enabled = etat.profilValide,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun EtapeEspace(etat: ParcoursUi, actions: ActionsParcours, modifier: Modifier) {
    Page(
        titre = "Relier vos téléphones",
        sousTitre = "L'un crée l'espace, l'autre scanne son code.",
        modifier = modifier,
    ) {
        CocoButton(
            texte = "Créer notre espace",
            onClick = actions.onCreerEspace,
            chargement = etat.enCours,
            texteChargement = "Création…",
            icone = CocoIcons.Maison,
            modifier = Modifier.fillMaxWidth(),
        )
        CocoButton(
            texte = "J'ai reçu un code",
            onClick = actions.onOuvrirRejoindre,
            enabled = !etat.enCours,
            style = CocoButtonStyle.Contour,
            modifier = Modifier.fillMaxWidth(),
        )
        Erreur(etat.erreur)
        CocoCard(titre = "Pas tout de suite ?", icone = CocoIcons.Lune, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Possible plus tard depuis l'onglet Messages.",
                style = MaterialTheme.typography.bodyMedium,
            )
            CocoButton(
                texte = "Plus tard",
                onClick = actions.onPlusTard,
                enabled = !etat.enCours,
                style = CocoButtonStyle.Texte,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun EtapeInvitation(etat: ParcoursUi, actions: ActionsParcours, modifier: Modifier) {
    val partenaire = etat.partenaire
    if (partenaire != null) {
        Page(
            titre = "${partenaire.prenom} a rejoint l'espace",
            sousTitre = "Vos deux téléphones sont reliés.",
            modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            CocoButton(texte = "Continuer", onClick = actions.onContinuerInvitation, modifier = Modifier.fillMaxWidth())
        }
        return
    }
    Page(
        titre = "Donne ce code à ton partenaire",
        sousTitre = "Sur son téléphone : « J'ai reçu un code », puis scanner.",
        modifier = modifier,
    ) {
        val code = etat.code
        if (code != null && !etat.codeExpire) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                QrCodeInvitation(code)
                Text(
                    text = CodeInvitation.afficher(code),
                    style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FontFamily.Monospace),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .padding(top = Dimens.Space3)
                        .semantics { contentDescription = "Code : " + code.toList().joinToString(" ") },
                )
                Text(
                    text = "Valable 24 heures, une seule fois.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = "En attente de ton partenaire…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        } else {
            Text(text = "Ce code a expiré.", style = MaterialTheme.typography.bodyLarge)
            CocoButton(
                texte = "Nouveau code",
                onClick = actions.onNouveauCode,
                chargement = etat.enCours,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Erreur(etat.erreur)
        CocoButton(
            texte = "Continuer sans attendre",
            onClick = actions.onContinuerInvitation,
            style = CocoButtonStyle.Texte,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun EtapeRejoindre(etat: ParcoursUi, actions: ActionsParcours, modifier: Modifier) {
    Page(
        titre = "Rejoindre l'espace",
        sousTitre = "Scanne le QR code de ton partenaire, ou saisis son code.",
        modifier = modifier,
    ) {
        CocoButton(
            texte = "Scanner le QR code",
            onClick = actions.onScanner,
            enabled = !etat.enCours,
            icone = CocoIcons.Photo,
            style = CocoButtonStyle.Tonal,
            modifier = Modifier.fillMaxWidth(),
        )
        CocoTextField(
            valeur = etat.saisieCode,
            onValeurChange = actions.onSaisieCode,
            libelle = "Code d'invitation",
            aide = "8 caractères, par exemple ABCD EFGH",
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            modifier = Modifier.fillMaxWidth(),
        )
        Erreur(etat.erreur)
        CocoButton(
            texte = "Rejoindre",
            onClick = actions.onRejoindre,
            chargement = etat.enCours,
            texteChargement = "Connexion…",
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun EtapeAppairage(etat: ParcoursUi, actions: ActionsParcours, modifier: Modifier) {
    val partenaire = etat.partenaire
    Page(
        titre = if (partenaire != null) "${partenaire.prenom} et toi êtes reliés" else "Vous êtes reliés",
        sousTitre = if (partenaire != null) {
            "Vos téléphones sont reliés."
        } else {
            "Son prénom apparaîtra dans un instant."
        },
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        CocoCard(titre = "Vérifier que c'est bien vous", icone = CocoIcons.Cadenas, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Facultatif, possible plus tard dans Messages.",
                style = MaterialTheme.typography.bodyMedium,
            )
            CocoButton(
                texte = "Comparer le code",
                onClick = actions.onComparerCode,
                style = CocoButtonStyle.Tonal,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        CocoButton(texte = "Continuer", onClick = actions.onContinuerAppairage, modifier = Modifier.fillMaxWidth())
    }
}

/** EF-ONB-10 : la permission est demandée avec sa raison ; un refus n'arrête pas le parcours. */
@Composable
private fun EtapeNotifications(actions: ActionsParcours, modifier: Modifier) {
    val context = LocalContext.current
    val dejaAccordee = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    LaunchedEffect(dejaAccordee) { if (dejaAccordee) actions.onNotificationsTraitees() }
    if (dejaAccordee) return
    val demande = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        actions.onNotificationsTraitees()
    }
    Page(
        titre = "Rester au courant",
        sousTitre = "Messages, humeur et S.O.S. Contenu masqué sur l'écran verrouillé.",
        modifier = modifier,
    ) {
        CocoButton(
            texte = "Autoriser les notifications",
            onClick = { demande.launch(Manifest.permission.POST_NOTIFICATIONS) },
            icone = CocoIcons.Cloche,
            modifier = Modifier.fillMaxWidth(),
        )
        CocoButton(
            texte = "Pas maintenant",
            onClick = actions.onNotificationsTraitees,
            style = CocoButtonStyle.Texte,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun EtapeSauvegarde(actions: ActionsParcours, modifier: Modifier) {
    Page(
        titre = "Protéger tes données",
        sousTitre = "Pour tout retrouver sur un nouveau téléphone, avec une phrase que toi seul connais.",
        modifier = modifier,
    ) {
        CocoButton(
            texte = "Créer ma sauvegarde",
            onClick = actions.onSauvegarder,
            icone = CocoIcons.Fichier,
            modifier = Modifier.fillMaxWidth(),
        )
        CocoButton(
            texte = "Plus tard",
            onClick = actions.onSauvegardePlusTard,
            style = CocoButtonStyle.Texte,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = "L'accueil te le rappellera.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Fin du parcours : la configuration guidée suit (EF-ONB-11). La saisie du cycle d'une femme se
 * propose à la fin de cette configuration, sur son récapitulatif.
 */
@Composable
private fun EtapeFin(etat: ParcoursUi, actions: ActionsParcours, modifier: Modifier) {
    val prenom = Prenom.normaliser(etat.prenomSaisi)
    Page(
        titre = "Bienvenue, $prenom",
        sousTitre = "Quelques réglages, déjà préremplis.",
        modifier = modifier,
    ) {
        CocoButton(texte = "C'est parti", onClick = { actions.onTerminer(false) }, modifier = Modifier.fillMaxWidth())
    }
}

@CocoPreviews
@Composable
private fun EtapeProfilPreview() {
    CocooningTheme {
        EcranParcours(ParcoursUi(etape = EtapeParcours.Profil, prenomSaisi = "Myla", sexe = Sexe.Femme), ActionsParcours())
    }
}

@CocoPreviews
@Composable
private fun EtapeInvitationPreview() {
    CocooningTheme {
        EcranParcours(
            ParcoursUi(etape = EtapeParcours.Invitation, code = "ABCD2345", codeExpireLe = Long.MAX_VALUE),
            ActionsParcours(),
        )
    }
}
