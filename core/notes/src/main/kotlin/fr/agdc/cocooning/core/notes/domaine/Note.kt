package fr.agdc.cocooning.core.notes.domaine

/** Catégories proposées (EF-NOT-02), dans l'ordre des filtres. */
enum class CategorieNote(val libelle: String) {
    Courses("Courses"),
    Maison("Maison"),
    Idees("Idées"),
    Sorties("Sorties"),
    Perso("Perso"),
    Autre("Autre"),
    ;

    /**
     * Depuis le format 2, chaque catégorie est un dossier à l'identifiant fixe, le même sur les
     * deux téléphones. « Autre » veut dire « sans dossier ».
     */
    val idDossier: String? get() = if (this == Autre) null else "$PREFIXE_DOSSIER$name"

    companion object {
        val parDefaut = Autre
        const val PREFIXE_DOSSIER = "cat-"

        fun depuis(nom: String): CategorieNote = entries.firstOrNull { it.name == nom } ?: parDefaut

        /** La catégorie d'un dossier, « Autre » pour un dossier créé à la main ou aucun. */
        fun duDossier(id: String?): CategorieNote = entries.firstOrNull { id != null && it.idDossier == id } ?: parDefaut
    }
}

/**
 * Teintes de la palette (EF-NOT-02 : au moins 8). Le nom accompagne toujours la couleur à
 * l'écran : l'information n'est jamais portée par la couleur seule (ENF-ACC).
 */
enum class CouleurNote(val libelle: String) {
    Nuage("Nuage"),
    Lavande("Lavande"),
    RosePoudre("Rose poudré"),
    Peche("Pêche"),
    Miel("Miel"),
    Sauge("Sauge"),
    Menthe("Menthe"),
    Ciel("Ciel"),
    Lilas("Lilas"),
    ;

    companion object {
        val parDefaut = Nuage

        fun depuis(nom: String): CouleurNote = entries.firstOrNull { it.name == nom } ?: parDefaut
    }
}

/** Une case telle qu'on l'affiche. */
data class Case(val id: String, val texte: String, val cochee: Boolean)

/**
 * Une note telle que les écrans actuels l'affichent : la vue lisible d'un [DocumentNote].
 * [texte] est celui du premier paragraphe ; les cases viennent dans l'ordre des blocs.
 */
data class Note(
    val id: String,
    val titre: String,
    val texte: String,
    val couleur: CouleurNote,
    val categorie: CategorieNote,
    val epinglee: Boolean,
    val cases: List<Case>,
    /** Membre qui a écrit en dernier (EF-NOT-07). */
    val modifieePar: String,
    val modifieeLe: Long,
    /** Format 2 : dossier (null : sans dossier), création, verrou, tout le texte, première image. */
    val dossier: String? = null,
    val creeeLe: Long = 0,
    val verrouillee: Boolean = false,
    val apercu: String = texte,
    val vignette: PieceJointe? = null,
    val nombreVocaux: Int = 0,
    val nombreDessins: Int = 0,
) {
    val vide: Boolean get() = titre.isBlank() && texte.isBlank() && cases.none { it.texte.isNotBlank() }
}

/** Le premier paragraphe : celui que l'éditeur actuel montre sous le titre. */
internal val DocumentNote.paragraphePrincipal: Bloc? get() = blocsActifs.firstOrNull { it.type == TypeBloc.PARAGRAPHE }

fun DocumentNote.versNote(): Note {
    val derniere = derniereModification
    val actifs = blocsActifs
    return Note(
        id = id,
        titre = titre.valeur,
        texte = actifs.firstOrNull { it.type == TypeBloc.PARAGRAPHE }?.texte?.valeur?.texte.orEmpty(),
        couleur = CouleurNote.depuis(couleur.valeur),
        categorie = CategorieNote.duDossier(dossier.valeur),
        epinglee = epinglee.valeur,
        cases = actifs.filter { it.type == TypeBloc.CASE }
            .map { Case(it.id, it.texte?.valeur?.texte.orEmpty(), it.cochee?.valeur == true) },
        modifieePar = derniere.auteur,
        modifieeLe = derniere.temps,
        dossier = dossier.valeur,
        creeeLe = creeLe.temps,
        verrouillee = verrouillee.valeur,
        apercu = actifs.filter { it.type == TypeBloc.PARAGRAPHE }.mapNotNull { it.texte?.valeur?.texte?.takeIf(String::isNotBlank) }.joinToString("\n"),
        vignette = actifs.firstOrNull { it.type == TypeBloc.IMAGE || it.type == TypeBloc.DESSIN }?.piece?.valeur?.let { it.vignette ?: it },
        nombreVocaux = actifs.count { it.type == TypeBloc.VOCAL },
        nombreDessins = actifs.count { it.type == TypeBloc.DESSIN },
    )
}

/** Vraie si la note n'a rien d'écrit ni aucune pièce jointe. */
val DocumentNote.vide: Boolean
    get() = titre.valeur.isBlank() && blocsActifs.none { bloc ->
        bloc.texte?.valeur?.texte?.isNotBlank() == true || bloc.piece?.valeur != null
    }

/**
 * Ce que l'écran d'édition veut voir dans la note. [appliquer] n'écrit que les champs qui ont
 * changé, avec l'estampille du moment : un champ non touché garde son ancienne écriture et ne
 * peut pas écraser celle de l'autre téléphone.
 */
data class Brouillon(
    val titre: String = "",
    val texte: String = "",
    val couleur: CouleurNote = CouleurNote.parDefaut,
    val categorie: CategorieNote = CategorieNote.parDefaut,
    val epinglee: Boolean = false,
    val cases: List<Case> = emptyList(),
) {
    companion object {
        fun depuis(note: Note) = Brouillon(note.titre, note.texte, note.couleur, note.categorie, note.epinglee, note.cases)
    }
}

/** Les cases se rangent après le paragraphe principal, à partir de cette position. */
internal const val POSITION_PREMIERE_CASE = 1.0

/** Identifiant du premier paragraphe d'une note : fixe, pour que la conversion du format 1 soit la même partout. */
fun idParagraphePrincipal(idNote: String) = "$idNote-texte"

fun nouvelleNote(id: String, quand: Estampille): DocumentNote = DocumentNote(
    id = id,
    creeLe = quand,
    titre = Registre("", quand),
    couleur = Registre(CouleurNote.parDefaut.name, quand),
    dossier = Registre(null, quand),
    epinglee = Registre(false, quand),
    verrouillee = Registre(false, quand),
    corbeilleLe = Registre(null, quand),
    supprimee = Registre(false, quand),
    blocs = paragraphe(idParagraphePrincipal(id), "", 0.0, quand).let { mapOf(it.id to it) },
)

internal fun paragraphe(id: String, texte: String, position: Double, quand: Estampille, texteLe: Estampille = quand) = Bloc(
    id = id,
    type = TypeBloc.PARAGRAPHE,
    position = Registre(position, quand),
    supprime = Registre(false, quand),
    texte = Registre(TexteRiche(texte), texteLe),
    forme = Registre(FormeParagraphe.NORMAL, quand),
)

fun DocumentNote.appliquer(brouillon: Brouillon, quand: Estampille): DocumentNote {
    val blocsMisAJour = blocs.toMutableMap()

    // Texte : dans le premier paragraphe, créé s'il manque.
    val principal = paragraphePrincipal
    when {
        principal != null -> blocsMisAJour[principal.id] = principal.copy(
            texte = principal.texte?.let { it.ecrire(it.valeur.avecTexte(brouillon.texte), quand) }
                ?: Registre(TexteRiche(brouillon.texte), quand),
        )
        brouillon.texte.isNotEmpty() -> {
            val id = idParagraphePrincipal(id)
            val avant = (blocsActifs.minOfOrNull { it.position.valeur } ?: POSITION_PREMIERE_CASE) - 1.0
            val ancien = blocs[id]
            blocsMisAJour[id] = if (ancien == null || ancien.type != TypeBloc.PARAGRAPHE) {
                paragraphe(id, brouillon.texte, avant, quand)
            } else {
                ancien.copy(
                    position = ancien.position.ecrire(avant, quand),
                    supprime = ancien.supprime.ecrire(false, quand),
                    texte = ancien.texte?.let { it.ecrire(it.valeur.avecTexte(brouillon.texte), quand) } ?: Registre(TexteRiche(brouillon.texte), quand),
                )
            }
        }
    }

    // Cases : celles qui ne sont plus visibles sont supprimées, les autres écrites à leur rang.
    val casesActuelles = blocsActifs.filter { it.type == TypeBloc.CASE }.map { it.id }
    val visibles = brouillon.cases.map { it.id }.toSet()
    casesActuelles.filterNot { it in visibles }.forEach { id ->
        val bloc = blocsMisAJour.getValue(id)
        blocsMisAJour[id] = bloc.copy(supprime = bloc.supprime.ecrire(true, quand))
    }
    brouillon.cases.forEachIndexed { rang, case ->
        val position = POSITION_PREMIERE_CASE + rang
        val existant = blocsMisAJour[case.id]
        blocsMisAJour[case.id] = if (existant == null) {
            Bloc(
                id = case.id,
                type = TypeBloc.CASE,
                position = Registre(position, quand),
                supprime = Registre(false, quand),
                texte = Registre(TexteRiche(case.texte), quand),
                cochee = Registre(case.cochee, quand),
            )
        } else {
            existant.copy(
                texte = existant.texte?.let { it.ecrire(it.valeur.avecTexte(case.texte), quand) } ?: Registre(TexteRiche(case.texte), quand),
                cochee = existant.cochee?.ecrire(case.cochee, quand) ?: Registre(case.cochee, quand),
                // Le rang ne s'écrit que si l'ordre visible a vraiment changé.
                position = if (casesActuelles.indexOf(existant.id) == rang) existant.position else existant.position.ecrire(position, quand),
                supprime = existant.supprime.ecrire(false, quand),
            )
        }
    }

    return copy(
        titre = titre.ecrire(brouillon.titre, quand),
        couleur = couleur.ecrire(brouillon.couleur.name, quand),
        dossier = dossier.ecrire(brouillon.categorie.idDossier, quand),
        epinglee = epinglee.ecrire(brouillon.epinglee, quand),
        blocs = blocsMisAJour,
    )
}

// Corbeille (30 jours) et suppression définitive

/** Durée de séjour dans la corbeille avant la suppression définitive. */
const val DUREE_CORBEILLE_MS = 30L * 24 * 60 * 60 * 1000

fun DocumentNote.mettreALaCorbeille(quand: Estampille): DocumentNote =
    if (corbeilleLe.valeur != null) this else copy(corbeilleLe = corbeilleLe.ecrire(quand.temps, quand))

fun DocumentNote.restaurer(quand: Estampille): DocumentNote = copy(corbeilleLe = corbeilleLe.ecrire(null, quand))

/** Pierre tombale : la note disparaît des deux téléphones et ne revient plus. */
fun DocumentNote.supprimerDefinitivement(quand: Estampille): DocumentNote = copy(supprimee = supprimee.ecrire(true, quand))

/** Vraie si la note est dans la corbeille depuis plus de [DUREE_CORBEILLE_MS]. */
fun DocumentNote.aPurger(maintenant: Long): Boolean {
    val depuis = corbeilleLe.valeur ?: return false
    return !supprimee.valeur && maintenant - depuis >= DUREE_CORBEILLE_MS
}
