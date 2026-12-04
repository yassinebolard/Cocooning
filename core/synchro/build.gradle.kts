// Module :core:synchro : la messagerie à jour même appli fermée (ADR 0003, sections 7 et 8).
// WorkManager (relève toutes les 15 minutes, envoi de la file au retour du réseau), réveil par
// FCM (voie principale) ou par ntfy (sans Google), WebSocket tant que l'appli est au premier plan,
// et notification locale « Nouveau message ».
plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "fr.agdc.cocooning.core.synchro"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        minSdk = 30
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // Exigé par libsignal-android, que :core:reseau apporte.
        isCoreLibraryDesugaringEnabled = true
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    api(project(":core:reseau"))
    implementation(project(":core:profil"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.core)
    // FCM sans le plugin google-services : identifiants dans config/cocooning.properties.
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
