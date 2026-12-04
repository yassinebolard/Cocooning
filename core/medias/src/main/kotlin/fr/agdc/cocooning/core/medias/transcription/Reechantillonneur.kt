package fr.agdc.cocooning.core.medias.transcription

/**
 * Ramène un son PCM 16 bits entrelacé à du mono à [FREQUENCE_SORTIE] Hz, en flottants de -1 à 1,
 * le format qu'attend le moteur de transcription. Le son arrive par morceaux, au fil du
 * décodage : rien n'est gardé à la fréquence d'origine (une note de 15 minutes à 48 kHz
 * occuperait sinon près de 200 Mo).
 *
 * Chaque échantillon de sortie est la moyenne des échantillons d'entrée qu'il recouvre, ce qui
 * suffit à la voix (filtre passe-bas simple avant la réduction). Pur Kotlin, testé sans Android.
 */
internal class Reechantillonneur(frequenceSource: Int, private val canaux: Int) {
    init {
        require(frequenceSource > 0) { "Fréquence invalide : $frequenceSource" }
        require(canaux > 0) { "Nombre de canaux invalide : $canaux" }
    }

    /** Échantillons d'entrée par échantillon de sortie (3 pour 48 kHz). */
    private val pas = frequenceSource.toDouble() / FREQUENCE_SORTIE
    private var sortie = FloatArray(16_000)
    private var taille = 0
    private var lus = 0L
    private var somme = 0.0
    private var compte = 0
    private var dernier = 0f

    /** Ajoute [nombre] trames (un échantillon par canal) lues dans [pcm] à partir de [debut]. */
    fun ajouter(pcm: ShortArray, debut: Int = 0, nombre: Int = (pcm.size - debut) / canaux) {
        var i = debut
        repeat(nombre) {
            var mono = 0
            for (c in 0 until canaux) mono += pcm[i + c]
            i += canaux
            somme += mono.toDouble() / (canaux * 32_768.0)
            compte++
            lus++
            // Émet chaque échantillon de sortie dont la fin tombe dans l'entrée déjà lue.
            while ((taille + 1) * pas <= lus) {
                if (compte > 0) {
                    dernier = (somme / compte).toFloat()
                    somme = 0.0
                    compte = 0
                }
                emettre(dernier)
            }
        }
    }

    /** Le son à 16 kHz, avec le reste partiel de la fin. */
    fun terminer(): FloatArray {
        if (compte > 0) {
            emettre((somme / compte).toFloat())
            somme = 0.0
            compte = 0
        }
        return sortie.copyOf(taille)
    }

    private fun emettre(valeur: Float) {
        if (taille == sortie.size) sortie = sortie.copyOf(sortie.size * 2)
        sortie[taille++] = valeur
    }

    companion object {
        const val FREQUENCE_SORTIE = 16_000
    }
}
