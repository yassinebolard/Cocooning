import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Configuration de l'appli (ENF-CONF-01) : config/cocooning.properties s'il existe, sinon le modèle.
val configCocooning = Properties().apply {
    val dossier = rootProject.file("config")
    val fichier = dossier.resolve("cocooning.properties").takeIf { it.isFile } ?: dossier.resolve("cocooning.properties.example")
    fichier.inputStream().use { load(it) }
}

android {
    namespace = "fr.agdc.cocooning"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "fr.agdc.cocooning"
        minSdk = 30
        targetSdk = 37
        versionCode = 10000
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        fun config(cle: String) = "\"" + configCocooning.getProperty(cle, "").trim() + "\""
        buildConfigField("String", "SERVEUR", config("serveur.adresse"))
        buildConfigField("String", "NTFY", config("reveil.ntfy.adresse"))
        buildConfigField("String", "FIREBASE_CLE_API", config("firebase.cleApi"))
        buildConfigField("String", "FIREBASE_ID_APPLI", config("firebase.idAppli"))
        buildConfigField("String", "FIREBASE_ID_PROJET", config("firebase.idProjet"))
        buildConfigField("String", "FIREBASE_ID_EXPEDITEUR", config("firebase.idExpediteur"))

        // libsignal : seulement les téléphones réels (arm64) et l'émulateur (x86_64), ADR 0003.
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }

    // Signature de la version release : config/signature.properties (ignoré par git, modèle :
    // config/signature.properties.example). Sans ce fichier, la release est signée avec la clé de
    // debug, comme les versions installées jusqu'ici.
    val signature = rootProject.file("config/signature.properties").takeIf { it.isFile }?.let { f ->
        Properties().apply { f.inputStream().use { load(it) } }
    }
    signingConfigs {
        if (signature != null) {
            create("cocooning") {
                storeFile = rootProject.file(signature.getProperty("magasin"))
                storePassword = signature.getProperty("motDePasseMagasin")
                keyAlias = signature.getProperty("alias")
                keyPassword = signature.getProperty("motDePasseCle")
            }
        }
    }

    buildTypes {
        release {
            // Revue MASVS, décision D5 : R8 réduit et obscurcit tout le code, celui de Cocooning
            // compris (avant : seulement androidx, kotlin et kotlinx). Règles dans proguard-rules.pro.
            optimization {
                enable = true
            }
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("cocooning") ?: signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // Exigé par libsignal-android.
        isCoreLibraryDesugaringEnabled = true
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    androidResources {
        // Modèle Whisper (core:transcription) lu en continu depuis l'APK : non compressé.
        noCompress += "bin"
    }
    packaging {
        // Variante de test de libsignal et bibliothèques de bureau du jar libsignal-client : jamais dans l'APK.
        jniLibs { excludes += "**/libsignal_jni_testing.so" }
        resources { excludes += listOf("libsignal_jni*.dylib", "signal_jni*.dll", "libsignal_jni*.so") }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.kotlinx.serialization.core)
    implementation(project(":core:designsystem"))
    implementation(project(":feature:accueil"))
    implementation(project(":feature:cycle"))
    implementation(project(":feature:sauvegarde"))
    implementation(project(":feature:messages"))
    implementation(project(":feature:notes"))
    implementation(project(":feature:calendrier"))
    implementation(project(":core:agenda"))
    implementation(project(":feature:apropos"))
    implementation(project(":feature:parcours"))
    implementation(project(":feature:humeur"))
    implementation(project(":feature:configuration"))
    implementation(project(":feature:sos"))
    implementation(project(":feature:verrou"))
    implementation(project(":feature:donnees"))
    // Lecture brute des bases pour l'export des données (ENF-RGPD-03).
    implementation(libs.androidx.room.runtime)
    implementation(project(":core:profil"))
    implementation(project(":core:reseau"))
    implementation(project(":core:medias"))
    // Texte des notes vocales, sur le téléphone (whisper.cpp et modèle Whisper base).
    implementation(project(":core:transcription"))
    implementation(project(":core:synchro"))
    implementation(project(":core:messagerie"))
    implementation(project(":core:chiffrement"))
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    implementation(project(":core:cycle"))
    implementation(project(":core:securite"))
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}