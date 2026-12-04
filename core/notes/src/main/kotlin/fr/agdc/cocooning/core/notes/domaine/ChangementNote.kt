package fr.agdc.cocooning.core.notes.domaine

enum class GenreChangement { Ajoutee, Modifiee, Supprimee }

/**
 * Une note partagée changée par un autre membre, telle que la synchro l'a reçue (EF-NTF-04).
 *
 * @param titre titre de la note, vide si elle n'en a pas.
 * @param auteur membre qui a écrit en dernier.
 */
data class ChangementNote(val id: String, val titre: String, val auteur: String, val genre: GenreChangement)

/**
 * Ce que l'arrivée de [recue] change pour quelqu'un qui connaissait [avant] (nul s'il ne la
 * connaissait pas) et qui voit maintenant [apres] : nul quand il n'y a rien à dire. Rien à dire si
 * le dernier auteur est [moi], si rien n'a changé, si la note est encore vide (l'autre vient de
 * la créer et n'a rien écrit), ou si elle était déjà invisible ou inconnue avant de disparaître.
 * Une note mise à la corbeille compte comme supprimée, une note restaurée comme ajoutée.
 */
fun changement(avant: DocumentNote?, apres: DocumentNote, recue: DocumentNote, moi: String): ChangementNote? {
    if (avant == apres) return null
    val auteur = recue.derniereModification.auteur
    if (auteur == moi) return null
    val avantInvisible = avant?.visible != true
    val note = apres.versNote()
    val genre = when {
        !apres.visible -> if (avantInvisible) return null else GenreChangement.Supprimee
        note.vide -> return null
        avantInvisible || avant!!.versNote().vide -> GenreChangement.Ajoutee
        else -> GenreChangement.Modifiee
    }
    val titre = (if (genre == GenreChangement.Supprimee) avant!!.versNote().titre else note.titre).trim()
    return ChangementNote(apres.id, titre, auteur, genre)
}

/**
 * Réunit les changements d'une même note : une note ajoutée puis modifiée reste « ajoutée », une
 * suppression l'emporte, et une note ajoutée puis supprimée avant d'avoir été vue disparaît.
 */
fun MutableMap<String, ChangementNote>.ajouter(nouveau: ChangementNote) {
    val ancien = this[nouveau.id]
    when {
        ancien == null -> this[nouveau.id] = nouveau
        nouveau.genre == GenreChangement.Supprimee && ancien.genre == GenreChangement.Ajoutee -> remove(nouveau.id)
        nouveau.genre == GenreChangement.Supprimee -> this[nouveau.id] = nouveau.copy(titre = nouveau.titre.ifBlank { ancien.titre })
        else -> this[nouveau.id] = nouveau.copy(genre = ancien.genre.takeIf { it == GenreChangement.Ajoutee } ?: nouveau.genre)
    }
}
