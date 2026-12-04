// Module :core:designsystem de Cocooning.
plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "fr.agdc.cocooning.designsystem"
    compileSdk = 37

    defaultConfig {
        minSdk = 30
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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
    // Material 3 1.3 ou plus récent est nécessaire (OutlinedTextFieldDefaults.Container,
    // rôles surfaceContainer*).
    val composeBom = platform("androidx.compose:compose-bom:2025.05.00")
    api(composeBom)
    api("androidx.compose.material3:material3")
    api("androidx.compose.ui:ui")
    api("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // Carte de l'alerte S.O.S reçue : tuiles OpenStreetMap, sans services Google (compatible /e/OS).
    implementation("org.osmdroid:osmdroid-android:6.1.20")
    // createBitmap et toDrawable de la carte S.O.S.
    implementation(libs.androidx.core.ktx)

    // Palette de tous les emojis (réactions de la messagerie), sans service tiers.
    implementation(libs.androidx.emoji2.emojipicker)

    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation(libs.androidx.test.runner)
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
