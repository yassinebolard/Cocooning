package fr.agdc.cocooning.core.notes.domaine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FusionTest {
    private fun e(temps: Long, auteur: String = "a") = Estampille(temps, auteur)

    private val origine = nouvelleNote("n1", e(1)).appliquer(
        Brouillon(titre = "Courses", cases = listOf(Case("c1", "Lait", false), Case("c2", "Œufs", false))),
        e(2),
    )

    @Test
    fun `le dernier ecrit gagne champ par champ`() {
        // Hors ligne : madame change le titre, monsieur la couleur, chacun de son côté.
        val madame = origine.appliquer(Brouillon.depuis(origine.versNote()).copy(titre = "Courses samedi"), e(10, "madame"))
        val monsieur = origine.appliquer(Brouillon.depuis(origine.versNote()).copy(couleur = CouleurNote.Menthe), e(11, "monsieur"))

        val fusion = madame.fusionner(monsieur).versNote()

        assertEquals("Courses samedi", fusion.titre)
        assertEquals(CouleurNote.Menthe, fusion.couleur)
        assertEquals("monsieur", fusion.modifieePar)
    }

    @Test
    fun `meme champ, la plus recente ecriture gagne`() {
        val a = origine.appliquer(Brouillon.depuis(origine.versNote()).copy(texte = "avant"), e(10, "madame"))
        val b = origine.appliquer(Brouillon.depuis(origine.versNote()).copy(texte = "apres"), e(12, "monsieur"))
        assertEquals("apres", a.fusionner(b).versNote().texte)
        assertEquals("apres", b.fusionner(a).versNote().texte)
    }

    @Test
    fun `les cases a cocher se fusionnent`() {
        val base = Brouillon.depuis(origine.versNote())
        val madame = origine.appliquer(
            base.copy(cases = base.cases.map { if (it.id == "c1") it.copy(cochee = true) else it } + Case("c3", "Café", false)),
            e(10, "madame"),
        )
        val monsieur = origine.appliquer(
            base.copy(cases = base.cases.map { if (it.id == "c2") it.copy(cochee = true) else it } + Case("c4", "Pain", false)),
            e(11, "monsieur"),
        )

        val cases = madame.fusionner(monsieur).versNote().cases

        assertEquals(listOf("Lait", "Œufs", "Café", "Pain").sorted(), cases.map { it.texte }.sorted())
        assertTrue(cases.first { it.id == "c1" }.cochee)
        assertTrue(cases.first { it.id == "c2" }.cochee)
    }

    @Test
    fun `une case supprimee le reste apres fusion avec une version plus ancienne`() {
        val base = Brouillon.depuis(origine.versNote())
        val sansLait = origine.appliquer(base.copy(cases = base.cases.filterNot { it.id == "c1" }), e(10))
        assertEquals(listOf("Œufs"), sansLait.fusionner(origine).versNote().cases.map { it.texte })
        assertEquals(listOf("Œufs"), origine.fusionner(sansLait).versNote().cases.map { it.texte })
    }

    @Test
    fun `la suppression de la note gagne sur une modification plus ancienne`() {
        val modifiee = origine.appliquer(Brouillon.depuis(origine.versNote()).copy(titre = "x"), e(10, "madame"))
        val supprimee = origine.supprimerDefinitivement(e(11, "monsieur"))
        assertTrue(modifiee.fusionner(supprimee).supprimee.valeur)
    }

    @Test
    fun `la fusion est commutative, associative et idempotente`() {
        val a = origine.appliquer(Brouillon.depuis(origine.versNote()).copy(titre = "A", epinglee = true), e(10, "a"))
        val b = origine.appliquer(Brouillon.depuis(origine.versNote()).copy(titre = "B", categorie = CategorieNote.Maison), e(10, "b"))
        val c = origine.supprimerDefinitivement(e(5, "c"))

        assertEquals(a.fusionner(b), b.fusionner(a))
        assertEquals(a.fusionner(b).fusionner(c), a.fusionner(b.fusionner(c)))
        assertEquals(a, a.fusionner(a))
        // Même milliseconde : l'auteur départage, de la même façon des deux côtés.
        assertEquals("B", a.fusionner(b).versNote().titre)
    }

    @Test
    fun `un champ non touche ne s'ecrit pas`() {
        val avant = origine
        val apres = origine.appliquer(Brouillon.depuis(origine.versNote()), e(99))
        assertEquals(avant, apres)
    }

    @Test
    fun `une valeur inconnue retombe sur la valeur par defaut`() {
        val document = origine.copy(couleur = Registre("Fuchsia", e(3)), dossier = Registre("dossier-a-la-main", e(3)))
        assertEquals(CouleurNote.parDefaut, document.versNote().couleur)
        assertEquals(CategorieNote.parDefaut, document.versNote().categorie)
    }

    @Test
    fun `la palette compte au moins huit teintes`() {
        assertTrue(CouleurNote.entries.size >= 8)
    }

    // Format 2 : blocs, corbeille, dossiers

    private fun paragrapheAjoute(note: DocumentNote, id: String, texte: String, position: Double, quand: Estampille) =
        note.copy(blocs = note.blocs + (id to paragraphe(id, texte, position, quand)))

    @Test
    fun `deux paragraphes ajoutes hors ligne se gardent tous les deux, dans l'ordre des positions`() {
        val madame = paragrapheAjoute(origine, "pa", "De madame", 0.5, e(10, "madame"))
        val monsieur = paragrapheAjoute(origine, "pb", "De monsieur", 0.25, e(11, "monsieur"))
        val fusion = madame.fusionner(monsieur)
        assertEquals(fusion, monsieur.fusionner(madame))
        val paragraphes = fusion.blocsActifs.filter { it.type == TypeBloc.PARAGRAPHE }.map { it.id }
        assertEquals(listOf(idParagraphePrincipal("n1"), "pb", "pa"), paragraphes)
    }

    @Test
    fun `meme paragraphe modifie des deux cotes, le plus recent gagne en entier`() {
        val base = Brouillon.depuis(origine.versNote())
        val a = origine.appliquer(base.copy(texte = "Lait\nPain"), e(10, "madame"))
        val b = origine.appliquer(base.copy(texte = "Lait et beurre"), e(12, "monsieur"))
        assertEquals("Lait et beurre", a.fusionner(b).versNote().texte)
        assertEquals("Lait et beurre", b.fusionner(a).versNote().texte)
    }

    @Test
    fun `cocher une case et modifier son texte en meme temps se gardent`() {
        val base = Brouillon.depuis(origine.versNote())
        val cochee = origine.appliquer(base.copy(cases = base.cases.map { if (it.id == "c1") it.copy(cochee = true) else it }), e(10, "madame"))
        val renommee = origine.appliquer(base.copy(cases = base.cases.map { if (it.id == "c1") it.copy(texte = "Lait d'avoine") else it }), e(11, "monsieur"))
        val case = cochee.fusionner(renommee).versNote().cases.first { it.id == "c1" }
        assertEquals("Lait d'avoine", case.texte)
        assertTrue(case.cochee)
    }

    @Test
    fun `les styles restent dans le texte quand il raccourcit`() {
        val riche = TexteRiche("Bonjour", listOf(Style(0, 7, GenreStyle.GRAS), Style(5, 7, GenreStyle.ITALIQUE)))
        assertEquals(TexteRiche("Bon", listOf(Style(0, 3, GenreStyle.GRAS))), riche.avecTexte("Bon"))
        assertEquals(riche, riche.avecTexte("Bonjour"))
    }

    @Test
    fun `corbeille - restaurer apres coup gagne, jeter apres coup aussi`() {
        val jetee = origine.mettreALaCorbeille(e(10, "madame"))
        assertFalse(jetee.visible)
        val restauree = jetee.restaurer(e(12, "monsieur"))
        assertTrue(jetee.fusionner(restauree).visible)
        assertTrue(restauree.fusionner(jetee).visible)
        val rejetee = restauree.mettreALaCorbeille(e(13, "madame"))
        assertFalse(rejetee.fusionner(restauree).visible)
    }

    @Test
    fun `corbeille - purge apres trente jours seulement`() {
        val jetee = origine.mettreALaCorbeille(e(1_000, "madame"))
        assertFalse(jetee.aPurger(1_000 + DUREE_CORBEILLE_MS - 1))
        assertTrue(jetee.aPurger(1_000 + DUREE_CORBEILLE_MS))
        assertFalse(origine.aPurger(Long.MAX_VALUE))
        assertFalse(jetee.supprimerDefinitivement(e(2_000)).aPurger(Long.MAX_VALUE))
    }

    @Test
    fun `la categorie s'ecrit comme dossier et revient a l'identique`() {
        val maison = origine.appliquer(Brouillon.depuis(origine.versNote()).copy(categorie = CategorieNote.Maison), e(10))
        assertEquals("cat-Maison", maison.dossier.valeur)
        assertEquals(CategorieNote.Maison, maison.versNote().categorie)
        val sans = maison.appliquer(Brouillon.depuis(maison.versNote()).copy(categorie = CategorieNote.Autre), e(11))
        assertNull(sans.dossier.valeur)
    }

    @Test
    fun `les dossiers se fusionnent champ par champ`() {
        val dossier = nouveauDossier("d1", "Vacances", CouleurNote.Ciel, 1.0, e(1))
        val renomme = dossier.modifier("Vacances été", CouleurNote.Ciel, e(10, "madame"))
        val deplace = dossier.deplacer(3.0, e(11, "monsieur"))
        val fusion = renomme.fusionner(deplace)
        assertEquals(fusion, deplace.fusionner(renomme))
        assertEquals(Dossier("d1", "Vacances été", CouleurNote.Ciel, 3.0), fusion.versDossier())
        assertEquals(dossierDeCategorie(CategorieNote.Courses), dossierDeCategorie(CategorieNote.Courses))
        assertNull(dossierDeCategorie(CategorieNote.Autre))
    }

    @Test
    fun `les champs des lots suivants traversent la fusion sans se perdre`() {
        val piece = PieceJointe("m1", "Y2xl", "abcd", "image/webp", 1234, largeur = 800, hauteur = 600)
        val image = Bloc("img", TypeBloc.IMAGE, Registre(5.0, e(10)), Registre(false, e(10)), piece = Registre(piece, e(10)))
        val avecImage = origine.copy(blocs = origine.blocs + ("img" to image))
        val fusion = avecImage.fusionner(origine)
        assertEquals(piece, fusion.blocs.getValue("img").piece?.valeur)
        assertEquals("Une note avec seulement une image n'est pas vide", false, nouvelleNote("n2", e(1)).copy(blocs = mapOf("img" to image)).vide)
    }
}
