// Module :core:agenda : calendrier commun (EF-CAL-01 à 05). Évènements fusionnables champ par
// champ comme les notes, rangés dans une base Room chiffrée, partagés par le serveur sous la clé
// de couple, recopiés dans un agenda local « Cocooning » du téléphone (CalendarContract) et
// complétés des agendas du téléphone choisis par l'utilisateur, en lecture seule.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.androidx.room)
}

android {
    namespace = "fr.agdc.cocooning.core.agenda"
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
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    api(project(":core:notes"))
    implementation(project(":core:securite"))
    implementation(project(":core:profil"))
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    api(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.core.ktx)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
