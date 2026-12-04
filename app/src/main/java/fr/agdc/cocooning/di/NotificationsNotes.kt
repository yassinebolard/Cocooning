package fr.agdc.cocooning.di

import fr.agdc.cocooning.core.notes.domaine.ChangementNote
import fr.agdc.cocooning.core.notes.domaine.GenreChangement
import fr.agdc.cocooning.core.notes.domaine.ajouter

/**
 * Les notes partagées changées par l'autre membre depuis la dernière fois que ce téléphone a
 * regardé l'onglet Notes (EF-NTF-04). Une seule notification les résume ; elle est remplacée à
 * chaque nouveau changement et oubliée quand l'onglet s'ouvre.
 *
 * Gardé en mémoire seulement : si Android ferme l'appli, la notification déjà affichée reste,
 * et la suivante repart de zéro.
 */
class NotificationsNotes {
    private val enAttente = LinkedHashMap<String, ChangementNote>()

    /** Ajoute [changements] et rend le texte de la notification, nul s'il n'y a plus rien à dire. */
    @Synchronized
    fun ajouter(changements: List<ChangementNote>, prenom: (String) -> String): String? {
        changements.forEach { enAttente.ajouter(it) }
        return texte(enAttente.values, prenom)
    }

    @Synchronized
    fun oublier() = enAttente.clear()

    companion object {
        /**
         * « Alex a ajouté « Courses » », « Alex a modifié 3 notes », ou « 3 notes modifiées » quand
         * plusieurs membres ont écrit. Une note sans titre devient « une note ».
         */
        fun texte(changements: Collection<ChangementNote>, prenom: (String) -> String): String? {
            if (changements.isEmpty()) return null
            val auteurs = changements.map { it.auteur }.distinct()
            val genres = changements.map { it.genre }.distinct()
            val genre = genres.singleOrNull() ?: GenreChangement.Modifiee
            if (auteurs.size > 1) return "${changements.size} notes ${participe(genre)}es"
            val qui = prenom(auteurs.single())
            val unique = changements.singleOrNull()
            val quoi = when {
                unique == null -> "${changements.size} notes"
                unique.titre.isBlank() -> "une note"
                else -> "« ${unique.titre} »"
            }
            return "$qui a ${participe(genre)} $quoi"
        }

        private fun participe(genre: GenreChangement) = when (genre) {
            GenreChangement.Ajoutee -> "ajouté"
            GenreChangement.Modifiee -> "modifié"
            GenreChangement.Supprimee -> "supprimé"
        }
    }
}
