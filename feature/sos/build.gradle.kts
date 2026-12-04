// Module :feature:sos : le S.O.S réel (cahier, section 6 ; EF-SOS-03 à 10, EF-NTF-07 ; ADR 0001).
// Émetteur : service de localisation qui envoie l'alerte puis la position toutes les 10 s, écran
// de suivi (reçue, vue), SMS de secours et 112, faux arrêt (clôture par le partenaire). Récepteur : sonnerie
// sur le flux alarme malgré le silencieux, écran plein écran sur l'écran verrouillé, accusés.
// Le transport passe par la messagerie Signal de l'appli (TransportSos) : le serveur ne lit rien.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "fr.agdc.cocooning.feature.sos"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        minSdk = 30
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":core:designsystem"))
    // Témoins Argon2id du code d'annulation et de la phrase de sauvegarde (cahier 6.8).
    implementation(project(":core:securite"))
    api(project(":core:protocole"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.core)
    // Clé de navigation du journal des alertes (EF-SOS-11).
    implementation(libs.androidx.navigation3.runtime)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
