package fr.agdc.cocooning.feature.parcours

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions

/**
 * QR code dessiné module par module : noir sur blanc dans les deux thèmes, sinon les lecteurs le
 * lisent mal. Le contenu est [CodeInvitation.pourQr].
 */
@Composable
fun QrCodeInvitation(code: String, modifier: Modifier = Modifier, taille: Dp = 220.dp) {
    val matrice = remember(code) { encoder(CodeInvitation.pourQr(code)) }
    Canvas(
        modifier
            .size(taille)
            .background(Color.White, RoundedCornerShape(12.dp))
            .padding(12.dp)
            .semantics { contentDescription = "QR code de l'invitation, à scanner avec l'autre téléphone" },
    ) {
        val cote = size.minDimension / matrice.width
        for (y in 0 until matrice.height) {
            for (x in 0 until matrice.width) {
                if (matrice[x, y]) drawRect(Color.Black, Offset(x * cote, y * cote), Size(cote, cote))
            }
        }
    }
}

private fun encoder(contenu: String): BitMatrix = QRCodeWriter().encode(
    contenu,
    BarcodeFormat.QR_CODE,
    0,
    0,
    mapOf(EncodeHintType.MARGIN to 0, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M),
)

/**
 * Lecteur de QR code de ZXing (sans services Google) ; [onLu] reçoit le texte lu. L'autorisation
 * de l'appareil photo est demandée par l'écran de lecture lui-même.
 */
@Composable
fun rememberLecteurQr(onLu: (String) -> Unit): () -> Unit {
    val lanceur = rememberLauncherForActivityResult(ScanContract()) { resultat ->
        resultat.contents?.let(onLu)
    }
    return {
        lanceur.launch(
            ScanOptions()
                .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                .setPrompt("Vise le QR code affiché sur l'autre téléphone")
                .setBeepEnabled(false)
                .setOrientationLocked(false),
        )
    }
}
