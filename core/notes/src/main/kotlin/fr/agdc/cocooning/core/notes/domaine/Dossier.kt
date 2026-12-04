package fr.agdc.cocooning.core.notes.domaine

/** Un dossier tel qu'on l'affiche. */
data class Dossier(val id: String, val nom: String, val couleur: CouleurNote, val position: Double)

fun DocumentDossier.versDossier() = Dossier(id, nom.valeur, CouleurNote.depuis(couleur.valeur), position.valeur)

fun nouveauDossier(id: String, nom: String, couleur: CouleurNote, position: Double, quand: Estampille) = DocumentDossier(
    id = id,
    creeLe = quand,
    nom = Registre(nom, quand),
    couleur = Registre(couleur.name, quand),
    position = Registre(position, quand),
    supprime = Registre(false, quand),
)

fun DocumentDossier.modifier(nom: String, couleur: CouleurNote, quand: Estampille) = copy(
    nom = this.nom.ecrire(nom, quand),
    couleur = this.couleur.ecrire(couleur.name, quand),
)

fun DocumentDossier.deplacer(position: Double, quand: Estampille) = copy(position = this.position.ecrire(position, quand))

fun DocumentDossier.supprimer(quand: Estampille) = copy(supprime = supprime.ecrire(true, quand))

/** Estampille des dossiers nés d'une catégorie : la même partout, plus ancienne que toute écriture. */
val ESTAMPILLE_CATEGORIES = Estampille(0, "cocooning")

private val couleurDesCategories = mapOf(
    CategorieNote.Courses to CouleurNote.Sauge,
    CategorieNote.Maison to CouleurNote.Ciel,
    CategorieNote.Idees to CouleurNote.Miel,
    CategorieNote.Sorties to CouleurNote.Peche,
    CategorieNote.Perso to CouleurNote.Lavande,
)

/**
 * Le dossier d'une catégorie du format 1, identique sur les deux téléphones (identifiant,
 * contenu et estampille fixes) : chacun peut le créer sans doublon. Nul pour « Autre ».
 */
fun dossierDeCategorie(categorie: CategorieNote): DocumentDossier? {
    val id = categorie.idDossier ?: return null
    return nouveauDossier(
        id = id,
        nom = categorie.libelle,
        couleur = couleurDesCategories[categorie] ?: CouleurNote.parDefaut,
        position = categorie.ordinal.toDouble(),
        quand = ESTAMPILLE_CATEGORIES,
    )
}
