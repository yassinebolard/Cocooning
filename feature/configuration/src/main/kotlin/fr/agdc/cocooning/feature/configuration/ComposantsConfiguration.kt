package fr.agdc.cocooning.feature.configuration

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import fr.agdc.cocooning.core.profil.ReglagesNotifications
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.CocoAide
import fr.agdc.cocooning.designsystem.components.CocoButtonStyle
import fr.agdc.cocooning.designsystem.components.CocoCard
import fr.agdc.cocooning.designsystem.components.CocoIconButton
import fr.agdc.cocooning.designsystem.components.CocoLigneInterrupteur
import fr.agdc.cocooning.designsystem.icons.CocoIcons

/**
 * Les types de notifications, un interrupteur chacun (EF-NTF-04, EF-ONB-13). Le même bloc sert à
 * la configuration guidée et à Réglages > Notifications : un seul réglage, deux endroits. Les
 * explications sont derrière le « ? » de l'écran des réglages.
 */
@Composable
fun ReglagesNotificationsContenu(
    reglages: ReglagesNotifications,
    onMessages: (Boolean) -> Unit,
    onHumeur: (Boolean) -> Unit,
    onCalendrier: (Boolean) -> Unit,
    onNotes: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    /** Interrupteur « Réactions », sous Messages ; absent de la configuration guidée. */
    onReactions: ((Boolean) -> Unit)? = null,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
        CocoLigneInterrupteur(libelle = "Messages", actif = reglages.messages, onChange = onMessages)
        if (onReactions != null) {
            CocoLigneInterrupteur(libelle = "Réactions", actif = reglages.reactions, onChange = onReactions)
        }
        CocoLigneInterrupteur(libelle = "Humeur et besoins", actif = reglages.humeur, onChange = onHumeur)
        CocoLigneInterrupteur(libelle = "Calendrier", actif = reglages.calendrier, onChange = onCalendrier)
        CocoLigneInterrupteur(libelle = "Notes", actif = reglages.notes, onChange = onNotes)
    }
}

/**
 * Les vérifications du S.O.S (EF-ONB-16), chacune avec son état et le bouton qui ouvre le bon
 * réglage d'Android, puis les réglages du fabricant à cocher (ADR 0001, point 4). L'état est relu
 * à chaque retour dans l'appli et à chaque case cochée ([onRelire]).
 */
@Composable
fun ListeVerificationsSos(
    applicables: List<VerificationSos>,
    manquantes: Set<VerificationSos>,
    verificateur: VerificateurSos,
    onRelire: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { onRelire() }
    // La position se demande d'abord par la boîte de dialogue d'Android ; refusée, par la fiche de l'appli.
    var positionDemandee by rememberSaveable { mutableStateOf(false) }
    val demandePosition = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        positionDemandee = true
        onRelire()
    }
    val ouvrir: (Intent) -> Unit = { intention ->
        try {
            context.startActivity(intention)
        } catch (e: ActivityNotFoundException) {
            // Réglage absent chez ce fabricant : la fiche de l'appli, où tout se retrouve.
            context.startActivity(VerificateurSosAndroid.ficheAppli(context))
        }
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
        applicables.forEach { verification ->
            LigneVerification(
                verification = verification,
                faite = verification !in manquantes,
                onRegler = {
                    val reglage = verificateur.reglage(verification)
                    when {
                        reglage != null -> ouvrir(reglage)
                        !positionDemandee -> demandePosition.launch(
                            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                        )
                        else -> ouvrir(VerificateurSosAndroid.ficheAppli(context))
                    }
                },
            )
        }
        ReglagesMarqueSos(verificateur, onRelire)
    }
}

/**
 * Les réglages du fabricant : Android ne dit pas s'ils sont faits, alors chaque ligne a sa case.
 * Le bouton ouvre l'écran le plus précis qui existe sur ce téléphone, sinon la fiche de l'appli.
 */
@Composable
private fun ReglagesMarqueSos(verificateur: VerificateurSos, onRelire: () -> Unit) {
    val reglages = verificateur.reglagesMarque
    if (reglages.isEmpty()) return
    val context = LocalContext.current
    var faits by remember { mutableStateOf(verificateur.confirmes()) }
    val titre = TextesSosMarque.titre(verificateur.marque)
    Row(verticalAlignment = Alignment.CenterVertically) {
        TitreSectionReglages(titre, Modifier.weight(1f))
        CocoAide(titre, TextesSosMarque.AIDE)
    }
    reglages.forEach { reglage ->
        val intentions = verificateur.intentions(reglage)
        LigneReglageMarque(
            reglage = reglage,
            fait = reglage.id in faits,
            onOuvrir = if (intentions.isEmpty()) null else ({ ouvrirPremier(context, intentions) }),
            onFait = { oui ->
                verificateur.confirmer(reglage.id, oui)
                faits = verificateur.confirmes()
                onRelire()
            },
        )
    }
}

/** Essaie chaque écran dans l'ordre : un écran de fabricant peut manquer ou refuser de s'ouvrir. */
private fun ouvrirPremier(context: android.content.Context, intentions: List<Intent>) {
    for (intention in intentions) {
        try {
            context.startActivity(intention.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (e: ActivityNotFoundException) {
            // Absent sur cette version : le suivant.
        } catch (e: SecurityException) {
            // Écran du fabricant fermé aux autres applis : le suivant.
        }
    }
    context.startActivity(VerificateurSosAndroid.ficheAppli(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LigneReglageMarque(reglage: ReglageMarque, fait: Boolean, onOuvrir: (() -> Unit)?, onFait: (Boolean) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    CocoCard(modifier = Modifier.fillMaxWidth(), tonale = fait) {
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
                Icon(
                    imageVector = if (fait) CocoIcons.Coche else image(reglage.icone),
                    contentDescription = null,
                    tint = if (fait) scheme.primary else scheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp),
                )
                Text(
                    text = reglage.libelle,
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                CocoAide(reglage.libelle, reglage.etapes)
            }
            // Bouton et case l'un sous l'autre quand le texte grossi ne les laisse plus tenir côte à côte.
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Dimens.Space3),
                verticalArrangement = Arrangement.spacedBy(Dimens.Space2),
            ) {
                if (onOuvrir != null && !fait) {
                    CocoButton(texte = "Ouvrir", onClick = onOuvrir, style = CocoButtonStyle.Tonal, compact = true)
                }
                CocoLigneInterrupteur(
                    libelle = "Fait",
                    actif = fait,
                    onChange = onFait,
                    // TalkBack : « Démarrage auto, fait » plutôt qu'un « Fait » isolé.
                    modifier = Modifier.semantics { contentDescription = "${reglage.libelle}, fait" },
                )
            }
        }
    }
}

private fun image(icone: IconeReglage): ImageVector = when (icone) {
    IconeReglage.Batterie -> CocoIcons.Batterie
    IconeReglage.Demarrage -> CocoIcons.Eclair
    IconeReglage.Cloche -> CocoIcons.Cloche
    IconeReglage.Alarme -> CocoIcons.Alerte
    IconeReglage.Cadenas -> CocoIcons.Cadenas
    IconeReglage.Ecran -> CocoIcons.Telephone
}

@Composable
private fun LigneVerification(verification: VerificationSos, faite: Boolean, onRegler: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    CocoCard(modifier = Modifier.fillMaxWidth(), tonale = faite) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
            Icon(
                imageVector = if (faite) CocoIcons.Coche else CocoIcons.Alerte,
                contentDescription = null,
                tint = if (faite) scheme.primary else scheme.error,
                modifier = Modifier.padding(top = 2.dp).size(24.dp),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.Space1)) {
                Text(verification.libelle, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                Text(verification.explication, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                Text(
                    text = if (faite) "Fait" else "À régler",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (faite) scheme.primary else scheme.error,
                )
                if (!faite) {
                    CocoButton(
                        texte = "Régler",
                        onClick = onRegler,
                        style = CocoButtonStyle.Tonal,
                        compact = true,
                    )
                }
            }
        }
    }
}

/** Titre d'une page de Réglages, avec le bouton pour revenir. */
@Composable
internal fun EnTeteReglages(
    titre: String,
    sousTitre: String?,
    onRetour: (() -> Unit)?,
    /** Bouton « ? » à droite du titre. */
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

/** Titre de section, lu comme un titre par TalkBack. */
@Composable
internal fun TitreSectionReglages(texte: String, modifier: Modifier = Modifier) {
    Text(
        text = texte,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = modifier
            .padding(top = Dimens.Space3)
            .semantics { heading() },
    )
}

@CocoPreviews
@Composable
private fun ReglagesNotificationsPreview() {
    CocooningTheme {
        Column(Modifier.padding(Dimens.Space5)) {
            ReglagesNotificationsContenu(ReglagesNotifications(humeur = false), onMessages = {}, onHumeur = {}, onCalendrier = {}, onNotes = {})
        }
    }
}

@CocoPreviews
@Composable
private fun LignesVerificationPreview() {
    CocooningTheme {
        Column(Modifier.padding(Dimens.Space5), verticalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
            LigneVerification(VerificationSos.Notifications, faite = true, onRegler = {})
            LigneVerification(VerificationSos.NePasDeranger, faite = false, onRegler = {})
            val reglages = CatalogueReglagesMarque.pour(MarqueTelephone.depuis("OPPO", "OPPO"))
            LigneReglageMarque(reglages[0], fait = false, onOuvrir = {}, onFait = {})
            LigneReglageMarque(reglages[2], fait = true, onOuvrir = null, onFait = {})
        }
    }
}
