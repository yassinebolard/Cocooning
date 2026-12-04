package fr.agdc.cocooning.feature.configuration

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.agdc.cocooning.core.profil.EcranVerrouille
import fr.agdc.cocooning.core.profil.NotificationsVerrou
import fr.agdc.cocooning.core.profil.EtapeConfiguration
import fr.agdc.cocooning.core.profil.ModeCycle
import fr.agdc.cocooning.core.profil.PlageSilence
import fr.agdc.cocooning.core.profil.ProtectionCaptures
import fr.agdc.cocooning.core.profil.ReglagesCaptures
import fr.agdc.cocooning.core.profil.ReglagesNotifications
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoBoutonHeure
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.CocoLigneMenu
import fr.agdc.cocooning.designsystem.components.CocoButtonStyle
import fr.agdc.cocooning.designsystem.components.CocoCard
import fr.agdc.cocooning.designsystem.components.CocoAide
import fr.agdc.cocooning.designsystem.components.CocoFilterChip
import fr.agdc.cocooning.designsystem.components.CocoLigneInterrupteur
import fr.agdc.cocooning.designsystem.icons.CocoIcons

/** Où mènent les thèmes de l'écran Réglages : chaque thème ouvre son écran complet, rien en double. */
data class ActionsReglages(
    val onConfiguration: (depuisDebut: Boolean) -> Unit = {},
    val onNotifications: () -> Unit = {},
    val onCycle: () -> Unit = {},
    val onSos: () -> Unit = {},
    val onVerrou: () -> Unit = {},
    val onCaptures: () -> Unit = {},
    val onMessages: () -> Unit = {},
    val onSauvegarde: () -> Unit = {},
    val onDonnees: () -> Unit = {},
    val onAPropos: () -> Unit = {},
    val onIntroduction: () -> Unit = {},
    val onRetour: () -> Unit = {},
)

@Composable
fun ReglagesRoute(
    viewModel: ReglagesViewModel,
    actions: ActionsReglages,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
    valeurVerrou: String? = null,
    ligneProfil: (@Composable () -> Unit)? = null,
    lignePartenaire: (@Composable () -> Unit)? = null,
) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.relireSos() }
    EcranReglages(etat, actions, modifier, margeBas, valeurVerrou, ligneProfil, lignePartenaire)
}

/** Réglages, regroupés par thème (EF-ONB-19). */
@Composable
fun EcranReglages(
    etat: ReglagesUi,
    actions: ActionsReglages,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
    valeurVerrou: String? = null,
    /** « Mon profil », avec l'avatar : fourni par l'appli, qui a la photo. */
    ligneProfil: (@Composable () -> Unit)? = null,
    /** Le partenaire et son surnom, avec son avatar : fourni par l'appli, nul tant qu'il n'a pas rejoint. */
    lignePartenaire: (@Composable () -> Unit)? = null,
) {
    PageReglages(modifier, margeBas) {
        EnTeteReglages("Réglages", null, actions.onRetour) {
            CocoAide("Réglages", AIDE_REGLAGES)
        }
        ligneProfil?.invoke()
        lignePartenaire?.invoke()
        val reprise = !etat.configurationTerminee && etat.restantes > 0
        Column {
            // Un emoji par ligne ; le S.O.S garde son icône sobre.
            CocoLigneMenu(
                icone = CocoIcons.Coche,
                emoji = "✅",
                libelle = "Configuration guidée",
                valeur = if (reprise) TextesConfiguration.restantes(etat.restantes) else null,
                attention = reprise,
                onClick = { actions.onConfiguration(!reprise) },
            )
            CocoLigneMenu(CocoIcons.Cloche, "Notifications", actions.onNotifications, valeur = TextesConfiguration.notifications(etat.notifications), emoji = "🔔")
            CocoLigneMenu(CocoIcons.Bulle, TextesMessagerie.TITRE, actions.onMessages, valeur = TextesMessagerie.resume(etat.messagerie), emoji = "💬")
            when (val mode = etat.modeCycle) {
                ModeCycle.SuiviPersonnel ->
                    CocoLigneMenu(CocoIcons.Goutte, "Cycle", actions.onCycle, valeur = "Ce que ${etat.partenaire ?: "ton partenaire"} voit", emoji = "🩸")
                is ModeCycle.ResumesPartages ->
                    CocoLigneMenu(CocoIcons.Goutte, "Cycle", actions.onCycle, valeur = "Partage de ${mode.partenaires.values.joinToString(" et ")}", emoji = "🩸")
                ModeCycle.Aucun -> Unit
            }
            CocoLigneMenu(
                icone = CocoIcons.Alerte,
                libelle = "S.O.S",
                onClick = actions.onSos,
                valeur = TextesConfiguration.sos(etat.sosManquantes.size + etat.sosMarqueRestants),
                attention = etat.sosManquantes.isNotEmpty(),
            )
            CocoLigneMenu(CocoIcons.Empreinte, "Verrouillage", actions.onVerrou, valeur = valeurVerrou, emoji = "🔐")
            if (ProtectionCaptures.reglageVisible(etat.modeCycle)) {
                CocoLigneMenu(CocoIcons.AppareilPhoto, TextesCaptures.TITRE, actions.onCaptures, valeur = TextesCaptures.resume(etat.captures), emoji = "📸")
            }
            CocoLigneMenu(CocoIcons.Cadenas, "Sauvegarde", actions.onSauvegarde, valeur = "Nouveau téléphone", emoji = "💾")
            CocoLigneMenu(CocoIcons.Partager, "Mes données", actions.onDonnees, valeur = "Voir, exporter, effacer", emoji = "🗂️")
            CocoLigneMenu(CocoIcons.Lecture, "Introduction", actions.onIntroduction, valeur = "Revoir", emoji = "🎬")
            CocoLigneMenu(CocoIcons.Fichier, "À propos", actions.onAPropos, valeur = "Version et licences", emoji = "ℹ️")
        }
    }
}

internal val AIDE_REGLAGES = listOf(
    "Chaque ligne ouvre un thème ; sous son nom, ce qui est réglé aujourd'hui.",
    "« Sauvegarde » sert à tout retrouver sur un nouveau téléphone, avec une phrase que toi seul connais.",
    "« Mes données » permet de les voir, de les exporter ou de les effacer.",
)

/** Ce que les réglages des notifications font faire à l'appli. */
data class ActionsNotifications(
    val onMessages: (Boolean) -> Unit = {},
    val onReactions: (Boolean) -> Unit = {},
    val onHumeur: (Boolean) -> Unit = {},
    val onCalendrier: (Boolean) -> Unit = {},
    val onNotes: (Boolean) -> Unit = {},
    val onEcranVerrouille: (EcranVerrouille) -> Unit = {},
    val onHeureCycle: (Int) -> Unit = {},
    val onSilence: ((PlageSilence) -> PlageSilence) -> Unit = {},
    val onSos: () -> Unit = {},
    val onSonsAndroid: () -> Unit = {},
    val onRetour: () -> Unit = {},
)

/**
 * Réglages > Notifications (EF-NTF-04 et 05) : les mêmes interrupteurs que la configuration
 * guidée, le rappel du questionnaire chez une femme, les alertes du cycle et leur heure d'envoi
 * pour un homme dont l'espace compte une femme, la plage « ne pas déranger », le renvoi vers le
 * S.O.S et les sons d'Android (un canal par type).
 *
 * @param alertesCycle les alertes sur le cycle de la partenaire, fournies par l'appli.
 * @param pointDuJour le rappel du questionnaire et son heure, fournis par l'appli.
 */
@Composable
fun NotificationsRoute(
    viewModel: ReglagesViewModel,
    onRetour: () -> Unit,
    onSos: () -> Unit,
    alertesCycle: @Composable () -> Unit,
    pointDuJour: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    val context = LocalContext.current
    EcranNotifications(
        notifications = etat.notifications,
        modeCycle = etat.modeCycle,
        actions = ActionsNotifications(
            onMessages = viewModel::notifierMessages,
            onReactions = viewModel::notifierReactions,
            onHumeur = viewModel::notifierHumeur,
            onCalendrier = viewModel::notifierCalendrier,
            onNotes = viewModel::notifierNotes,
            onEcranVerrouille = viewModel::changerEcranVerrouille,
            onHeureCycle = viewModel::changerHeureCycle,
            onSilence = viewModel::changerSilence,
            onSos = onSos,
            onSonsAndroid = {
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                )
            },
            onRetour = onRetour,
        ),
        alertesCycle = alertesCycle,
        pointDuJour = pointDuJour,
        modifier = modifier,
        margeBas = margeBas,
    )
}

@Composable
fun EcranNotifications(
    notifications: ReglagesNotifications,
    modeCycle: ModeCycle,
    actions: ActionsNotifications,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
    alertesCycle: @Composable () -> Unit = {},
    pointDuJour: @Composable () -> Unit = {},
) {
    PageReglages(modifier, margeBas) {
        EnTeteReglages("Notifications", null, actions.onRetour) {
            CocoAide("Notifications", TextesNotifications.AIDE)
        }
        ReglagesNotificationsContenu(
            notifications,
            actions.onMessages,
            actions.onHumeur,
            actions.onCalendrier,
            actions.onNotes,
            onReactions = actions.onReactions,
        )
        if (modeCycle == ModeCycle.SuiviPersonnel) pointDuJour()
        if (modeCycle is ModeCycle.ResumesPartages) {
            TitreSectionReglages("Cycle de ${modeCycle.partenaires.values.joinToString(" et ")}")
            alertesCycle()
            CocoBoutonHeure(
                nom = "Heure d'envoi des alertes du cycle",
                minutes = notifications.heureCycle,
                onChoisie = actions.onHeureCycle,
                prefixe = "Envoi à",
                modifier = Modifier.fillMaxWidth(),
            )
        }
        PlageNePasDeranger(notifications.silence, actions.onSilence)
        ChoixEcranVerrouille(notifications.ecranVerrouille, actions.onEcranVerrouille)
        CocoLigneMenu(CocoIcons.Alerte, "S.O.S", actions.onSos, valeur = "Réglé à part")
        CocoButton(
            texte = "Son et vibration",
            onClick = actions.onSonsAndroid,
            style = CocoButtonStyle.Contour,
            icone = CocoIcons.Cloche,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Ce que les notifications montrent sur l'écran verrouillé (EF-NTF-06) : trois choix, un seul actif. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChoixEcranVerrouille(choix: EcranVerrouille, onChoix: (EcranVerrouille) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TitreSectionReglages(TextesNotifications.ECRAN_VERROUILLE, Modifier.weight(1f))
        CocoAide(TextesNotifications.ECRAN_VERROUILLE, TextesNotifications.AIDE_ECRAN_VERROUILLE)
    }
    FlowRow(
        modifier = Modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(Dimens.Space2),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space2),
    ) {
        EcranVerrouille.entries.forEach { option ->
            CocoFilterChip(
                libelle = TextesNotifications.libelle(option),
                choisi = option == choix,
                onClick = { onChoix(option) },
                modifier = Modifier.semantics { role = Role.RadioButton },
            )
        }
    }
    // Le téléphone montre tout sur l'écran verrouillé : l'appli cache elle-même, mais ne peut pas
    // toujours remettre le message au déverrouillage. Le réglage du téléphone, lui, le fait.
    val context = LocalContext.current
    var systemeMasque by remember { mutableStateOf(NotificationsVerrou.systemeMasqueContenu(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { systemeMasque = NotificationsVerrou.systemeMasqueContenu(context) }
    if (choix != EcranVerrouille.Complet && !systemeMasque) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = TextesNotifications.MASQUER_TELEPHONE,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            CocoAide(TextesNotifications.MASQUER_TELEPHONE, TextesNotifications.AIDE_MASQUER_TELEPHONE)
        }
        CocoButton(
            texte = "Régler le téléphone",
            onClick = { ouvrirReglageEcranVerrouille(context) },
            style = CocoButtonStyle.Contour,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Les notifications de l'écran verrouillé dans les réglages d'Android, sinon les réglages. */
private fun ouvrirReglageEcranVerrouille(context: android.content.Context) {
    val essais = listOf(Intent("android.settings.LOCK_SCREEN_SETTINGS"), Intent("android.settings.NOTIFICATION_SETTINGS"), Intent(Settings.ACTION_SETTINGS))
    for (intention in essais) {
        try {
            context.startActivity(intention.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (e: android.content.ActivityNotFoundException) {
            // Écran absent chez ce fabricant : le suivant.
        }
    }
}

/** La plage « ne pas déranger Cocooning » (EF-NTF-05) : un interrupteur, puis ses deux heures. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlageNePasDeranger(silence: PlageSilence, onSilence: ((PlageSilence) -> PlageSilence) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CocoLigneInterrupteur(
            libelle = TextesNotifications.NE_PAS_DERANGER,
            actif = silence.active,
            onChange = { oui -> onSilence { it.copy(active = oui) } },
            modifier = Modifier.weight(1f),
        )
        CocoAide(TextesNotifications.NE_PAS_DERANGER, TextesNotifications.AIDE_SILENCE)
    }
    if (silence.active) {
        // L'une sous l'autre quand la police ne les laisse plus tenir côte à côte.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Dimens.Space3),
            verticalArrangement = Arrangement.spacedBy(Dimens.Space2),
        ) {
            CocoBoutonHeure(
                nom = "Début de la plage",
                minutes = silence.debut,
                onChoisie = { m -> onSilence { it.copy(debut = m) } },
                prefixe = "De",
            )
            CocoBoutonHeure(
                nom = "Fin de la plage",
                minutes = silence.fin,
                onChoisie = { m -> onSilence { it.copy(fin = m) } },
                prefixe = "À",
            )
        }
    }
}

/**
 * Réglages > S.O.S : les vérifications du téléphone, relues au retour (EF-ONB-16), puis
 * [complements], fournis par l'appli (numéro du partenaire, alerte d'essai, réception des alertes).
 */
@Composable
fun SosReglagesRoute(
    viewModel: ReglagesViewModel,
    verificateur: VerificateurSos,
    onRetour: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
    complements: @Composable () -> Unit = {},
) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    PageReglages(modifier, margeBas) {
        EnTeteReglages("S.O.S", TextesConfiguration.explication(EtapeConfiguration.Sos, null), onRetour)
        ListeVerificationsSos(
            applicables = verificateur.applicables,
            manquantes = etat.sosManquantes,
            verificateur = verificateur,
            onRelire = viewModel::relireSos,
        )
        complements()
    }
}

/** Réglages > Verrouillage (EF-CPT-07) : [contenu] fourni par l'appli (module du verrou). */
@Composable
fun VerrouReglagesRoute(
    onRetour: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
    contenu: @Composable () -> Unit,
) {
    PageReglages(modifier, margeBas) {
        EnTeteReglages("Verrouillage", null, onRetour)
        contenu()
    }
}

/**
 * Réglages > Captures d'écran (ENF-SEC-08) : bloquées par défaut sur les écrans du cycle. Les
 * coupe le temps d'une capture pour l'assistance, par exemple.
 */
@Composable
fun CapturesReglagesRoute(
    viewModel: ReglagesViewModel,
    onRetour: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    EcranCaptures(etat.captures, viewModel::bloquerCapturesCycle, onRetour, modifier, margeBas)
}

@Composable
fun EcranCaptures(
    captures: ReglagesCaptures,
    onBloquerCycle: (Boolean) -> Unit,
    onRetour: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    PageReglages(modifier, margeBas) {
        EnTeteReglages(TextesCaptures.TITRE, null, onRetour)
        Row(verticalAlignment = Alignment.CenterVertically) {
            CocoLigneInterrupteur(
                libelle = TextesCaptures.BLOQUER_CYCLE,
                detail = TextesCaptures.DETAIL_CYCLE,
                actif = captures.bloquerCycle,
                onChange = onBloquerCycle,
                modifier = Modifier.weight(1f),
            )
            CocoAide(titre = TextesCaptures.TITRE, paragraphes = TextesCaptures.AIDE)
        }
    }
}

@Composable
private fun PageReglages(modifier: Modifier, margeBas: PaddingValues, contenu: @Composable () -> Unit) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(margeBas)
            .padding(horizontal = Dimens.Space5, vertical = Dimens.Space6),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space3),
    ) { contenu() }
}

/**
 * Carte de l'accueil (EF-ONB-16 et 17) : « Terminer la configuration » tant que le récapitulatif
 * n'est pas validé, puis « Le S.O.S n'est pas prêt » tant qu'une vérification manque. Rien sinon.
 */
@Composable
fun CartesConfigurationRoute(
    viewModel: ReglagesViewModel,
    onReprendre: () -> Unit,
    onSos: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.relireSos() }
    if (!etat.charge) return
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
        // Une carte à la fois : la configuration contient déjà l'étape S.O.S.
        if (etat.carteConfiguration && etat.restantes > 0) {
            CarteTerminerConfiguration(etat.restantes, onReprendre)
        } else if (etat.sosManquantes.isNotEmpty()) {
            CarteSosPasPret(etat.sosManquantes.size, onSos)
        }
    }
}

@Composable
fun CarteTerminerConfiguration(restantes: Int, onReprendre: () -> Unit, modifier: Modifier = Modifier) {
    CocoCard(titre = "Terminer la configuration", icone = CocoIcons.Coche, modifier = modifier.fillMaxWidth()) {
        Text(TextesConfiguration.restantes(restantes), style = MaterialTheme.typography.bodyMedium)
        CocoButton(texte = "Reprendre", onClick = onReprendre, style = CocoButtonStyle.Tonal, compact = true)
    }
}

@Composable
fun CarteSosPasPret(manquantes: Int, onSos: () -> Unit, modifier: Modifier = Modifier) {
    CocoCard(titre = "Le S.O.S n'est pas prêt", icone = CocoIcons.Alerte, modifier = modifier.fillMaxWidth()) {
        Text(
            "Une alerte pourrait ne pas sonner sur ce téléphone.",
            style = MaterialTheme.typography.bodyMedium,
        )
        CocoButton(texte = "Régler", onClick = onSos, style = CocoButtonStyle.Tonal, compact = true)
    }
}

@CocoPreviews
@Composable
private fun ReglagesPreview() {
    CocooningTheme {
        EcranReglages(
            ReglagesUi(charge = true, restantes = 2, modeCycle = ModeCycle.SuiviPersonnel, partenaire = "Yassine", sosManquantes = setOf(VerificationSos.Batterie)),
            ActionsReglages(),
        )
    }
}

@CocoPreviews
@Composable
private fun CapturesPreview() {
    CocooningTheme {
        EcranCaptures(ReglagesCaptures(), onBloquerCycle = {}, onRetour = {})
    }
}

@CocoPreviews
@Composable
private fun CartesAccueilPreview() {
    CocooningTheme {
        Column(Modifier.padding(Dimens.Space5), verticalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
            CarteTerminerConfiguration(3, onReprendre = {})
            CarteSosPasPret(2, onSos = {})
        }
    }
}
