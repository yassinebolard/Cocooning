package fr.agdc.cocooning.core.profil

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.byteArrayPreferencesKey
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import java.security.MessageDigest

/**
 * Couleur de profil (EF-CPT-05) : fond de l'avatar sans photo et de l'initiale dans les
 * notifications. Teintes assez soutenues pour une initiale blanche lisible (contraste 4,5:1 au
 * moins). [code] est stable : il voyage dans le profil envoyé aux autres membres.
 */
@Serializable
enum class CouleurProfil(val code: String, val libelle: String, val argb: Long) {
    Lavande("lavande", "Lavande", 0xFF6B4FBB),
    Rose("rose", "Rose", 0xFFB0407A),
    Corail("corail", "Corail", 0xFFB84A3A),
    Miel("miel", "Miel", 0xFF8A5F00),
    Sauge("sauge", "Sauge", 0xFF4F6B3A),
    Menthe("menthe", "Menthe", 0xFF1F7350),
    Ciel("ciel", "Ciel", 0xFF2F6CA8),
    Ardoise("ardoise", "Ardoise", 0xFF4A4F63),
    ;

    companion object {
        fun depuisCode(code: String?): CouleurProfil? = entries.firstOrNull { it.code == code }

        /** Couleur d'un membre qui n'en a pas choisi : la même sur chaque téléphone. */
        fun parDefaut(membre: String): CouleurProfil = entries[(membre.hashCode() and 0x7FFFFFFF) % entries.size]
    }
}

/** Initiale affichée sans photo : première lettre du prénom, en majuscule. */
fun initiale(prenom: String?): String =
    prenom?.trim()?.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "?"

/** Empreinte courte d'une photo : change quand la photo change, pour la renvoyer aux autres. */
fun empreintePhoto(jpeg: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(jpeg).take(8).joinToString("") { "%02x".format(it) }

/**
 * Photos de profil (EF-CPT-05), à part du JSON des profils : quelques dizaines de kilo-octets
 * chacune. [MOI] pour la mienne, l'identifiant du membre pour les autres.
 */
interface PhotosProfils {
    fun photo(cle: String): Flow<ByteArray?>
    suspend fun lire(cle: String): ByteArray? = photo(cle).first()
    suspend fun ecrire(cle: String, jpeg: ByteArray?)

    companion object {
        const val MOI = "moi"
    }
}

class PhotosProfilsMemoire : PhotosProfils {
    private val photos = MutableStateFlow<Map<String, ByteArray>>(emptyMap())
    override fun photo(cle: String): Flow<ByteArray?> = photos.map { it[cle] }
    override suspend fun ecrire(cle: String, jpeg: ByteArray?) =
        photos.update { if (jpeg == null) it - cle else it + (cle to jpeg) }
}

/** Dans les préférences chiffrées, donc dans la sauvegarde (EF-CPT-08). */
class PhotosProfilsPreferences(private val preferences: DataStore<Preferences>) : PhotosProfils {
    override fun photo(cle: String): Flow<ByteArray?> =
        preferences.data.map { it[cleDe(cle)] }.distinctUntilChanged { a, b -> a.contentEquals(b) }

    override suspend fun ecrire(cle: String, jpeg: ByteArray?) {
        preferences.edit { if (jpeg == null) it.remove(cleDe(cle)) else it[cleDe(cle)] = jpeg }
    }

    private fun cleDe(cle: String) = byteArrayPreferencesKey("profil_photo_$cle")
}

/** Ma couleur changée : le profil repart chez tous les autres membres. */
suspend fun MagasinProfils.changerCouleur(couleur: CouleurProfil?) = modifier { etat ->
    val moi = etat.moi ?: return@modifier etat
    if (moi.couleur == couleur?.code) etat else etat.copy(moi = moi.copy(couleur = couleur?.code), profilEnvoyeA = emptySet())
}

/** Ma photo changée ou retirée ([jpeg] nul) : le profil repart chez tous les autres membres. */
suspend fun MagasinProfils.changerPhoto(photos: PhotosProfils, jpeg: ByteArray?) {
    photos.ecrire(PhotosProfils.MOI, jpeg)
    val empreinte = jpeg?.let(::empreintePhoto)
    modifier { etat ->
        val moi = etat.moi ?: return@modifier etat
        if (moi.photo == empreinte) etat else etat.copy(moi = moi.copy(photo = empreinte), profilEnvoyeA = emptySet())
    }
}
