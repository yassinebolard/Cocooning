package fr.agdc.cocooning.core.notes.domaine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EditionTest {
    private fun e(temps: Long, auteur: String = "madame") = Estampille(temps, auteur)

    private val origine = nouvelleNote("n1", e(1)).appliquer(
        Brouillon(titre = "Courses", texte = "Pour samedi", cases = listOf(Case("c1", "Lait", false), Case("c2", "Pain", false))),
        e(2),
    )

    private fun BrouillonNote.bloc(id: String) = blocs.first { it.id == id }

    @Test
    fun `seul ce que j'ai change s'ecrit, ce que l'autre a change reste`() {
        val base = origine.versBrouillon()
        // Pendant que madame édite, monsieur coche « Pain » et le serveur l'apporte.
        val chezMadame = origine.appliquer(Brouillon.depuis(origine.versNote()).copy(cases = listOf(Case("c1", "Lait", false), Case("c2", "Pain", true))), e(5, "monsieur"))
        val modifie = base.copy(titre = "Courses dimanche")
        val resultat = chezMadame.appliquer(modifie, base, e(6))
        assertEquals("Courses dimanche", resultat.titre.valeur)
        assertTrue("la case cochée par monsieur reste cochée", resultat.versBrouillon().bloc("c2").cochee)
        assertEquals("aucun changement, aucune écriture", chezMadame, chezMadame.appliquer(base, base, e(7)))
    }

    @Test
    fun `ajouter, deplacer et retirer des blocs`() {
        val base = origine.versBrouillon()
        val nouveau = BlocVue("p2", TypeBloc.PARAGRAPHE, TexteRiche("Entre les deux"))
        val blocs = base.blocs.toMutableList()
        blocs.add(2, nouveau) // après « Lait »
        blocs.removeAll { it.id == "c2" }
        val resultat = origine.appliquer(base.copy(blocs = blocs), base, e(10))
        assertEquals(listOf(idParagraphePrincipal("n1"), "c1", "p2"), resultat.blocsActifs.map { it.id })
        assertTrue(resultat.blocs.getValue("c2").supprime.valeur)

        // Remonter « p2 » en tête : seules les positions nécessaires changent.
        val b2 = resultat.versBrouillon()
        val enTete = b2.copy(blocs = listOf(b2.bloc("p2")) + b2.blocs.filterNot { it.id == "p2" })
        val final = resultat.appliquer(enTete, b2, e(11))
        assertEquals(listOf("p2", idParagraphePrincipal("n1"), "c1"), final.blocsActifs.map { it.id })
        assertEquals(resultat.blocs.getValue("c1").position, final.blocs.getValue("c1").position)
    }

    @Test
    fun `deux blocs inseres au meme endroit sur deux telephones se gardent`() {
        val base = origine.versBrouillon()
        fun avec(id: String) = base.copy(blocs = base.blocs.take(1) + BlocVue(id, TypeBloc.CASE, TexteRiche(id)) + base.blocs.drop(1))
        val a = origine.appliquer(avec("xa"), base, e(10, "madame"))
        val b = origine.appliquer(avec("xb"), base, e(10, "monsieur"))
        val fusion = a.fusionner(b)
        assertEquals(fusion, b.fusionner(a))
        assertEquals(5, fusion.blocsActifs.size)
    }

    @Test
    fun `les styles suivent la frappe`() {
        val gras = TexteRiche("Bonjour Alex", listOf(Style(8, 12, GenreStyle.GRAS)))
        assertEquals(listOf(Style(10, 14, GenreStyle.GRAS)), gras.apresFrappe("Ô Bonjour Alex").styles)
        assertEquals("taper au bout prolonge", listOf(Style(8, 13, GenreStyle.GRAS)), gras.apresFrappe("Bonjour Alex!").styles)
        assertEquals(listOf(Style(8, 10, GenreStyle.GRAS)), gras.apresFrappe("Bonjour My").styles)
        assertEquals(emptyList<Style>(), gras.apresFrappe("Bonjour ").styles)
        assertEquals(listOf(Style(4, 8, GenreStyle.GRAS)), gras.apresFrappe("Bon Alex").styles)
        val debutGras = TexteRiche("Bonjour", listOf(Style(0, 3, GenreStyle.GRAS)))
        assertEquals("taper devant decale", listOf(Style(3, 6, GenreStyle.GRAS)), debutGras.apresFrappe("Oh Bonjour").styles)
    }

    @Test
    fun `basculer un style pose puis retire, et reunit les plages`() {
        val t = TexteRiche("abcdefgh")
        val a = t.basculerStyle(GenreStyle.GRAS, 0, 3).basculerStyle(GenreStyle.GRAS, 3, 5)
        assertEquals(listOf(Style(0, 5, GenreStyle.GRAS)), a.styles)
        assertTrue(a.aLeStyle(GenreStyle.GRAS, 1, 4))
        val b = a.basculerStyle(GenreStyle.GRAS, 1, 3)
        assertEquals(listOf(Style(0, 1, GenreStyle.GRAS), Style(3, 5, GenreStyle.GRAS)), b.styles)
        assertFalse(b.aLeStyle(GenreStyle.GRAS, 0, 4))
        assertEquals("sélection vide : rien", a, a.basculerStyle(GenreStyle.ITALIQUE, 2, 2))
    }
}
