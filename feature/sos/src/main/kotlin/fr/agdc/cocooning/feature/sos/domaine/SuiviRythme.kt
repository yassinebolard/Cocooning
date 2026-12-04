package fr.agdc.cocooning.feature.sos.domaine

import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Le rythme courant d'une alerte émise et ses changements de palier (cahier 6.9) : normal (10 s),
 * économie (1 min, 15 % ou moins), critique (5 min, 5 % ou moins), et retour au normal dès que
 * la batterie remonte ou que le téléphone est branché.
 *
 * [intervalle] est lu par le récepteur de batterie (fil principal) et changé par la boucle du
 * service : il est donc volatil.
 */
class SuiviRythme(initial: Long = DureesSos.INTERVALLE_POSITION_MS) {
    @Volatile
    var intervalle: Long = initial
        private set

    /** Vrai si cette batterie demande un autre rythme que le rythme courant. */
    fun change(batterie: Int?, enCharge: Boolean): Boolean = RythmeSos.intervalle(batterie, enCharge) != intervalle

    /** Passe au rythme voulu par la batterie. Renvoie le nouvel intervalle s'il a changé, sinon null. */
    fun relever(batterie: Int?, enCharge: Boolean): Long? {
        val voulu = RythmeSos.intervalle(batterie, enCharge)
        if (voulu == intervalle) return null
        intervalle = voulu
        return voulu
    }
}

/**
 * Attend le tour suivant de l'alerte : [intervalle] écoulé, ou plus tôt si la centrale le demande
 * ([reveil]) ou si la batterie change de palier ([palier]). Sans ce second réveil, une alerte
 * passée au rythme critique attendait jusqu'à 5 min avant de voir que la batterie était remontée.
 */
suspend fun attendreTour(intervalle: Long, reveil: ReceiveChannel<Unit>, palier: ReceiveChannel<Unit>) {
    withTimeoutOrNull(intervalle) {
        select<Unit> {
            reveil.onReceive { }
            palier.onReceive { }
        }
    }
}
