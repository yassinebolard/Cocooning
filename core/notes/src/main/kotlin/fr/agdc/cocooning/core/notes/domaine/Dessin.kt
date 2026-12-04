package fr.agdc.cocooning.core.notes.domaine

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

object OutilDessin {
    const val STYLO = "stylo"
    const val SURLIGNEUR = "surligneur"
}

/**
 * Un trait, au doigt ou au stylet. [points] : x, y et pression à la suite, x et y entre 0 et 1
 * (fraction de la largeur de la feuille), la pression entre 0 et 1. [couleur] : ARGB.
 */
@Serializable
data class Trait(val outil: String, val couleur: Long, val epaisseur: Float, val points: List<Float>) {
    val nombrePoints: Int get() = points.size / 3
}

/**
 * Un dessin de note (lot 4) : la feuille fait [ratio] de haut pour 1 de large. Les traits sont
 * gardés pour pouvoir reprendre le dessin ; une image PNG l'accompagne pour l'afficher.
 */
@Serializable
data class Dessin(val ratio: Float = 4f / 3f, val traits: List<Trait> = emptyList()) {
    fun encoder(): ByteArray = json.encodeToString(serializer(), this).toByteArray()

    companion object {
        const val TYPE = "application/vnd.cocooning.dessin+json"
        private val json = Json { ignoreUnknownKeys = true }

        fun decoder(octets: ByteArray): Dessin? = runCatching { json.decodeFromString(serializer(), octets.decodeToString()) }.getOrNull()
    }
}

/** Retire les traits que la gomme touche, à [rayon] près (même unité que les points). */
fun Dessin.gommer(x: Float, y: Float, rayon: Float): Dessin {
    val r2 = rayon * rayon
    val restants = traits.filterNot { t ->
        (0 until t.nombrePoints).any { i ->
            val dx = t.points[i * 3] - x
            val dy = t.points[i * 3 + 1] - y
            dx * dx + dy * dy <= r2
        }
    }
    return if (restants.size == traits.size) this else copy(traits = restants)
}
