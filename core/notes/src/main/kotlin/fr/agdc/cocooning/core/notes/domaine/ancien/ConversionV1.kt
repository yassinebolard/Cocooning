package fr.agdc.cocooning.core.notes.domaine.ancien

import fr.agdc.cocooning.core.notes.domaine.Bloc
import fr.agdc.cocooning.core.notes.domaine.CategorieNote
import fr.agdc.cocooning.core.notes.domaine.DocumentDossier
import fr.agdc.cocooning.core.notes.domaine.DocumentNote
import fr.agdc.cocooning.core.notes.domaine.Registre
import fr.agdc.cocooning.core.notes.domaine.TexteRiche
import fr.agdc.cocooning.core.notes.domaine.TypeBloc
import fr.agdc.cocooning.core.notes.domaine.dossierDeCategorie
import fr.agdc.cocooning.core.notes.domaine.idParagraphePrincipal
import fr.agdc.cocooning.core.notes.domaine.paragraphe

/**
 * Conversion d'une note du format 1 au format 2, **déterministe** : elle ne dépend que de la
 * note, garde chaque estampille d'origine et tire les identifiants des blocs de ceux de la note.
 * Les deux téléphones convertissent chacun de leur côté et obtiennent le même document, que la
 * fusion confond sans doublon.
 *
 * - le texte devient un seul paragraphe `<note>-texte`, en position 0, sauts de ligne compris ;
 * - chaque case devient un bloc case de même identifiant, après le texte ;
 * - la catégorie devient le dossier de même nom (`cat-Courses`...), « Autre » : sans dossier ;
 * - une note supprimée reste supprimée pour de bon (pas de corbeille rétroactive).
 */
fun DocumentNoteV1.versFormat2(): DocumentNote {
    val texteBloc = paragraphe(idParagraphePrincipal(id), texte.valeur, 0.0, creeLe, texteLe = texte.le)
    val cases = elements.values.map { e ->
        Bloc(
            id = e.id,
            type = TypeBloc.CASE,
            position = Registre(1.0 + e.position.valeur, e.position.le),
            supprime = e.supprime,
            texte = Registre(TexteRiche(e.texte.valeur), e.texte.le),
            cochee = e.cochee,
        )
    }
    return DocumentNote(
        id = id,
        creeLe = creeLe,
        titre = titre,
        couleur = couleur,
        dossier = Registre(CategorieNote.depuis(categorie.valeur).idDossier, categorie.le),
        epinglee = epinglee,
        verrouillee = Registre(false, creeLe),
        corbeilleLe = Registre(null, creeLe),
        supprimee = supprimee,
        blocs = (listOf(texteBloc) + cases).associateBy { it.id },
    )
}

/** Le dossier qu'il faut à une note convertie, ou null si elle est sans dossier. */
fun DocumentNoteV1.dossierNecessaire(): DocumentDossier? = dossierDeCategorie(CategorieNote.depuis(categorie.valeur))
