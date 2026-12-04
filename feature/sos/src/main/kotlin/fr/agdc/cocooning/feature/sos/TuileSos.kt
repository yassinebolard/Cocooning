package fr.agdc.cocooning.feature.sos

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import fr.agdc.cocooning.feature.sos.domaine.RaccourcisSos

/**
 * Tuile S.O.S des Réglages rapides (EF-SOS-01). Un toucher ouvre l'écran du bouton à maintenir
 * ([RaccourciSosActivity]), y compris sur l'écran verrouillé : il n'envoie jamais l'alerte lui-même.
 */
class TuileSos : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        val tuile = qsTile ?: return
        val etat = centraleSos?.etat?.value
        val texte = if (etat != null) RaccourcisSos.tuile(etat) else RaccourcisSos.Tuile("Maintenir 3 s", allumee = false)
        tuile.label = "S.O.S"
        tuile.subtitle = texte.sousTitre
        tuile.contentDescription = "S.O.S. ${texte.sousTitre}. Ouvre le bouton à maintenir."
        tuile.state = if (texte.allumee) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tuile.updateTile()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        super.onClick()
        val intention = RaccourciSosActivity.intention(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(
                PendingIntent.getActivity(this, 0, intention, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
            )
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intention)
        }
    }
}
