package fr.agdc.cocooning.core.profil

import java.text.Normalizer

/**
 * Repère, sur le téléphone seulement, un texte libre qui évoque une détresse forte (section 5.5) :
 * l'application propose alors le 3114. Aucun texte n'est envoyé ni journalisé pour cette vérification.
 */
object ExpressionsDetresse {

    /** Expressions cherchées, déjà sans accents ni majuscules. */
    val EXPRESSIONS: List<String> = listOf(
        "suicide",
        "suicider",
        "me tuer",
        "en finir",
        "mourir",
        "envie de mourir",
        "plus envie de vivre",
        "disparaitre",
        "me faire du mal",
        "je n'en peux plus",
        "j'en peux plus",
    )

    private val motifs: List<Regex> = EXPRESSIONS.map { expression ->
        val mots = expression.split(' ', '\'').filter { it.isNotEmpty() }.joinToString("[\\s']+") { Regex.escape(it) }
        Regex("(?<![\\p{L}])$mots(?![\\p{L}])")
    }

    /** Vrai si [texte] contient une des [EXPRESSIONS], sans tenir compte des accents ni des majuscules. */
    fun contient(texte: String?): Boolean {
        if (texte.isNullOrBlank()) return false
        val propre = normaliser(texte)
        return motifs.any { it.containsMatchIn(propre) }
    }

    /** Minuscules, sans accents, apostrophes typographiques ramenées à « ' », espaces simples. */
    fun normaliser(texte: String): String =
        Normalizer.normalize(texte.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace(Char(0x2019), '\'')
            .replace(Char(0x02BC), '\'')
            .replace(Regex("\\s+"), " ")
}
