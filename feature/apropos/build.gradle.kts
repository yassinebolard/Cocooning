// Module :feature:apropos : écran « À propos » (version, licence AGPL-3.0 de Cocooning et lien
// vers le code source public, composants tiers et textes de leurs licences).
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "fr.agdc.cocooning.feature.apropos"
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

/**
 * Copie dans les assets les licences rangées ailleurs dans le dépôt, sans les dupliquer : la
 * licence de Cocooning (fichier LICENSE à la racine, AGPL-3.0) et celles des polices du design
 * système. Les autres textes sont dans `src/main/assets/licences`.
 */
abstract class CopierLicences : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val licenceCocooning: RegularFileProperty

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val licencesPolices: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val dossier: DirectoryProperty

    @TaskAction
    fun copier() {
        val cible = dossier.get().asFile.resolve("licences")
        cible.deleteRecursively()
        cible.mkdirs()
        licenceCocooning.get().asFile.copyTo(cible.resolve("agpl-3.0.txt"))
        licencesPolices.files.forEach { it.copyTo(cible.resolve(it.name.lowercase())) }
    }
}

val copierLicences = tasks.register<CopierLicences>("copierLicences") {
    licenceCocooning.set(rootProject.layout.projectDirectory.file("LICENSE"))
    licencesPolices.from(rootProject.layout.projectDirectory.dir("core/designsystem/licences").asFileTree.matching { include("*.txt") })
}

androidComponents {
    onVariants { variante ->
        variante.sources.assets?.addGeneratedSourceDirectory(copierLicences, CopierLicences::dossier)
    }
}

dependencies {
    implementation(project(":core:designsystem"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.kotlinx.serialization.core)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
}
