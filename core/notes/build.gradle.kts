// Module :core:notes : notes partagées du couple (EF-NOT-01 à 07). Modèle fusionnable sans
// Android (le dernier écrit gagne champ par champ, cases à cocher fusionnées) et stockage local
// Room chiffré par SQLCipher. La synchro entre les deux téléphones passe par [SynchroNotes].
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.androidx.room)
}

android {
    namespace = "fr.agdc.cocooning.core.notes"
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

room {
    // Schéma exporté et versionné : il servira à écrire et tester les migrations.
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(project(":core:securite"))
    api(project(":core:protocole"))
    ksp(libs.androidx.room.compiler)
    api(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
