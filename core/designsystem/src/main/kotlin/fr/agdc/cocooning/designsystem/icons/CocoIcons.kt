package fr.agdc.cocooning.designsystem.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/*
 * Icônes du design système : traits arrondis de 2 dp sur une grille de 24, jamais pleines.
 * Dessinées ici pour éviter la dépendance material-icons-extended. Le trait noir est
 * remplacé par la teinte de `Icon` (LocalContentColor par défaut).
 */

private fun icone(nom: String, dessin: PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(
        name = nom,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).path(
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 2f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
        pathBuilder = dessin,
    ).build()

/** Icône décrite par un ou plusieurs tracés SVG (`d`), mêmes règles de trait que [icone]. */
private fun iconeSvg(nom: String, vararg traces: String): ImageVector {
    val b = ImageVector.Builder(
        name = nom,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    )
    traces.forEach { d ->
        b.addPath(
            pathData = addPathNodes(d),
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }
    return b.build()
}

private fun PathBuilder.cercle(cx: Float, cy: Float, r: Float) {
    moveTo(cx + r, cy)
    arcTo(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = cx - r, y1 = cy)
    arcTo(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = cx + r, y1 = cy)
    close()
}

object CocoIcons {

    /** Phase menstruelle. */
    val Goutte: ImageVector by lazy {
        icone("Goutte") {
            moveTo(12f, 3f)
            curveTo(12f, 3f, 6f, 9.5f, 6f, 14f)
            arcTo(6f, 6f, 0f, isMoreThanHalf = false, isPositiveArc = false, x1 = 18f, y1 = 14f)
            curveTo(18f, 9.5f, 12f, 3f, 12f, 3f)
            close()
        }
    }

    /** Phase folliculaire. */
    val Feuille: ImageVector by lazy {
        icone("Feuille") {
            moveTo(5f, 19f)
            curveTo(5f, 10.5f, 10.5f, 5f, 19f, 5f)
            curveTo(19f, 13.5f, 13.5f, 19f, 5f, 19f)
            close()
            moveTo(5f, 19f)
            lineTo(13f, 11f)
        }
    }

    /** Phase ovulatoire. */
    val Soleil: ImageVector by lazy {
        icone("Soleil") {
            cercle(12f, 12f, 4f)
            // Huit rayons de 7 à 9,5 unités du centre.
            val rayons = listOf(
                0f to -1f, 0.7071f to -0.7071f, 1f to 0f, 0.7071f to 0.7071f,
                0f to 1f, -0.7071f to 0.7071f, -1f to 0f, -0.7071f to -0.7071f,
            )
            for ((dx, dy) in rayons) {
                moveTo(12f + dx * 7f, 12f + dy * 7f)
                lineTo(12f + dx * 9.5f, 12f + dy * 9.5f)
            }
        }
    }

    /** Phase lutéale. */
    val Lune: ImageVector by lazy {
        icone("Lune") {
            moveTo(12f, 3f)
            arcTo(6f, 6f, 0f, isMoreThanHalf = false, isPositiveArc = false, x1 = 21f, y1 = 12f)
            arcTo(9f, 9f, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = 12f, y1 = 3f)
            close()
        }
    }

    /** Choix fait, message envoyé. */
    val Coche: ImageVector by lazy {
        icone("Coche") {
            moveTo(5f, 12.5f)
            lineTo(10f, 17.5f)
            lineTo(19f, 7f)
        }
    }

    /** Message distribué ou lu. */
    val DoubleCoche: ImageVector by lazy {
        icone("DoubleCoche") {
            moveTo(2f, 12.5f)
            lineTo(7f, 17.5f)
            lineTo(16f, 7.5f)
            moveTo(12f, 16f)
            lineTo(13.5f, 17.5f)
            lineTo(22.5f, 7.5f)
        }
    }

    /** Erreur : cercle et point d'exclamation. */
    val Alerte: ImageVector by lazy {
        icone("Alerte") {
            cercle(12f, 12f, 9f)
            moveTo(12f, 7.5f)
            lineTo(12f, 13f)
            moveTo(12f, 16.5f)
            lineTo(12f, 16.51f)
        }
    }

    /** Aide : point d'interrogation dans un cercle (explications repliées derrière un bouton). */
    val Aide: ImageVector by lazy {
        iconeSvg(
            "Aide",
            "M21 12a9 9 0 1 1-18 0a9 9 0 1 1 18 0z",
            "M9.6 9.2a2.5 2.5 0 0 1 4.8 1c0 1.7-2.4 2.2-2.4 3.6",
            "M12 17.2v.01",
        )
    }

    /** Aller plus loin dans une liste : chevron vers la droite. */
    val Chevron: ImageVector by lazy { iconeSvg("Chevron", "M9 6l6 6l-6 6") }

    // Icônes de navigation et de saisie

    private fun PathBuilder.rect(x1: Float, y1: Float, x2: Float, y2: Float) {
        moveTo(x1, y1); lineTo(x2, y1); lineTo(x2, y2); lineTo(x1, y2); close()
    }

    /** Accueil. */
    val Maison: ImageVector by lazy {
        icone("Maison") {
            moveTo(4f, 11f); lineTo(12f, 4f); lineTo(20f, 11f)
            moveTo(6f, 10f); lineTo(6f, 20f); lineTo(18f, 20f); lineTo(18f, 10f)
        }
    }

    /** Messages. */
    val Bulle: ImageVector by lazy {
        icone("Bulle") {
            moveTo(5f, 5f); lineTo(19f, 5f); lineTo(19f, 16f); lineTo(10f, 16f)
            lineTo(6f, 20f); lineTo(6f, 16f); lineTo(5f, 16f); close()
        }
    }

    /** Cycle : cadran avec une aiguille. */
    val Cycle: ImageVector by lazy {
        icone("Cycle") {
            cercle(12f, 12f, 8.5f)
            moveTo(12f, 7f); lineTo(12f, 12f); lineTo(15.5f, 14f)
        }
    }

    /** Agenda. */
    val Agenda: ImageVector by lazy {
        icone("Agenda") {
            rect(4f, 6f, 20f, 20f)
            moveTo(4f, 10f); lineTo(20f, 10f)
            moveTo(8f, 3f); lineTo(8f, 7f)
            moveTo(16f, 3f); lineTo(16f, 7f)
        }
    }

    /** Notes. */
    val Note: ImageVector by lazy {
        icone("Note") {
            rect(6f, 3f, 18f, 21f)
            moveTo(9f, 8f); lineTo(15f, 8f)
            moveTo(9f, 12f); lineTo(15f, 12f)
            moveTo(9f, 16f); lineTo(13f, 16f)
        }
    }

    /** Ajouter une pièce jointe. */
    val Plus: ImageVector by lazy {
        icone("Plus") {
            moveTo(12f, 5f); lineTo(12f, 19f)
            moveTo(5f, 12f); lineTo(19f, 12f)
        }
    }

    /** Diminuer une valeur (compteur de jours). */
    val Moins: ImageVector by lazy {
        icone("Moins") {
            moveTo(5f, 12f); lineTo(19f, 12f)
        }
    }

    /** Message vocal. */
    val Micro: ImageVector by lazy {
        icone("Micro") {
            rect(9f, 3f, 15f, 13f)
            moveTo(6f, 11f)
            arcTo(6f, 6f, 0f, isMoreThanHalf = false, isPositiveArc = false, x1 = 18f, y1 = 11f)
            moveTo(12f, 17f); lineTo(12f, 21f)
        }
    }

    /** Texte d'une note vocale : trois lignes de longueur décroissante. */
    val Transcrire: ImageVector by lazy { iconeSvg("Transcrire", "M4 6h16", "M4 12h12", "M4 18h8") }

    /** Envoyer un message. */
    val Envoyer: ImageVector by lazy {
        icone("Envoyer") {
            moveTo(5f, 12f); lineTo(19f, 12f)
            moveTo(13f, 6f); lineTo(19f, 12f); lineTo(13f, 18f)
        }
    }

    // Icônes des médias

    /** Lire un message vocal. Le triangle de lecture est la seule icône pleine du système. */
    val Lecture: ImageVector by lazy {
        ImageVector.Builder(
            name = "Lecture",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).path(
            fill = SolidColor(Color.Black),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(8f, 5f); lineTo(19f, 12f); lineTo(8f, 19f); close()
        }.build()
    }

    /** Mettre en pause. */
    val Pause: ImageVector by lazy {
        icone("Pause") {
            moveTo(9f, 5f); lineTo(9f, 19f)
            moveTo(15f, 5f); lineTo(15f, 19f)
        }
    }

    /** Fermer un message. */
    val Fermer: ImageVector by lazy {
        icone("Fermer") {
            moveTo(6f, 6f); lineTo(18f, 18f)
            moveTo(18f, 6f); lineTo(6f, 18f)
        }
    }

    /** Rechercher : loupe. */
    val Recherche: ImageVector by lazy {
        iconeSvg("Recherche", "M17 10.5a6.5 6.5 0 1 1-13 0a6.5 6.5 0 1 1 13 0z", "M15.5 15.5L20 20")
    }

    /** Répondre en citant : flèche qui revient vers la gauche. */
    val Repondre: ImageVector by lazy {
        iconeSvg("Repondre", "M9 8L4 12.5L9 17", "M4 12.5h10a6 6 0 0 1 6 6v0.5")
    }

    /** Annuler la dernière action : flèche qui repart en arrière. */
    val Annuler: ImageVector by lazy {
        iconeSvg("Annuler", "M8 5L4 9L8 13", "M4 9h10a6 6 0 0 1 0 12h-3")
    }

    /** Rétablir : flèche qui repart en avant. */
    val Retablir: ImageVector by lazy {
        iconeSvg("Retablir", "M16 5L20 9L16 13", "M20 9H10a6 6 0 0 0 0 12h3")
    }

    /** Gomme. */
    val Gomme: ImageVector by lazy {
        iconeSvg("Gomme", "M14 4l6 6l-9 9H6l-3-3z", "M9 9l6 6", "M11 19h9")
    }

    /** Copier : deux feuilles décalées. */
    val Copier: ImageVector by lazy {
        iconeSvg("Copier", "M9 9h11v11H9z", "M5 15H4V4h11v1")
    }

    /** Réagir : visage souriant. */
    val Reagir: ImageVector by lazy {
        iconeSvg("Reagir", "M21 12a9 9 0 1 1-18 0a9 9 0 1 1 18 0z", "M8 14.5c1 1.3 2.4 2 4 2s3-0.7 4-2", "M9 9.5h0.01", "M15 9.5h0.01")
    }

    /** Modifier un texte : crayon. */
    val Crayon: ImageVector by lazy {
        iconeSvg("Crayon", "M4 20h4L18.5 9.5a2.1 2.1 0 0 0-3-3L5 17v3z", "M13.5 8.5l2 2")
    }

    /** Supprimer : corbeille. */
    val Corbeille: ImageVector by lazy {
        iconeSvg("Corbeille", "M4 7h16", "M9 7V4h6v3", "M6 7l1 13h10l1-13", "M10 11v5", "M14 11v5")
    }

    /** Notes en grille. */
    val Grille: ImageVector by lazy { iconeSvg("Grille", "M4 4h7v7H4z", "M13 4h7v7h-7z", "M4 13h7v7H4z", "M13 13h7v7h-7z") }

    /** Notes en liste. */
    val Liste: ImageVector by lazy { iconeSvg("Liste", "M4 6h16", "M4 12h16", "M4 18h16") }

    /** Dossier de notes. */
    val Dossier: ImageVector by lazy { iconeSvg("Dossier", "M3 6h6l2 2h10v11H3z") }

    /** Case à cocher. */
    val CaseACocher: ImageVector by lazy { iconeSvg("CaseACocher", "M4 4h16v16H4z", "M8 12l3 3l5-6") }

    /** Liste à puces. */
    val Puce: ImageVector by lazy { iconeSvg("Puce", "M9 6h11", "M9 12h11", "M9 18h11", "M4.5 6h.5", "M4.5 12h.5", "M4.5 18h.5") }

    /** Restaurer depuis la corbeille. */
    val Restaurer: ImageVector by lazy { iconeSvg("Restaurer", "M4 12a8 8 0 1 0 2.3-5.7", "M4 4v4h4") }

    /** Dessiner : pinceau. */
    val Pinceau: ImageVector by lazy { iconeSvg("Pinceau", "M20 4L10 14", "M10 14c-3 0-4 2-4 4s-2 2-2 2c3 1 8 0 8-4z") }

    /** Épingler en haut. */
    val Epingle: ImageVector by lazy { iconeSvg("Epingle", "M9 4h6l-1 6l3 3H7l3-3z", "M12 13v7") }

    /** Mise en forme du texte. */
    val MiseEnForme: ImageVector by lazy { iconeSvg("MiseEnForme", "M4 19l5-14l5 14", "M6 14h6", "M15 19h6", "M18 9v10") }

    /** Trier. */
    val Tri: ImageVector by lazy { iconeSvg("Tri", "M7 4v16", "M4 17l3 3l3-3", "M17 20V4", "M14 7l3-3l3 3") }

    /** Monter dans une liste. */
    val Haut: ImageVector by lazy { iconeSvg("Haut", "M6 15l6-6l6 6") }

    /** Descendre dans une liste. */
    val Bas: ImageVector by lazy { iconeSvg("Bas", "M6 9l6 6l6-6") }

    /** Photo en attente d'affichage. */
    val Photo: ImageVector by lazy {
        icone("Photo") {
            rect(3f, 5f, 21f, 19f)
            cercle(9f, 10f, 2f)
            moveTo(21f, 16f); lineTo(16f, 11f); lineTo(8f, 19f)
        }
    }

    /** Prendre une photo : appareil photo. */
    val AppareilPhoto: ImageVector by lazy {
        iconeSvg("AppareilPhoto", "M4 8h3l2-3h6l2 3h3v11H4z", "M15 13a3 3 0 1 1-6 0a3 3 0 1 1 6 0z")
    }

    /** Filmer une vidéo : caméra. */
    val Video: ImageVector by lazy {
        iconeSvg("Video", "M3 7h12v10H3z", "M15 10l6-3v10l-6-3")
    }

    /** Enregistrer une copie sur le téléphone : flèche vers le bas. */
    val Enregistrer: ImageVector by lazy {
        iconeSvg("Enregistrer", "M12 4v11", "M7 10l5 5l5-5", "M5 20h14")
    }

    // Icônes de l'alerte S.O.S reçue (tracés repris de la fiche Bouton S.O.S)

    /** Alerte en cours : cloche. */
    val Cloche: ImageVector by lazy {
        iconeSvg("Cloche", "M6 16V11a6 6 0 0 1 12 0v5l2 2H4z", "M10 21h4")
    }

    /** Position : repère de carte. */
    val Repere: ImageVector by lazy {
        iconeSvg(
            "Repere",
            "M12 21s7-6.2 7-12a7 7 0 0 0-14 0c0 5.8 7 12 7 12z",
            "M14.5 9a2.5 2.5 0 1 1-5 0a2.5 2.5 0 1 1 5 0z",
        )
    }

    /** Itinéraire vers une position. */
    val Itineraire: ImageVector by lazy {
        iconeSvg("Itineraire", "M5 19L19 5", "M9 5h10v10")
    }

    /** Appel téléphonique. */
    val Telephone: ImageVector by lazy {
        iconeSvg(
            "Telephone",
            "M5 4h4l2 5-2.5 1.5a11 11 0 0 0 5 5L15 13l5 2v4a2 2 0 0 1-2 2A16 16 0 0 1 3 6a2 2 0 0 1 2-2z",
        )
    }

    /** Niveau de batterie. */
    val Batterie: ImageVector by lazy {
        iconeSvg("Batterie", "M3 7h15v10H3z", "M21 10v4")
    }

    // Icônes de la sauvegarde des clés

    /** Sauvegarde chiffrée, phrase de récupération : cadenas. */
    val Cadenas: ImageVector by lazy {
        iconeSvg("Cadenas", "M5 11h14v10H5z", "M8 11V7a4 4 0 0 1 8 0v4", "M12 15v2")
    }

    /** Fichier exporté ou à restaurer. */
    val Fichier: ImageVector by lazy {
        iconeSvg("Fichier", "M6 3h8l4 4v14H6z", "M14 3v4h4")
    }

    /** Partager un fichier (export pour le médecin) : trois points reliés. */
    val Partager: ImageVector by lazy {
        iconeSvg(
            "Partager",
            "M3 12a3 3 0 1 0 6 0a3 3 0 1 0-6 0",
            "M15 6a3 3 0 1 0 6 0a3 3 0 1 0-6 0",
            "M15 18a3 3 0 1 0 6 0a3 3 0 1 0-6 0",
            "M8.7 10.7l6.6-3.4",
            "M8.7 13.3l6.6 3.4",
        )
    }

    // Icônes du verrou de l'appli

    /** Ouvrir par empreinte. */
    val Empreinte: ImageVector by lazy {
        iconeSvg(
            "Empreinte",
            "M4.5 14a10 10 0 0 1-.5-3a8 8 0 0 1 14.6-4.5",
            "M20 11v1",
            "M7 11a5 5 0 0 1 10 0v2",
            "M9.5 11a2.5 2.5 0 0 1 5 0v3a7 7 0 0 0 1 3.5",
            "M12 11v4a6 6 0 0 0 1.5 4",
            "M7 14a9 9 0 0 0 1.5 5",
        )
    }

    /** Effacer le dernier chiffre. */
    val Effacer: ImageVector by lazy {
        iconeSvg("Effacer", "M9 5h11v14H9l-6-7z", "M16 9l-4 6", "M12 9l4 6")
    }

    // Icônes des réglages

    /** Écran Réglages : curseurs. */
    val Reglages: ImageVector by lazy {
        iconeSvg(
            "Reglages",
            "M21 4h-7", "M10 4H3", "M21 12h-9", "M8 12H3", "M21 20h-5", "M12 20H3",
            "M14 2v4", "M8 10v4", "M16 18v4",
        )
    }

    // Icônes du questionnaire du cycle : cinq visages, de très mal à très bien.

    private const val VISAGE = "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18"
    private const val YEUX = "M9 9.5v.5M15 9.5v.5"

    val VisageTresMal: ImageVector by lazy { iconeSvg("VisageTresMal", VISAGE, YEUX, "M8 17c2.5-3 5.5-3 8 0") }
    val VisageMal: ImageVector by lazy { iconeSvg("VisageMal", VISAGE, YEUX, "M9 16c2-1.5 4-1.5 6 0") }
    val VisageMoyen: ImageVector by lazy { iconeSvg("VisageMoyen", VISAGE, YEUX, "M9 15h6") }
    val VisageBien: ImageVector by lazy { iconeSvg("VisageBien", VISAGE, YEUX, "M9 14c2 1.5 4 1.5 6 0") }
    val VisageTresBien: ImageVector by lazy { iconeSvg("VisageTresBien", VISAGE, YEUX, "M8 13.5c2.5 3.5 5.5 3.5 8 0") }

    /** Température basale. */
    val Thermometre: ImageVector by lazy {
        iconeSvg("Thermometre", "M10 4a2 2 0 0 1 4 0v10a4 4 0 1 1-4 0z", "M12 9v6")
    }

    /** Graphiques : deux axes et une courbe. */
    val Graphique: ImageVector by lazy { iconeSvg("Graphique", "M4 4v16h16", "M7 15l4-4l3 3l5-6") }

    /** Énergie. */
    val Eclair: ImageVector by lazy { iconeSvg("Eclair", "M13 3L5 14h6l-1 7l8-11h-6z") }

    /** Douleur : un éclat. */
    val Douleur: ImageVector by lazy {
        iconeSvg(
            "Douleur",
            "M12 3v4M12 17v4M3 12h4M17 12h4",
            "M5.6 5.6l2.8 2.8M15.6 15.6l2.8 2.8M5.6 18.4l2.8-2.8M15.6 8.4l2.8-2.8",
        )
    }

    /** Repères à montrer à un médecin : stéthoscope. */
    val Stethoscope: ImageVector by lazy {
        iconeSvg(
            "Stethoscope",
            "M6 4H5a2 2 0 0 0-2 2v3.5a5.5 5.5 0 0 0 11 0V6a2 2 0 0 0-2-2h-1",
            "M8 15a6 6 0 1 0 12 0v-3",
            "M11 3v2", "M6 3v2",
            "M18 10a2 2 0 1 0 4 0a2 2 0 1 0-4 0",
        )
    }
}
