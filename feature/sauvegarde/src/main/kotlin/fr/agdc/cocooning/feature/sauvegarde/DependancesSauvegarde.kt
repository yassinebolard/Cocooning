package fr.agdc.cocooning.feature.sauvegarde

import androidx.navigation3.runtime.NavKey
import fr.agdc.cocooning.core.securite.sauvegarde.CleDerivee
import fr.agdc.cocooning.core.securite.sauvegarde.ContenuSauvegarde
import fr.agdc.cocooning.core.securite.sauvegarde.SauvegardeChiffree
import fr.agdc.cocooning.core.securite.sauvegarde.SauvegardeCocooning
import fr.agdc.cocooning.core.securite.sauvegarde.TemoinSecret
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import java.time.Clock
import java.time.LocalDate

/** Réglages > Sauvegarde : sauvegarde automatique, fichier, nouveau téléphone (EF-CPT-08 et 09). */
@Serializable
data object SauvegardeCle : NavKey

/** Choix de la phrase qui active (ou change) la sauvegarde automatique. */
@Serializable
data object PhraseSauvegardeCle : NavKey

/** Export d'un fichier de sauvegarde, rangé où l'on veut. */
@Serializable
data object ExportFichierCle : NavKey

/** Transfert direct vers un nouveau téléphone, par QR code (EF-CPT-09). */
@Serializable
data object TransfertCle : NavKey

/** Ce qui chiffre, lit et remet en place une sauvegarde. Fourni par [SauvegardeCocooning] dans l'appli. */
interface CoffreSauvegarde {
    /** Produit le fichier chiffré par [phrase]. Long (Argon2id, quelques secondes). */
    suspend fun exporter(phrase: String): ByteArray

    /** Vérifie la phrase sans rien modifier. Lève [fr.agdc.cocooning.core.securite.sauvegarde.EchecOuverture]. */
    suspend fun ouvrir(fichier: ByteArray, phrase: String): ContenuSauvegarde

    /** Remet en place les bases et les préférences ; l'appli doit redémarrer ensuite. */
    suspend fun restaurer(contenu: ContenuSauvegarde)

    /**
     * Témoin Argon2id de [phrase], pour clore une fausse alerte S.O.S (cahier 6.8). Long. Nul si
     * ce coffre n'en fait pas.
     */
    suspend fun temoinPhrase(phrase: String): String? = null

    /** Clé du fichier dérivée de [phrase] (Argon2id, quelques secondes). */
    suspend fun deriverCle(phrase: String): CleDerivee = error("Non pris en charge")

    /** Localisateur de la sauvegarde sur le serveur, dérivé de [phrase] (Argon2id, quelques secondes). */
    suspend fun localisateur(phrase: String): ByteArray = error("Non pris en charge")

    /** Sauvegarde du jour, scellée par la clé déjà dérivée. */
    suspend fun exporterAvecCle(cle: CleDerivee): ByteArray = error("Non pris en charge")

    /** Transfert scellé par la clé aléatoire du QR code. */
    suspend fun exporterPourTransfert(cle: ByteArray): ByteArray = error("Non pris en charge")

    /** Ouvre un transfert sans rien modifier. Lève [fr.agdc.cocooning.core.securite.sauvegarde.EchecOuverture]. */
    suspend fun ouvrirTransfert(fichier: ByteArray, cle: ByteArray): ContenuSauvegarde = error("Non pris en charge")
}

/** Adaptateur du moteur de `:core:securite`. */
class CoffreCocooning(private val moteur: SauvegardeCocooning) : CoffreSauvegarde {
    override suspend fun exporter(phrase: String): ByteArray = moteur.exporter(phrase)
    override suspend fun ouvrir(fichier: ByteArray, phrase: String): ContenuSauvegarde = moteur.lire(fichier, phrase)
    override suspend fun restaurer(contenu: ContenuSauvegarde) = moteur.restaurer(contenu)
    override suspend fun temoinPhrase(phrase: String): String =
        withContext(Dispatchers.Default) { TemoinSecret.creer(phrase, TemoinSecret.Usage.PhraseSauvegarde) }
    override suspend fun deriverCle(phrase: String): CleDerivee =
        withContext(Dispatchers.Default) { SauvegardeChiffree.deriverCle(phrase) }
    override suspend fun localisateur(phrase: String): ByteArray =
        withContext(Dispatchers.Default) { SauvegardeChiffree.localisateur(phrase) }
    override suspend fun exporterAvecCle(cle: CleDerivee): ByteArray = moteur.exporterAvecCle(cle)
    override suspend fun exporterPourTransfert(cle: ByteArray): ByteArray = moteur.exporterPourTransfert(cle)
    override suspend fun ouvrirTransfert(fichier: ByteArray, cle: ByteArray): ContenuSauvegarde = moteur.lireTransfert(fichier, cle)
}

/**
 * Lecture et écriture d'un fichier choisi par l'utilisateur dans le sélecteur d'Android. Les
 * adresses sont des `content://` sous forme de texte, pour tester sans Android.
 */
interface FichiersSauvegarde {
    suspend fun ecrire(adresse: String, octets: ByteArray)

    /** Lève [FichierTropGros] au-delà de [FichiersAndroid.TAILLE_MAX]. */
    suspend fun lire(adresse: String): ByteArray

    /** Nom affiché du fichier, s'il est connu. */
    suspend fun nom(adresse: String): String?
}

class FichierTropGros : java.io.IOException("Fichier trop gros pour une sauvegarde Cocooning")

/** Ce que l'appli retient de la sauvegarde, dans les préférences chiffrées. */
interface SuiviSauvegarde {
    val dernierExport: Flow<LocalDate?>
    val rappelReporteJusquau: Flow<LocalDate?>

    /** Vrai une fois l'accueil du premier lancement passé, ou si le téléphone a déjà des données. */
    val premierLancementTermine: Flow<Boolean>

    suspend fun noterExport(jour: LocalDate)
    suspend fun reporterRappel(jusquau: LocalDate)
    suspend fun terminerPremierLancement()

    /**
     * Retient le témoin de la phrase du dernier export : il sert à clore une fausse alerte S.O.S
     * (cahier 6.8). Il n'apprend rien de plus que le fichier exporté lui-même.
     */
    suspend fun retenirTemoinPhrase(temoin: String) {}
}

class DependancesSauvegarde(
    val coffre: CoffreSauvegarde,
    val fichiers: FichiersSauvegarde,
    val suivi: SuiviSauvegarde,
    val horloge: Clock = Clock.systemDefaultZone(),
    /** Sauvegarde automatique et transfert ; absents dans les tests qui n'en ont pas besoin. */
    val serveur: ServeurSauvegarde? = null,
    val suiviAuto: SuiviSauvegardeAuto? = null,
) {
    val automatique: SauvegardeAutomatique? by lazy {
        if (serveur != null && suiviAuto != null) SauvegardeAutomatique(coffre, serveur, suiviAuto, horloge) else null
    }
}
