package fr.agdc.cocooning.core.agenda.ics

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.io.InputStream

/**
 * Fichiers .ics (EF-CAL-07). L'export est écrit dans `cacheDir/ics` (hors sauvegardes d'Android,
 * jamais dans la galerie ni les Téléchargements) et ne sort que vers l'appli que l'utilisateur
 * choisit au partage, ou l'endroit qu'il choisit pour l'enregistrer.
 */
object FichiersIcs {
    const val DOSSIER = "ics"

    /** Types proposés au sélecteur de fichiers : certains gestionnaires ne connaissent pas text/calendar. */
    val TYPES_IMPORT = arrayOf("text/calendar", "text/x-vcalendar", "application/ics", "text/plain", "application/octet-stream")

    fun dossier(context: Context): File = File(context.cacheDir, DOSSIER)

    /** Écrit [texte] dans un nouveau fichier, après avoir effacé les exports précédents. Hors fil principal. */
    fun ecrire(dossier: File, nom: String, texte: String): File {
        runCatching { dossier.listFiles()?.forEach { it.deleteRecursively() } }
        dossier.mkdirs()
        return File(dossier, nom).apply { writeText(texte, Charsets.UTF_8) }
    }

    fun intentionPartage(context: Context, fichier: File): Intent {
        val adresse = FileProvider.getUriForFile(context, "${context.packageName}.ics", fichier)
        val envoi = Intent(Intent.ACTION_SEND).apply {
            type = GenerateurIcs.TYPE_MIME
            putExtra(Intent.EXTRA_STREAM, adresse)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(envoi, null).apply { addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }

    /** Lit un fichier choisi, en refusant au-delà de [AnalyseurIcs.TAILLE_MAX] octets. */
    fun lire(entree: InputStream): String {
        val sortie = java.io.ByteArrayOutputStream()
        val tampon = ByteArray(16 * 1024)
        while (true) {
            val lus = entree.read(tampon)
            if (lus < 0) break
            sortie.write(tampon, 0, lus)
            if (sortie.size() > AnalyseurIcs.TAILLE_MAX) throw FichierTropGros()
        }
        return sortie.toString(Charsets.UTF_8.name())
    }

    class FichierTropGros : Exception("Fichier .ics trop gros")
}

/** Fournisseur de fichiers propre aux exports .ics : il ne sert que `cacheDir/ics`. */
class FournisseurIcs : FileProvider()
