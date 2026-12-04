// Module :core:medias : préparation des médias de la messagerie (EF-MSG-02 à 06, section 10 du
// cahier) : photo réduite en WebP, GIF gardé tel quel, vidéo recompressée en 720p, note vocale
// Opus. Chaque fichier est chiffré dans le dossier des médias avant d'exister ailleurs qu'en
// mémoire ou en cache, puis lu en le déchiffrant au fil de l'eau (ENF-SEC-03).
plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "fr.agdc.cocooning.core.medias"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        minSdk = 30
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    api(project(":core:messagerie"))
    api(project(":core:protocole"))
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.androidx.core.ktx)
    api(libs.media3.common)
    api(libs.media3.exoplayer)
    implementation(libs.media3.transformer)
    implementation(libs.media3.effect)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
