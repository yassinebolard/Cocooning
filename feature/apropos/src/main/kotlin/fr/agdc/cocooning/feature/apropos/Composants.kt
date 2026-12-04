package fr.agdc.cocooning.feature.apropos

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** L'écran « À propos », ouvert depuis le bas de l'accueil. */
@Serializable
data object AProposCle : NavKey

/** Le texte complet d'une licence, rangé dans les assets sous `licences/[fichier]`. */
@Serializable
data class TexteLicenceCle(val titre: String, val fichier: String) : NavKey

/** Ce que l'écran dit de Cocooning lui-même (AGPL-3.0, article 13 : le code est offert à tous). */
object Cocooning {
    const val LICENCE = "GNU Affero General Public License, version 3"
    const val FICHIER_LICENCE = "agpl-3.0.txt"
    const val CODE_SOURCE = "https://github.com/yassinebolard/Cocooning"
}

/**
 * Un composant d'un tiers embarqué dans l'appli, ou des données qu'elle affiche.
 *
 * @property fichierLicence texte complet dans `assets/licences`, ou null quand la licence se lit
 *   en ligne (données OpenStreetMap).
 */
data class ComposantTiers(
    val nom: String,
    val role: String,
    val auteurs: String,
    val licence: String,
    val fichierLicence: String?,
    val adresse: String,
)

/**
 * Les composants notables, du plus visible pour l'utilisateur au plus technique. À tenir à jour
 * quand une dépendance entre dans l'appli (le README garde la même liste).
 */
val composantsTiers: List<ComposantTiers> = listOf(
    ComposantTiers(
        nom = "libsignal",
        role = "Chiffrement de bout en bout des messages (protocole Signal).",
        auteurs = "Signal Messenger, LLC",
        licence = "GNU AGPL 3.0",
        fichierLicence = Cocooning.FICHIER_LICENCE,
        adresse = "https://github.com/signalapp/libsignal",
    ),
    ComposantTiers(
        nom = "SQLCipher pour Android",
        role = "Chiffrement des données rangées sur ce téléphone.",
        auteurs = "Zetetic, LLC",
        licence = "BSD 3 clauses",
        fichierLicence = "sqlcipher-bsd.txt",
        adresse = "https://github.com/sqlcipher/sqlcipher-android",
    ),
    ComposantTiers(
        nom = "Bouncy Castle",
        role = "Protection du fichier de sauvegarde par ta phrase de récupération (Argon2id).",
        auteurs = "The Legion of the Bouncy Castle Inc.",
        licence = "MIT",
        fichierLicence = "bouncycastle-mit.txt",
        adresse = "https://www.bouncycastle.org",
    ),
    ComposantTiers(
        nom = "whisper.cpp",
        role = "Texte des notes vocales, tiré sur ce téléphone avec le modèle Whisper base : rien n'est envoyé.",
        auteurs = "Les auteurs de ggml et OpenAI (modèle Whisper)",
        licence = "MIT",
        fichierLicence = "whisper-mit.txt",
        adresse = "https://github.com/ggml-org/whisper.cpp",
    ),
    ComposantTiers(
        nom = "ZXing",
        role = "Code QR de l'invitation, affiché et lu sans service Google.",
        auteurs = "Les auteurs de ZXing et de zxing-android-embedded (JourneyApps)",
        licence = "Apache 2.0",
        fichierLicence = "apache-2.0.txt",
        adresse = "https://github.com/zxing/zxing",
    ),
    ComposantTiers(
        nom = "osmdroid",
        role = "Carte de l'alerte S.O.S, sans service Google.",
        auteurs = "Les contributeurs d'osmdroid",
        licence = "Apache 2.0",
        fichierLicence = "apache-2.0.txt",
        adresse = "https://github.com/osmdroid/osmdroid",
    ),
    ComposantTiers(
        nom = "OpenStreetMap",
        role = "Données des fonds de carte affichés par osmdroid.",
        auteurs = "© les contributeurs d'OpenStreetMap",
        licence = "ODbL 1.0",
        fichierLicence = null,
        adresse = "https://www.openstreetmap.org/copyright",
    ),
    ComposantTiers(
        nom = "Baloo 2",
        role = "Police des titres.",
        auteurs = "The Baloo 2 Project Authors",
        licence = "SIL Open Font License 1.1",
        fichierLicence = "ofl-baloo2.txt",
        adresse = "https://github.com/EkType/Baloo2",
    ),
    ComposantTiers(
        nom = "Montserrat",
        role = "Police des textes.",
        auteurs = "The Montserrat Project Authors",
        licence = "SIL Open Font License 1.1",
        fichierLicence = "ofl-montserrat.txt",
        adresse = "https://github.com/JulietaUla/Montserrat",
    ),
    ComposantTiers(
        nom = "Firebase Cloud Messaging",
        role = "Réveil du téléphone quand un message arrive (aucun contenu ne passe par Google).",
        auteurs = "Google LLC",
        licence = "Apache 2.0",
        fichierLicence = "apache-2.0.txt",
        adresse = "https://github.com/firebase/firebase-android-sdk",
    ),
    ComposantTiers(
        nom = "Android Jetpack",
        role = "Compose, Room, WorkManager, DataStore, Navigation 3 et les autres bibliothèques AndroidX.",
        auteurs = "The Android Open Source Project",
        licence = "Apache 2.0",
        fichierLicence = "apache-2.0.txt",
        adresse = "https://developer.android.com/jetpack/androidx",
    ),
    ComposantTiers(
        nom = "Kotlin, kotlinx et Ktor",
        role = "Langage, coroutines, sérialisation et échanges avec le serveur Cocooning.",
        auteurs = "JetBrains s.r.o. et les contributeurs",
        licence = "Apache 2.0",
        fichierLicence = "apache-2.0.txt",
        adresse = "https://github.com/JetBrains/kotlin",
    ),
    ComposantTiers(
        nom = "OkHttp et Okio",
        role = "Connexions réseau.",
        auteurs = "Square, Inc.",
        licence = "Apache 2.0",
        fichierLicence = "apache-2.0.txt",
        adresse = "https://github.com/square/okhttp",
    ),
)

/** « de libsignal », mais « d'osmdroid » et « d'Android » : élision devant une voyelle. */
fun de(nom: String): String = if (nom.isNotEmpty() && nom.first().lowercaseChar() in "aeiouyéh") "d'$nom" else "de $nom"

/** Tous les textes de licence que l'écran peut ouvrir. */
val fichiersLicences: Set<String> = composantsTiers.mapNotNull { it.fichierLicence }.toSet() + Cocooning.FICHIER_LICENCE
