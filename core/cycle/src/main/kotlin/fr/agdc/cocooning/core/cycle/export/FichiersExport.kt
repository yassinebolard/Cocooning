package fr.agdc.cocooning.core.cycle.export

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/**
 * Fichiers d'export du cycle (EF-CYC-13), dans `cacheDir/exports` : hors des sauvegardes
 * d'Android, jamais dans la galerie ni les Téléchargements. Ils ne quittent le téléphone que
 * lorsque madame touche « Partager » et choisit elle-même l'appli qui les reçoit.
 */
object FichiersExport {

    const val DOSSIER = "exports"

    /** Au-delà, un ancien export est effacé à l'ouverture de l'onglet Cycle. */
    const val DUREE_DE_VIE_MS = 60L * 60 * 1000

    fun dossier(context: Context): File = File(context.cacheDir, DOSSIER)

    fun autorite(context: Context): String = "${context.packageName}.export"

    /** Efface les exports plus vieux que [ageMaxMs] (tous avec 0). Ne lève jamais d'exception. */
    fun nettoyer(dossier: File, maintenantMs: Long = System.currentTimeMillis(), ageMaxMs: Long = DUREE_DE_VIE_MS) {
        runCatching {
            dossier.listFiles()?.forEach { f ->
                if (maintenantMs - f.lastModified() >= ageMaxMs) f.deleteRecursively()
            }
        }
    }

    /**
     * Écrit l'export dans un nouveau fichier, après avoir effacé tous les précédents.
     * À appeler hors du fil principal.
     */
    fun ecrire(dossier: File, contenu: ContenuExport, format: FormatExport): File {
        nettoyer(dossier, ageMaxMs = 0)
        dossier.mkdirs()
        val fichier = File(dossier, ExportCycle.nomFichier(format, contenu.au))
        fichier.outputStream().buffered().use { sortie ->
            when (format) {
                FormatExport.Pdf -> GenerateurPdf.generer(contenu, sortie)
                FormatExport.Csv -> sortie.write(GenerateurCsv.generer(contenu).toByteArray(Charsets.UTF_8))
            }
        }
        return fichier
    }

    /** Adresse temporaire du fichier, lisible seulement par l'appli que madame choisira. */
    fun uri(context: Context, fichier: File): Uri = FileProvider.getUriForFile(context, autorite(context), fichier)

    /** Sélecteur d'applis Android pour partager [fichier], avec un droit de lecture limité à ce fichier. */
    fun intentionPartage(context: Context, fichier: File, format: FormatExport): Intent {
        val adresse = uri(context, fichier)
        val envoi = Intent(Intent.ACTION_SEND).apply {
            type = format.typeMime
            putExtra(Intent.EXTRA_STREAM, adresse)
            putExtra(Intent.EXTRA_SUBJECT, ExportCycle.TITRE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(envoi, ExportCycle.TITRE).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}

/** Fournisseur de fichiers propre aux exports : il ne sert que `cacheDir/exports`. */
class FournisseurExport : FileProvider()
