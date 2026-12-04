// Module :core:transcription : texte des notes vocales tiré sur le téléphone, avec whisper.cpp
// (licence MIT) et le modèle Whisper base. Aucun service tiers : ni le son ni le texte ne sortent.
// Réglages et empreintes dans transcription.properties.
import java.net.URI
import java.security.MessageDigest
import java.util.Properties

plugins {
    alias(libs.plugins.android.library)
}

val reglages = Properties().apply { file("transcription.properties").inputStream().use { load(it) } }
fun reglage(cle: String): String = reglages.getProperty(cle)?.trim().orEmpty()

android {
    namespace = "fr.agdc.cocooning.core.transcription"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        minSdk = 30
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
        externalNativeBuild {
            cmake {
                arguments += listOf(
                    "-DWHISPER_URL=${reglage("whisper.url")}",
                    "-DWHISPER_SHA256=${reglage("whisper.sha256")}",
                    "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON",
                )
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

/**
 * Télécharge le modèle Whisper dans les ressources générées de l'APK, après vérification de son
 * SHA-256. Une copie vérifiée reste dans le cache Gradle : un « clean » ne le retélécharge pas.
 */
abstract class TelechargerModele : DefaultTask() {
    @get:Input abstract val adresse: Property<String>
    @get:Input abstract val empreinte: Property<String>
    @get:Internal abstract val cache: DirectoryProperty
    @get:OutputDirectory abstract val sortie: DirectoryProperty

    @TaskAction
    fun telecharger() {
        val attendue = empreinte.get().lowercase()
        require(Regex("[0-9a-f]{64}").matches(attendue)) {
            "modele.sha256 manquant dans core/transcription/transcription.properties"
        }
        val enCache = cache.file("whisper-$attendue.bin").get().asFile
        if (!enCache.isFile || sha256(enCache) != attendue) {
            enCache.parentFile.mkdirs()
            val partiel = File(enCache.path + ".partiel")
            logger.lifecycle("Téléchargement du modèle Whisper : ${adresse.get()}")
            URI(adresse.get()).toURL().openStream().use { entree ->
                partiel.outputStream().use { entree.copyTo(it) }
            }
            val obtenue = sha256(partiel)
            if (obtenue != attendue) {
                partiel.delete()
                throw GradleException("Empreinte du modèle inattendue : $obtenue au lieu de $attendue")
            }
            partiel.renameTo(enCache) || throw GradleException("Impossible de ranger $enCache")
        }
        val cible = sortie.file("whisper/modele.bin").get().asFile
        cible.parentFile.mkdirs()
        enCache.copyTo(cible, overwrite = true)
    }

    private fun sha256(fichier: File): String {
        val condense = MessageDigest.getInstance("SHA-256")
        fichier.inputStream().use { entree ->
            val tampon = ByteArray(1 shl 16)
            while (true) {
                val n = entree.read(tampon)
                if (n < 0) break
                condense.update(tampon, 0, n)
            }
        }
        return condense.digest().joinToString("") { "%02x".format(it) }
    }
}

val telechargerModele = tasks.register<TelechargerModele>("telechargerModeleWhisper") {
    adresse.set(reglage("modele.url"))
    empreinte.set(reglage("modele.sha256"))
    cache.set(File(gradle.gradleUserHomeDir, "caches/cocooning"))
    sortie.set(layout.buildDirectory.dir("generated/modele-whisper"))
}

androidComponents {
    onVariants { variante ->
        variante.sources.assets?.addGeneratedSourceDirectory(telechargerModele, TelechargerModele::sortie)
    }
}

dependencies {
    implementation(libs.kotlinx.coroutines.core)
}
