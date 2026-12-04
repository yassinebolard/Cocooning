package fr.agdc.cocooning.protocole.media

import fr.agdc.cocooning.protocole.contenu.ContenuClair.TypeMedia

/*
 * Limites de taille des médias après compression (cahier des charges, section 10, EF-MSG-06).
 * Elles font partie du protocole : l'expéditeur refuse au-delà, et le destinataire ignore un
 * média qui les dépasse (un téléphone trafiqué ne remplit pas le disque de l'autre).
 */
object LimitesMedias {
    private const val MO = 1_000_000L

    /** Plus grand côté d'une image après réduction. */
    const val COTE_IMAGE = 2560

    /** Qualité WebP des images. */
    const val QUALITE_IMAGE = 85

    /** Vidéo : 720p à environ 2,5 Mbit/s. */
    const val HAUTEUR_VIDEO = 720
    const val DEBIT_VIDEO = 2_500_000

    /** Note vocale : Opus mono à 32 kbit/s, 15 minutes au plus. */
    const val DEBIT_VOCAL = 32_000
    const val DUREE_VOCAL_MS = 15 * 60 * 1000L

    /** Vignette affichée avant le téléchargement : JPEG de 8 Ko au plus. */
    const val VIGNETTE_MAX = 8 * 1024
    const val COTE_VIGNETTE = 96

    /** Forme d'onde d'une note vocale : nombre de volumes au plus. */
    const val ONDE_MAX = 128

    /** Taille maximale du fichier en clair, par type. */
    fun clairMax(type: TypeMedia): Long = when (type) {
        TypeMedia.Image -> 10 * MO
        TypeMedia.Gif -> 15 * MO
        // 15 minutes à 32 kbit/s font 3,6 Mo ; la marge couvre l'entête Ogg.
        TypeMedia.Vocal -> 4 * MO
        TypeMedia.Video -> 100 * MO
    }

    /** Taille maximale du blob chiffré, par type. */
    fun chiffreMax(type: TypeMedia): Long = ChiffreurMedia.tailleChiffree(clairMax(type))
}
