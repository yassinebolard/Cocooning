package fr.agdc.cocooning.feature.verrou

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * Clé du Keystore qui ne sert qu'à prouver une empreinte (MASVS-AUTH-2) : elle n'accepte de
 * chiffrer qu'après une biométrie forte, opération par opération. L'empreinte n'ouvre l'appli que
 * si ce chiffrement réussit ; un simple « réussi » renvoyé par l'invite ne suffit pas.
 *
 * Une empreinte ajoutée au téléphone invalide la clé (`setInvalidatedByBiometricEnrollment`) :
 * quelqu'un qui connaît le code du téléphone ne peut pas y ajouter son doigt pour ouvrir Cocooning.
 * L'empreinte est alors coupée jusqu'au prochain code de l'appli.
 */
class CleBiometrie(private val alias: String = ALIAS) {

    /** Crée (ou recrée) la clé. */
    fun creer() {
        supprimer()
        KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply {
            init(
                KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .setUserAuthenticationRequired(true)
                    .setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
                    .setInvalidatedByBiometricEnrollment(true)
                    .build(),
            )
        }.generateKey()
    }

    /**
     * Le chiffreur à confier à l'invite d'empreinte, ou nul si la clé n'existe pas (sauvegarde
     * restaurée sur un autre téléphone) ou a été invalidée par une nouvelle empreinte.
     */
    fun chiffreur(): Cipher? = try {
        val cle = KeyStore.getInstance(KEYSTORE).apply { load(null) }.getKey(alias, null) as? SecretKey
        cle?.let { Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, it) } }
    } catch (e: KeyPermanentlyInvalidatedException) {
        supprimer()
        null
    } catch (e: Exception) {
        null
    }

    fun supprimer() {
        runCatching { KeyStore.getInstance(KEYSTORE).apply { load(null) }.deleteEntry(alias) }
    }

    companion object {
        const val ALIAS = "cocooning_verrou_biometrie"
        private const val KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"

        /** Vrai si le chiffreur, passé par l'invite, chiffre vraiment : la biométrie a eu lieu. */
        fun prouve(chiffreur: Cipher?): Boolean = chiffreur != null && runCatching {
            chiffreur.doFinal(ByteArray(16).also(SecureRandom()::nextBytes))
        }.isSuccess
    }
}
