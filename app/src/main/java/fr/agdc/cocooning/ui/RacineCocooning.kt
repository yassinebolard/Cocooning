package fr.agdc.cocooning.ui

import fr.agdc.cocooning.designsystem.Dimens
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import fr.agdc.cocooning.di.ConteneurApp
import fr.agdc.cocooning.feature.configuration.ConfigurationGuideeRoute
import fr.agdc.cocooning.feature.configuration.ConfigurationGuideeViewModel
import fr.agdc.cocooning.feature.configuration.FinConfiguration
import fr.agdc.cocooning.feature.donnees.EcranConfidentialite
import fr.agdc.cocooning.feature.sos.CodeAnnulationSos
import fr.agdc.cocooning.feature.verrou.ReglagesVerrouContenu
import fr.agdc.cocooning.feature.sos.ContactPartenaireSos
import fr.agdc.cocooning.feature.messages.CodeSecuriteRoute
import fr.agdc.cocooning.feature.messages.CodeSecuriteViewModel
import fr.agdc.cocooning.feature.parcours.ParcoursRoute
import fr.agdc.cocooning.feature.parcours.ParcoursViewModel
import fr.agdc.cocooning.feature.parcours.introduction.Introduction
import fr.agdc.cocooning.feature.sauvegarde.EcranBienvenue
import fr.agdc.cocooning.feature.sauvegarde.ExportRoute
import fr.agdc.cocooning.feature.sauvegarde.ModePhrase
import fr.agdc.cocooning.feature.sauvegarde.ExportViewModel
import fr.agdc.cocooning.feature.sauvegarde.RestaurationRoute
import fr.agdc.cocooning.feature.sauvegarde.RestaurationViewModel
import kotlinx.coroutines.flow.first

/** Ce que le démarrage a décidé d'afficher. */
private enum class Depart { Bienvenue, Parcours, Configuration, Appli }

/**
 * Premier écran : l'introduction animée puis l'accueil du premier lancement (commencer, ou restaurer une sauvegarde,
 * EF-CPT-08), le parcours (EF-ONB-01), puis l'application. Un téléphone qui a déjà des données va
 * droit à l'application ; s'il vient d'une version sans profil, il passe d'abord par le parcours,
 * qui saute alors la création de l'espace.
 *
 * Rien n'ouvre les bases avant la fin du premier lancement : la restauration peut donc remplacer
 * leurs fichiers sans fermer Room.
 *
 * @param onRedemarrer relance l'appli une fois la sauvegarde restaurée.
 */
@Composable
fun RacineCocooning(conteneur: ConteneurApp, onRedemarrer: () -> Unit) {
    val dependances = conteneur.dependancesSauvegarde
    // Décidé une fois au démarrage, sans suivre les préférences ensuite : une restauration remet en
    // place celles de l'ancien téléphone, qui disent « premier lancement terminé », et l'appli ne
    // doit pas basculer sur l'accueil avant d'avoir redémarré.
    var depart by rememberSaveable { mutableStateOf<Depart?>(null) }
    var ouvrirCycle by rememberSaveable { mutableStateOf(false) }
    var apresParcours by rememberSaveable { mutableStateOf(false) }
    // L'introduction : avant l'accueil du premier lancement, puis à la demande depuis Réglages.
    var introductionVue by rememberSaveable { mutableStateOf(false) }
    var revoirIntroduction by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (depart == null) {
            val profils = conteneur.profils.lire()
            depart = when {
                // Parcours commencé puis appli fermée : il reprend à la même étape (EF-ONB-01).
                profils.parcours != null -> Depart.Parcours
                !dependances.suivi.premierLancementTermine.first() -> Depart.Bienvenue
                profils.moi == null -> Depart.Parcours
                // Appli fermée en pleine configuration guidée : elle reprend à la même étape (EF-ONB-17).
                profils.configuration?.ouverte == true -> Depart.Configuration
                else -> Depart.Appli
            }
        }
    }
    when (depart) {
        // Lecture des préférences, quelques millisecondes : fond uni, sans clignotement.
        null -> Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {}
        Depart.Appli -> Box(Modifier.fillMaxSize()) {
            CocooningApp(conteneur, ouvrirCycle = ouvrirCycle, onIntroduction = { revoirIntroduction = true })
            if (revoirIntroduction) {
                BackHandler { revoirIntroduction = false }
                Introduction(onTerminee = { revoirIntroduction = false }, libelleFin = "Fermer")
            }
        }
        Depart.Configuration -> ConfigurationPleinEcran(
            conteneur = conteneur,
            apresParcours = apresParcours,
            onFin = { fin ->
                ouvrirCycle = (fin as? FinConfiguration.Terminee)?.ouvrirCycle == true
                depart = Depart.Appli
            },
        )
        Depart.Bienvenue -> if (!introductionVue) {
            Introduction(onTerminee = { introductionVue = true })
        } else {
            PremierLancement(
                conteneur = conteneur,
                commencerParLeParcours = false,
                onTermine = {
                    apresParcours = true
                    depart = Depart.Configuration
                },
                onRedemarrer = onRedemarrer,
            )
        }
        Depart.Parcours -> PremierLancement(
            conteneur = conteneur,
            commencerParLeParcours = true,
            // La configuration guidée suit le parcours (EF-ONB-11).
            onTermine = {
                apresParcours = true
                depart = Depart.Configuration
            },
            onRedemarrer = onRedemarrer,
        )
    }
}

@Composable
private fun PremierLancement(
    conteneur: ConteneurApp,
    commencerParLeParcours: Boolean,
    onTermine: (ouvrirCycle: Boolean) -> Unit,
    onRedemarrer: () -> Unit,
) {
    val dependances = conteneur.dependancesSauvegarde
    var ecran by rememberSaveable { mutableStateOf(if (commencerParLeParcours) ECRAN_PARCOURS else ECRAN_BIENVENUE) }
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
            when (ecran) {
                ECRAN_RESTAURATION -> {
                    val vm: RestaurationViewModel = viewModel(factory = RestaurationViewModel.fabrique(dependances))
                    RestaurationRoute(
                        viewModel = vm,
                        onRetour = { ecran = ECRAN_BIENVENUE },
                        onRedemarrer = onRedemarrer,
                        serveurDisponible = dependances.serveur != null,
                    )
                }
                ECRAN_PARCOURS -> {
                    val vm: ParcoursViewModel = viewModel(factory = ParcoursViewModel.fabrique(conteneur.dependancesParcours))
                    val prenomPartenaire by conteneur.prenomPartenaire.collectAsStateWithLifecycle(initialValue = "ton partenaire")
                    ParcoursRoute(
                        viewModel = vm,
                        onTermine = onTermine,
                        onRetourBienvenue = { if (!commencerParLeParcours) ecran = ECRAN_BIENVENUE },
                        codeSecurite = { retour ->
                            val code: CodeSecuriteViewModel = viewModel(factory = CodeSecuriteViewModel.fabrique(conteneur.messagerie))
                            CodeSecuriteRoute(viewModel = code, prenomPartenaire = prenomPartenaire, onRetour = retour)
                        },
                        sauvegarde = { termine ->
                            val export: ExportViewModel = viewModel(factory = ExportViewModel.fabrique(dependances, ModePhrase.Automatique))
                            ExportRoute(viewModel = export, onTermine = termine, onRetour = termine)
                        },
                    )
                }
                ECRAN_CONFIDENTIALITE -> {
                    BackHandler { ecran = ECRAN_BIENVENUE }
                    EcranConfidentialite(onRetour = { ecran = ECRAN_BIENVENUE })
                }
                else -> EcranBienvenue(
                    onCommencer = { ecran = ECRAN_PARCOURS },
                    onRestaurer = { ecran = ECRAN_RESTAURATION },
                    onConfidentialite = { ecran = ECRAN_CONFIDENTIALITE },
                )
            }
        }
    }
}

/**
 * La configuration guidée juste après le parcours, ou reprise au démarrage, en plein écran : pas
 * encore de barre de navigation, une seule décision à l'écran (EF-ONB-11).
 */
@Composable
private fun ConfigurationPleinEcran(conteneur: ConteneurApp, apresParcours: Boolean, onFin: (FinConfiguration) -> Unit) {
    val dependances = conteneur.dependancesConfiguration
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
            val vm: ConfigurationGuideeViewModel =
                viewModel(factory = ConfigurationGuideeViewModel.fabrique(dependances, apresParcours = apresParcours))
            ConfigurationGuideeRoute(
                viewModel = vm,
                verificateur = dependances.sos,
                onFin = onFin,
                partageCycle = { PartageCycleIntegre(conteneur) },
                alertesCycle = { AlertesCycleIntegrees(conteneur) },
                contactSos = {
                    Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space4)) {
                        ContactPartenaireSos(conteneur.sos)
                        CodeAnnulationSos(conteneur.sos)
                    }
                },
                verrou = { ReglagesVerrouContenu(conteneur.verrou) },
                sauvegarde = { termine ->
                    val export: ExportViewModel = viewModel(factory = ExportViewModel.fabrique(conteneur.dependancesSauvegarde, ModePhrase.Automatique))
                    ExportRoute(viewModel = export, onTermine = termine, onRetour = termine)
                },
            )
        }
    }
}

private const val ECRAN_BIENVENUE = "bienvenue"
private const val ECRAN_PARCOURS = "parcours"
private const val ECRAN_RESTAURATION = "restauration"
private const val ECRAN_CONFIDENTIALITE = "confidentialite"
