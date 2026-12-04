package fr.agdc.cocooning.core.synchro

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface

/**
 * Avatar rond du partenaire pour la notification (EF-CPT-05) : sa photo, sinon son initiale
 * blanche sur sa couleur, comme dans l'appli.
 */
internal object AvatarNotification {
    private const val COTE = 192

    fun dessiner(apercu: ApercuMessages): Bitmap {
        val sortie = Bitmap.createBitmap(COTE, COTE, Bitmap.Config.ARGB_8888)
        val toile = Canvas(sortie)
        val cercle = Path().apply { addOval(RectF(0f, 0f, COTE.toFloat(), COTE.toFloat()), Path.Direction.CW) }
        toile.clipPath(cercle)
        val photo = apercu.photo?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull() }
        if (photo != null) {
            val cote = minOf(photo.width, photo.height)
            val source = Rect((photo.width - cote) / 2, (photo.height - cote) / 2, (photo.width + cote) / 2, (photo.height + cote) / 2)
            toile.drawBitmap(photo, source, Rect(0, 0, COTE, COTE), Paint(Paint.FILTER_BITMAP_FLAG))
        } else {
            toile.drawColor(apercu.couleur)
            val texte = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                textSize = COTE * 0.45f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val initiale = apercu.prenom.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "?"
            val y = COTE / 2f - (texte.descent() + texte.ascent()) / 2f
            toile.drawText(initiale, COTE / 2f, y, texte)
        }
        return sortie
    }
}
