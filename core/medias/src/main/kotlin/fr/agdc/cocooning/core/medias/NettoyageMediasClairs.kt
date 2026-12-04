package fr.agdc.cocooning.core.medias

import java.io.File

/**
 * Médias en clair oubliés dans le cache (revue MASVS, STORAGE-2). Une note vocale, une vidéo
 * réencodée ou une prise de vue existent en clair quelques secondes, le temps d'être chiffrées,
 * puis sont effacées. Si Android tue l'appli à ce moment-là, le fichier reste : on le retire au
 * démarrage suivant.
 *
 * - `vocal-*.ogg` et `video-*.mp4` ne sont écrits que par l'appli elle-même : au démarrage d'un
 *   nouveau processus, aucun n'est en cours, tous sont effacés.
 * - `capture/` : l'appareil photo peut y écrire pendant qu'Android a tué l'appli, qui reçoit la
 *   photo en redémarrant. Seuls les fichiers de plus d'une heure sont effacés.
 */
object NettoyageMediasClairs {

    private val ENREGISTRES_PAR_L_APPLI = Regex("""(vocal-.+\.ogg|video-.+\.mp4)""")
    const val AGE_MIN_CAPTURE_MS = 60 * 60 * 1000L

    /** Rend le nombre de fichiers effacés. */
    fun nettoyer(cache: File, maintenant: Long = System.currentTimeMillis()): Int {
        var effaces = 0
        cache.listFiles()?.forEach { fichier ->
            if (fichier.isFile && ENREGISTRES_PAR_L_APPLI.matches(fichier.name) && fichier.delete()) effaces++
        }
        File(cache, "capture").listFiles()?.forEach { fichier ->
            if (fichier.isFile && maintenant - fichier.lastModified() > AGE_MIN_CAPTURE_MS && fichier.delete()) effaces++
        }
        return effaces
    }
}
