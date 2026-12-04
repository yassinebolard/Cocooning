package fr.agdc.cocooning.feature.sos

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import fr.agdc.cocooning.feature.sos.domaine.PointSos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Adresse approximative de l'émetteur, sur l'écran de l'alerte reçue (EF-SOS-06).
 *
 * Le géocodeur d'Android, appelé par le téléphone qui reçoit, seulement pendant une alerte : sur un
 * téléphone avec les services Google, la position passe par Google, comme elle passerait par
 * l'appli de navigation à « Itinéraire ». Sans géocodeur (/e/OS), pas d'adresse : la carte et la
 * précision restent.
 */
object AdressesSos {
    /** Interrupteur unique : faux, aucune adresse n'est cherchée et la position ne part nulle part. */
    const val ACTIVE = true

    private const val DELAI_MAX_MS = 8_000L

    suspend fun chercher(context: Context, point: PointSos): String? {
        if (!Geocoder.isPresent()) return null
        val geocodeur = Geocoder(context, Locale.FRANCE)
        val adresse = withTimeoutOrNull(DELAI_MAX_MS) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { suite ->
                    geocodeur.getFromLocation(
                        point.latitude, point.longitude, 1,
                        object : Geocoder.GeocodeListener {
                            override fun onGeocode(adresses: MutableList<Address>) {
                                if (suite.isActive) suite.resume(adresses.firstOrNull())
                            }

                            override fun onError(message: String?) {
                                if (suite.isActive) suite.resume(null)
                            }
                        },
                    )
                }
            } else {
                withContext(Dispatchers.IO) {
                    @Suppress("DEPRECATION")
                    runCatching { geocodeur.getFromLocation(point.latitude, point.longitude, 1)?.firstOrNull() }.getOrNull()
                }
            }
        } ?: return null
        return formater(adresse)
    }

    /** « 12 rue des Lilas, Lyon » ; à défaut la première ligne fournie par le géocodeur. */
    private fun formater(adresse: Address): String? {
        val rue = listOfNotNull(adresse.subThoroughfare, adresse.thoroughfare).joinToString(" ").ifBlank { null }
        val ville = adresse.locality ?: adresse.subAdminArea
        val compose = listOfNotNull(rue, ville).joinToString(", ").ifBlank { null }
        return compose ?: adresse.getAddressLine(0)?.takeIf { it.isNotBlank() }
    }
}
