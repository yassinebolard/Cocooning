// Module :core:profil : prénom et sexe de chaque membre (EF-ONB-02, 05, 07 à 09), besoins du jour
// et humeur dans les deux sens (EF-NTF-08 à 11), et la règle qui dit quels écrans du cycle
// chaque membre voit. Domaine sans Android, rangement dans les préférences chiffrées.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "fr.agdc.cocooning.core.profil"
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
    }
}

dependencies {
    api(libs.kotlinx.coroutines.core)
    api(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)
    // Seulement pour appliquer le choix de l'écran verrouillé à une notification (EF-NTF-06).
    implementation(libs.androidx.core.ktx)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.junit)
}
