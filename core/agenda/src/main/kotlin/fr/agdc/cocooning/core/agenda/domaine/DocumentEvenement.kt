package fr.agdc.cocooning.core.agenda.domaine

import fr.agdc.cocooning.core.notes.domaine.Estampille
import fr.agdc.cocooning.core.notes.domaine.Registre
import kotlinx.serialization.Serializable

/**
 * Un évènement tel qu'il est rangé et échangé entre les téléphones (EF-CAL-05) : comme une note,
 * chaque champ garde sa dernière écriture, si bien que deux modifications faites hors ligne se
 * fusionnent sans perte. Un évènement supprimé reste une pierre tombale.
 *
 * Fréquence et couleur sont rangées par leur nom : une valeur inconnue retombe sur la valeur par
 * défaut à l'affichage. [rappel] vaut [SANS_RAPPEL] quand il n'y en a pas.
 */
@Serializable
data class DocumentEvenement(
    val id: String,
    val creeLe: Estampille,
    val titre: Registre<String>,
    val lieu: Registre<String>,
    val horaire: Registre<Horaire>,
    val frequence: Registre<String>,
    val rappel: Registre<Int>,
    val couleur: Registre<String>,
    val participants: Registre<List<String>>,
    val supprime: Registre<Boolean>,
) {
    /** Fusion de deux versions du même évènement : commutative, associative et idempotente. */
    fun fusionner(autre: DocumentEvenement): DocumentEvenement {
        require(autre.id == id) { "Deux évènements différents ne se fusionnent pas." }
        return copy(
            creeLe = minOf(creeLe, autre.creeLe),
            titre = titre.fusionner(autre.titre),
            lieu = lieu.fusionner(autre.lieu),
            horaire = horaire.fusionner(autre.horaire),
            frequence = frequence.fusionner(autre.frequence),
            rappel = rappel.fusionner(autre.rappel),
            couleur = couleur.fusionner(autre.couleur),
            participants = participants.fusionner(autre.participants),
            supprime = supprime.fusionner(autre.supprime),
        )
    }

    /** La dernière écriture, tous champs confondus. */
    val derniereModification: Estampille
        get() = (listOf(creeLe) + registres().map { it.le }).max()

    private fun registres(): List<Registre<*>> = listOf(titre, lieu, horaire, frequence, rappel, couleur, participants, supprime)

    /** Écrit les champs du brouillon qui ont changé (le partage, local, n'en fait pas partie). */
    fun appliquer(brouillon: BrouillonEvenement, quand: Estampille): DocumentEvenement = copy(
        titre = titre.ecrire(brouillon.titre.trim(), quand),
        lieu = lieu.ecrire(brouillon.lieu.trim(), quand),
        horaire = horaire.ecrire(brouillon.horaire, quand),
        frequence = frequence.ecrire(brouillon.frequence.name, quand),
        rappel = rappel.ecrire(brouillon.rappelMinutes ?: SANS_RAPPEL, quand),
        couleur = couleur.ecrire(brouillon.couleur.name, quand),
        participants = participants.ecrire(brouillon.participants.distinct().sorted(), quand),
    )

    fun supprimer(quand: Estampille): DocumentEvenement = copy(supprime = supprime.ecrire(true, quand))

    fun versEvenement(prive: Boolean): Evenement = Evenement(
        id = id,
        titre = titre.valeur,
        lieu = lieu.valeur,
        horaire = horaire.valeur,
        frequence = Frequence.depuis(frequence.valeur),
        rappelMinutes = rappel.valeur.takeIf { it >= 0 },
        couleur = CouleurEvenement.depuis(couleur.valeur),
        participants = participants.valeur,
        prive = prive,
        creePar = creeLe.auteur,
        modifiePar = derniereModification.auteur,
        modifieLe = derniereModification.temps,
    )

    companion object {
        const val SANS_RAPPEL = -1

        /** Un évènement neuf, toutes ses valeurs écrites au même moment [quand]. */
        fun nouveau(id: String, brouillon: BrouillonEvenement, quand: Estampille): DocumentEvenement = DocumentEvenement(
            id = id,
            creeLe = quand,
            titre = Registre(brouillon.titre.trim(), quand),
            lieu = Registre(brouillon.lieu.trim(), quand),
            horaire = Registre(brouillon.horaire, quand),
            frequence = Registre(brouillon.frequence.name, quand),
            rappel = Registre(brouillon.rappelMinutes ?: SANS_RAPPEL, quand),
            couleur = Registre(brouillon.couleur.name, quand),
            participants = Registre(brouillon.participants.distinct().sorted(), quand),
            supprime = Registre(false, quand),
        )
    }
}
