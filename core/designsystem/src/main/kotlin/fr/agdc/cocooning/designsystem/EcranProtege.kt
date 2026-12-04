package fr.agdc.cocooning.designsystem

import android.app.Activity
import android.content.ContextWrapper
import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import java.util.WeakHashMap

/**
 * Bloque captures, enregistrement d'écran et aperçu dans les applis récentes (FLAG_SECURE,
 * ENF-SEC-08) tant que cet écran est affiché et que [actif] est vrai.
 *
 * Plusieurs écrans protégés peuvent être composés en même temps (fondu de la navigation) : la
 * fenêtre reste protégée tant qu'au moins un le demande. Les boîtes de dialogue et menus ouverts
 * ensuite héritent de la protection (`SecureFlagPolicy.Inherit`, valeur par défaut de Compose).
 */
@Composable
fun EcranProtege(actif: Boolean = true) {
    val vue = LocalView.current
    DisposableEffect(vue, actif) {
        val fenetre = if (actif) fenetreDe(vue.context) else null
        fenetre?.let(DemandesProtection::ajouter)
        onDispose { fenetre?.let(DemandesProtection::retirer) }
    }
}

private fun fenetreDe(depart: android.content.Context): Window? {
    var contexte = depart
    while (contexte is ContextWrapper && contexte !is Activity) contexte = contexte.baseContext
    return (contexte as? Activity)?.window
}

/** Compte des écrans qui demandent la protection, par fenêtre. Fil principal seulement. */
private object DemandesProtection {
    private val demandes = WeakHashMap<Window, Int>()

    fun ajouter(fenetre: Window) {
        val n = (demandes[fenetre] ?: 0) + 1
        demandes[fenetre] = n
        if (n == 1) fenetre.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    fun retirer(fenetre: Window) {
        val n = (demandes[fenetre] ?: return) - 1
        if (n > 0) {
            demandes[fenetre] = n
        } else {
            demandes.remove(fenetre)
            fenetre.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}
