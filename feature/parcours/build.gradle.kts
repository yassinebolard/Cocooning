// Module :feature:parcours : parcours du premier lancement (EF-ONB-01 à 10) : profil (prénom et
// sexe), espace créé ou rejoint (code et QR code), appairage, autorisation des notifications,
// sauvegarde facultative, fin adaptée au profil.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "fr.agdc.cocooning.feature.parcours"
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
        // Exigé par libsignal-android, que :core:reseau apporte.
        isCoreLibraryDesugaringEnabled = true
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    implementation(project(":core:designsystem"))
    api(project(":core:profil"))
    api(project(":core:reseau"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.zxing.core)
    implementation(libs.zxing.android.embedded) {
        // Le core plus récent ci-dessus remplace celui que la bibliothèque tire (3.4.1).
        exclude(group = "com.google.zxing", module = "core")
    }
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
