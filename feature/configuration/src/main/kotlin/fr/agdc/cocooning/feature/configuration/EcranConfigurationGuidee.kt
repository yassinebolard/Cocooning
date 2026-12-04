package fr.agdc.cocooning.feature.configuration

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.agdc.cocooning.core.profil.AlertesCycle
import fr.agdc.cocooning.core.profil.EtapeConfiguration
import fr.agdc.cocooning.core.profil.ReglagesNotifications
import fr.agdc.cocooning.core.profil.ReglagesPartageCycle
import fr.agdc.cocooning.core.profil.Sexe
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.CocoButtonStyle
import fr.agdc.cocooning.designsystem.components.CocoCard
import fr.agdc.cocooning.designsystem.components.LoadingState
import fr.agdc.cocooning.designsystem.icons.CocoIcons

/**
 * La configuration guidée, branchée à son [ConfigurationGuideeViewModel].
 *
 * @param onFin « Plus tard » ou récapitulatif validé.
 * @param onRetourPremiere retour système depuis la première étape : nul pour le traiter comme « Plus tard ».
 * @param partageCycle les réglages du partage du cycle (EF-CYC-12), fournis par l'appli : le même
 *   composant que l'écran de partage, pas une copie.
 * @param alertesCycle les alertes sur le cycle de la partenaire, fournies par l'appli de même.
 * @param contactSos le choix du contact du partenaire, sous les vérifications du S.O.S.
 * @param sauvegarde l'écran de création de la sauvegarde, fourni par l'appli.
 * @param verrou les réglages du verrou de l'appli (EF-CPT-07), fournis par l'appli.
 */
@Composable
fun ConfigurationGuideeRoute(
    viewModel: ConfigurationGuideeViewModel,
    verificateur: VerificateurSos,
    onFin: (FinConfiguration) -> Unit,
    partageCycle: @Composable () -> Unit,
    alertesCycle: @Composable () -> Unit,
    sauvegarde: @Composable (onTermine: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
    onRetourPremiere: (() -> Unit)? = null,
    contactSos: @Composable () -> Unit = {},
    verrou: @Composable () -> Unit = {},
) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    var sousEcranSauvegarde by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(etat.fin) { etat.fin?.let(onFin) }

    if (sousEcranSauvegarde) {
        BackHandler { sousEcranSauvegarde = false }
        sauvegarde { sousEcranSauvegarde = false }
        return
    }

    BackHandler { if (!viewModel.retour()) onRetourPremiere?.invoke() ?: viewModel.plusTard() }

    EcranConfigurationGuidee(
        etat = etat,
        actions = ActionsConfiguration(
            onContinuer = viewModel::continuer,
            onRetour = { if (!viewModel.retour()) onRetourPremiere?.invoke() ?: viewModel.plusTard() },
            onPlusTard = viewModel::plusTard,
            onModifier = viewModel::modifier,
            onTerminer = viewModel::terminer,
            onMessages = viewModel::notifierMessages,
            onHumeur = viewModel::notifierHumeur,
            onCalendrier = viewModel::notifierCalendrier,
            onNotes = viewModel::notifierNotes,
            onSauvegarder = { sousEcranSauvegarde = true },
        ),
        modifier = modifier,
        margeBas = margeBas,
        partageCycle = partageCycle,
        alertesCycle = alertesCycle,
        sos = {
            ListeVerificationsSos(
                applicables = verificateur.applicables,
                manquantes = etat.sosManquantes,
                verificateur = verificateur,
                onRelire = viewModel::relireSos,
            )
            // Le contact du partenaire pour « Appeler » et le SMS de secours, fourni par l'appli.
            contactSos()
        },
        verrou = verrou,
    )
}

data class ActionsConfiguration(
    val onContinuer: () -> Unit = {},
    val onRetour: () -> Unit = {},
    val onPlusTard: () -> Unit = {},
    val onModifier: (EtapeConfiguration) -> Unit = {},
    val onTerminer: (ouvrirCycle: Boolean) -> Unit = {},
    val onMessages: (Boolean) -> Unit = {},
    val onHumeur: (Boolean) -> Unit = {},
    val onCalendrier: (Boolean) -> Unit = {},
    val onNotes: (Boolean) -> Unit = {},
    val onSauvegarder: () -> Unit = {},
)

/** La configuration sans état : tout ce qu'elle affiche vient de [etat]. */
@Composable
fun EcranConfigurationGuidee(
    etat: ConfigurationUi,
    actions: ActionsConfiguration,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
    partageCycle: @Composable () -> Unit = {},
    alertesCycle: @Composable () -> Unit = {},
    sos: @Composable () -> Unit = {},
    verrou: @Composable () -> Unit = {},
) {
    if (!etat.charge) {
        LoadingState(modifier.padding(Dimens.Space5))
        return
    }
    val ecran = etat.ecran
    // Une clé par écran : le défilement repart du haut, et TalkBack annonce le nouveau titre de volet.
    key(ecran) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .semantics { paneTitle = TextesConfiguration.annonce(etat.numero, etat.total, ecran) }
                .verticalScroll(rememberScrollState())
                .padding(margeBas)
                .padding(horizontal = Dimens.Space5, vertical = Dimens.Space6),
            verticalArrangement = Arrangement.spacedBy(Dimens.Space4),
        ) {
            if (ecran == null) {
                Recapitulatif(etat, actions)
            } else {
                Progression(etat.numero, etat.total, ecran)
                EnTeteEtape(TextesConfiguration.titre(ecran, etat.partenaire), TextesConfiguration.explication(ecran, etat.partenaire))
                when (ecran) {
                    EtapeConfiguration.Notifications -> ReglagesNotificationsContenu(
                        reglages = etat.notifications,
                        onMessages = actions.onMessages,
                        onHumeur = actions.onHumeur,
                        onCalendrier = actions.onCalendrier,
                        onNotes = actions.onNotes,
                    )
                    EtapeConfiguration.PartageCycle -> partageCycle()
                    EtapeConfiguration.AlertesCycle -> alertesCycle()
                    EtapeConfiguration.Sos -> {
                        sos()
                    }
                    EtapeConfiguration.Verrou -> verrou()
                    EtapeConfiguration.Sauvegarde -> EtapeSauvegarde(etat.sauvegardeFaite, actions)
                }
                Boutons(etat, actions)
            }
        }
    }
}

@Composable
private fun Progression(numero: Int, total: Int, ecran: EtapeConfiguration) {
    val annonce = TextesConfiguration.annonce(numero, total, ecran)
    Column(
        verticalArrangement = Arrangement.spacedBy(Dimens.Space2),
        modifier = Modifier.clearAndSetSemantics { contentDescription = annonce },
    ) {
        Text(
            text = "Étape $numero sur $total",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LinearProgressIndicator(
            progress = { numero.toFloat() / total.coerceAtLeast(1) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun EnTeteEtape(titre: String, explication: String) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
        Text(
            text = titre,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        Text(text = explication, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Texte(texte: String) {
    Text(texte, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun EtapeSauvegarde(faite: Boolean, actions: ActionsConfiguration) {
    if (faite) {
        CocoCard(titre = "Sauvegarde faite", icone = CocoIcons.Cadenas, tonale = true, modifier = Modifier.fillMaxWidth()) {
            Text("Garde bien ta phrase : elle seule ouvre le fichier.", style = MaterialTheme.typography.bodyMedium)
        }
    } else {
        CocoButton(
            texte = "Créer ma sauvegarde",
            onClick = actions.onSauvegarder,
            style = CocoButtonStyle.Tonal,
            icone = CocoIcons.Fichier,
            modifier = Modifier.fillMaxWidth(),
        )
        Texte("Facultatif : l'accueil te le rappellera.")
    }
}

/** « Continuer » d'abord, puis « Retour » et « Plus tard » : les boutons défilent avec le contenu, jamais cachés à 200 %. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Boutons(etat: ConfigurationUi, actions: ActionsConfiguration) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space2), modifier = Modifier.padding(top = Dimens.Space3)) {
        CocoButton(
            texte = if (etat.depuisRecap) "Revenir au récapitulatif" else "Continuer",
            onClick = actions.onContinuer,
            modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
            if (etat.numero > 1 || etat.depuisRecap) {
                CocoButton(texte = "Retour", onClick = actions.onRetour, style = CocoButtonStyle.Texte)
            }
            if (!etat.depuisRecap) {
                CocoButton(texte = "Plus tard", onClick = actions.onPlusTard, style = CocoButtonStyle.Texte)
            }
        }
    }
}

/** Une ligne par thème, en mots simples, avec « Modifier » (EF-ONB-18). */
@Composable
private fun ColumnScope.Recapitulatif(etat: ConfigurationUi, actions: ActionsConfiguration) {
    EnTeteEtape("Tes réglages", "Modifiables plus tard dans Réglages.")
    etat.etapes.forEach { etape ->
        CocoCard(titre = TextesConfiguration.theme(etape), modifier = Modifier.fillMaxWidth()) {
            Text(resume(etape, etat), style = MaterialTheme.typography.bodyMedium)
            CocoButton(
                texte = "Modifier",
                onClick = { actions.onModifier(etape) },
                style = CocoButtonStyle.Texte,
                compact = true,
                modifier = Modifier.semantics { contentDescription = "Modifier : ${TextesConfiguration.theme(etape)}" },
            )
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space2), modifier = Modifier.padding(top = Dimens.Space3)) {
        if (etat.proposerCycle) {
            CocoButton(
                texte = "Commencer mon suivi",
                onClick = { actions.onTerminer(true) },
                icone = CocoIcons.Goutte,
                modifier = Modifier.fillMaxWidth(),
            )
            CocoButton(
                texte = "Aller à l'accueil",
                onClick = { actions.onTerminer(false) },
                style = CocoButtonStyle.Contour,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            CocoButton(texte = "Terminer", onClick = { actions.onTerminer(false) }, modifier = Modifier.fillMaxWidth())
        }
        CocoButton(texte = "Retour", onClick = actions.onRetour, style = CocoButtonStyle.Texte)
    }
}

internal fun resume(etape: EtapeConfiguration, etat: ConfigurationUi): String = when (etape) {
    EtapeConfiguration.Notifications -> TextesConfiguration.notifications(etat.notifications)
    EtapeConfiguration.PartageCycle -> TextesConfiguration.partage(etat.partage, etat.partenaire)
    EtapeConfiguration.AlertesCycle -> TextesConfiguration.alertes(etat.alertes)
    EtapeConfiguration.Sos -> TextesConfiguration.sos(etat.sosManquantes.size + etat.sosMarqueRestants)
    EtapeConfiguration.Verrou -> etat.verrou
    EtapeConfiguration.Sauvegarde -> TextesConfiguration.sauvegarde(etat.sauvegardeFaite)
}

private val apercuEtapes = listOf(
    EtapeConfiguration.Notifications,
    EtapeConfiguration.PartageCycle,
    EtapeConfiguration.Sos,
    EtapeConfiguration.Sauvegarde,
)

@CocoPreviews
@Composable
private fun EtapeNotificationsPreview() {
    CocooningTheme {
        EcranConfigurationGuidee(
            ConfigurationUi(charge = true, etapes = apercuEtapes, ecran = EtapeConfiguration.Notifications, partenaire = "Yassine"),
            ActionsConfiguration(),
        )
    }
}

@CocoPreviews
@Composable
private fun RecapitulatifPreview() {
    CocooningTheme {
        EcranConfigurationGuidee(
            ConfigurationUi(
                charge = true,
                etapes = apercuEtapes,
                ecran = null,
                sexe = Sexe.Femme,
                partenaire = "Yassine",
                notifications = ReglagesNotifications(humeur = false),
                alertes = AlertesCycle(),
                partage = ReglagesPartageCycle(phase = true, regles = true),
                sosManquantes = setOf(VerificationSos.NePasDeranger),
                apresParcours = true,
            ),
            ActionsConfiguration(),
        )
    }
}
