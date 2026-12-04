package fr.agdc.cocooning.feature.messages

import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.widget.ImageView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState

/** Vrai tant que l'appli est à l'écran ; faux en arrière-plan. */
@Composable
internal fun appliAffichee(): Boolean {
    val etat by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    return etat.isAtLeast(Lifecycle.State.STARTED)
}

/**
 * GIF déjà décodé en mémoire. S'il est animé, il tourne en boucle tant que [joue] est vrai et
 * s'arrête sur l'image en cours sinon.
 */
@Composable
internal fun ImageGif(
    dessin: Drawable,
    joue: Boolean,
    cadrage: ImageView.ScaleType,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        factory = { ImageView(it) },
        update = { vue ->
            vue.scaleType = cadrage
            if (vue.drawable !== dessin) {
                (vue.drawable as? AnimatedImageDrawable)?.stop()
                vue.setImageDrawable(dessin)
            }
            (dessin as? AnimatedImageDrawable)?.let {
                it.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                if (joue) it.start() else it.stop()
            }
        },
        // La vue peut resservir à un autre GIF de la liste.
        onReset = ::detacher,
        onRelease = ::detacher,
        modifier = modifier,
    )
}

private fun detacher(vue: ImageView) {
    (vue.drawable as? AnimatedImageDrawable)?.stop()
    vue.setImageDrawable(null)
}
