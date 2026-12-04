package fr.agdc.cocooning.feature.sauvegarde

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.EcranProtege
import fr.agdc.cocooning.designsystem.components.CocoAide
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.CocoButtonStyle
import fr.agdc.cocooning.designsystem.components.CocoLigneMenu
import fr.agdc.cocooning.designsystem.components.ErrorState
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Où mène l'écran Réglages > Sauvegarde. */
data class ActionsSauvegarde(
    val onActiver: () -> Unit = {},
    val onSauvegarder: () -> Unit = {},
    val onChangerPhrase: () -> Unit = {},
    val onArreter: () -> Unit = {},
    val onExporterFichier: () -> Unit = {},
    val onNouveauTelephone: () -> Unit = {},
    val onRetour: () -> Unit = {},
)

@Composable
fun SauvegardeRoute(
    viewModel: SauvegardeViewModel,
    onPhrase: () -> Unit,
    onExporterFichier: () -> Unit,
    onNouveauTelephone: () -> Unit,
    onRetour: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    EcranSauvegarde(
        etat = etat,
        actions = ActionsSauvegarde(
            onActiver = onPhrase,
            onSauvegarder = viewModel::sauvegarderMaintenant,
            onChangerPhrase = onPhrase,
            onArreter = viewModel::desactiver,
            onExporterFichier = onExporterFichier,
            onNouveauTelephone = onNouveauTelephone,
            onRetour = onRetour,
        ),
        modifier = modifier,
        margeBas = margeBas,
    )
}

/** Réglages > Sauvegarde (EF-CPT-08 et 09) : automatique, à la demande, fichier, nouveau téléphone. */
@Composable
fun EcranSauvegarde(
    etat: EtatEcranSauvegarde,
    actions: ActionsSauvegarde,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
    zone: ZoneId = ZoneId.systemDefault(),
    aujourdhui: LocalDate = LocalDate.now(zone),
) {
    PageSauvegarde(modifier, margeBas) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { EnTeteSauvegarde(titre = "Sauvegarde", onRetour = actions.onRetour, descriptionRetour = "Revenir") }
            CocoAide(titre = "Sauvegarde", paragraphes = AIDE_SAUVEGARDE)
        }
        if (etat.serveurDisponible) {
            Column {
                CocoLigneMenu(
                    icone = CocoIcons.Cadenas,
                    libelle = "Automatique",
                    valeur = TextesSauvegarde.etat(etat, aujourdhui, zone),
                    attention = !etat.active || etat.echec != null,
                    onClick = if (etat.active) actions.onChangerPhrase else actions.onActiver,
                )
                if (etat.active) {
                    CocoLigneMenu(CocoIcons.Coche, "Sauvegarder maintenant", actions.onSauvegarder, valeur = if (etat.enCours) "En cours…" else null)
                    CocoLigneMenu(CocoIcons.Effacer, "Arrêter", actions.onArreter)
                }
            }
            etat.message?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            if (!etat.active) {
                CocoButton(texte = "Activer", onClick = actions.onActiver, modifier = Modifier.fillMaxWidth())
            }
        }
        Column {
            if (etat.serveurDisponible) {
                CocoLigneMenu(CocoIcons.Telephone, "Nouveau téléphone", actions.onNouveauTelephone, valeur = "Par QR code")
            }
            CocoLigneMenu(CocoIcons.Fichier, "Exporter un fichier", actions.onExporterFichier)
        }
    }
}

internal object TextesSauvegarde {
    private val heure = DateTimeFormatter.ofPattern("HH:mm")

    fun etat(etat: EtatEcranSauvegarde, aujourdhui: LocalDate, zone: ZoneId): String = when {
        !etat.active -> "Arrêtée"
        etat.echec != null && etat.derniere == null -> "En attente du réseau"
        etat.derniere == null -> "Activée"
        else -> "Dernière : " + quand(etat.derniere, aujourdhui, zone) + if (etat.echec != null) ", en attente" else ""
    }

    /** « aujourd'hui, 03:12 », « hier, 03:12 », « 27 novembre 2026 ». */
    fun quand(instant: Instant, aujourdhui: LocalDate, zone: ZoneId): String {
        val moment = instant.atZone(zone)
        return when (moment.toLocalDate()) {
            aujourdhui -> "aujourd'hui, " + heure.format(moment)
            aujourdhui.minusDays(1) -> "hier, " + heure.format(moment)
            else -> dateLongue(moment.toLocalDate())
        }
    }
}

internal val AIDE_SAUVEGARDE = listOf(
    "Automatique : chaque jour, tes données partent chiffrées sur le serveur Cocooning, qui ne peut pas les lire. " +
        "Ta phrase suffit pour les retrouver sur un nouveau téléphone.",
    "Nouveau téléphone : si l'ancien marche encore, un QR code suffit, sans phrase.",
    "Exporter un fichier : une copie à ranger toi-même, protégée par une phrase.",
    "Les clés de la messagerie ne partent jamais : sur un nouveau téléphone, ton partenaire verra que le code " +
        "de sécurité a changé.",
)

@Composable
private fun PageSauvegarde(modifier: Modifier, margeBas: PaddingValues, contenu: @Composable () -> Unit) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(margeBas)
            .padding(horizontal = Dimens.Space5, vertical = Dimens.Space6),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space4),
    ) { contenu() }
}

// Transfert vers un nouveau téléphone, côté ancien téléphone

@Composable
fun TransfertRoute(viewModel: TransfertViewModel, onRetour: () -> Unit, modifier: Modifier = Modifier, margeBas: PaddingValues = PaddingValues()) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    // Le QR code porte la clé de toutes les données : jamais de capture d'écran (ENF-SEC-08).
    EcranProtege(actif = true)
    EcranTransfert(etat = etat, onReessayer = viewModel::preparer, onRetour = onRetour, modifier = modifier, margeBas = margeBas)
}

/** Ancien téléphone : QR code à scanner avec le nouveau (EF-CPT-09). */
@Composable
fun EcranTransfert(
    etat: EtatEcranTransfert,
    onReessayer: () -> Unit,
    onRetour: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    PageSauvegarde(modifier, margeBas) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { EnTeteSauvegarde(titre = "Nouveau téléphone", onRetour = onRetour, descriptionRetour = "Revenir") }
            CocoAide(titre = "Nouveau téléphone", paragraphes = AIDE_TRANSFERT)
        }
        when (etat) {
            EtatEcranTransfert.Preparation -> CocoButton(
                texte = "Préparation",
                onClick = {},
                chargement = true,
                texteChargement = "Préparation…",
                modifier = Modifier.fillMaxWidth(),
            )
            is EtatEcranTransfert.Pret -> {
                Paragraphe("Sur le nouveau téléphone : Restaurer, puis Ancien téléphone.")
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    QrCode(contenu = etat.qr, description = "QR code du transfert, à scanner avec le nouveau téléphone")
                }
                Paragraphe("Valable 15 minutes.")
            }
            EtatEcranTransfert.Termine -> Reussite(
                titre = "Transfert terminé",
                texte = "Ce téléphone va être déconnecté de ton espace.",
            )
            EtatEcranTransfert.Expire -> {
                ErrorState(message = "QR code expiré.")
                CocoButton(texte = "Nouveau QR code", onClick = onReessayer, modifier = Modifier.fillMaxWidth())
            }
            is EtatEcranTransfert.Erreur -> {
                ErrorState(message = etat.message)
                CocoButton(texte = "Réessayer", onClick = onReessayer, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

internal val AIDE_TRANSFERT = listOf(
    "Tes messages, ton cycle, tes notes et ton calendrier passent par le serveur Cocooning, chiffrés par une clé " +
        "qui n'est que dans ce QR code.",
    "Une fois le transfert fait, ce téléphone est déconnecté et ton partenaire voit que ton code de sécurité a changé.",
    "Ne montre ce QR code à personne d'autre.",
)

/** QR code dessiné module par module : noir sur blanc dans les deux thèmes, sinon les lecteurs le lisent mal. */
@Composable
internal fun QrCode(contenu: String, description: String, modifier: Modifier = Modifier, taille: Dp = 240.dp) {
    val matrice = remember(contenu) { encoderQr(contenu) }
    Canvas(
        modifier
            .size(taille)
            .background(Color.White, RoundedCornerShape(12.dp))
            .padding(12.dp)
            .semantics { contentDescription = description },
    ) {
        val cote = size.minDimension / matrice.width
        for (y in 0 until matrice.height) {
            for (x in 0 until matrice.width) {
                if (matrice[x, y]) drawRect(Color.Black, Offset(x * cote, y * cote), Size(cote, cote))
            }
        }
    }
}

private fun encoderQr(contenu: String): BitMatrix = QRCodeWriter().encode(
    contenu,
    BarcodeFormat.QR_CODE,
    0,
    0,
    mapOf(EncodeHintType.MARGIN to 0, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M),
)

/** Lecteur de QR code de ZXing (sans services Google) ; [onLu] reçoit le texte lu. */
@Composable
internal fun rememberLecteurQrTransfert(onLu: (String) -> Unit): () -> Unit {
    val lanceur = rememberLauncherForActivityResult(ScanContract()) { resultat -> resultat.contents?.let(onLu) }
    return {
        lanceur.launch(
            ScanOptions()
                .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                .setPrompt("Vise le QR code de l'ancien téléphone")
                .setBeepEnabled(false)
                .setOrientationLocked(false),
        )
    }
}

@CocoPreviews
@Composable
private fun EcranSauvegardePreview() {
    CocooningTheme {
        EcranSauvegarde(
            etat = EtatEcranSauvegarde(active = true, derniere = Instant.parse("2026-12-01T02:12:00Z")),
            actions = ActionsSauvegarde(),
            zone = ZoneId.of("Europe/Paris"),
            aujourdhui = LocalDate.of(2026, 12, 1),
        )
    }
}

@CocoPreviews
@Composable
private fun EcranTransfertPreview() {
    CocooningTheme {
        EcranTransfert(
            etat = EtatEcranTransfert.Pret(CodeTransfert.pourQr("abc", ByteArray(32)), Instant.EPOCH),
            onReessayer = {},
            onRetour = {},
        )
    }
}
