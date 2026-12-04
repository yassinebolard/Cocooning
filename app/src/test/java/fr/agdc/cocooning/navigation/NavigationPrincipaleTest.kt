package fr.agdc.cocooning.navigation

import androidx.navigation3.runtime.NavKey
import fr.agdc.cocooning.feature.accueil.AccueilCle
import fr.agdc.cocooning.feature.calendrier.CalendrierCle
import fr.agdc.cocooning.feature.cycle.CycleCle
import fr.agdc.cocooning.feature.notes.NotesCle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationPrincipaleTest {

    private data object Detail : NavKey

    @Test
    fun `une pile vide commence a l'accueil`() {
        val pile = mutableListOf<NavKey>()
        val nav = NavigationPrincipale(pile)
        assertEquals(listOf<NavKey>(AccueilCle), pile)
        assertEquals(0, nav.indexOngletCourant)
    }

    @Test
    fun `changer d'onglet garde l'accueil en racine`() {
        val pile = mutableListOf<NavKey>(AccueilCle)
        val nav = NavigationPrincipale(pile)
        nav.ouvrirOnglet(MessagesCle)
        nav.ouvrir(Detail)
        nav.ouvrirOnglet(NotesCle)
        assertEquals(listOf(AccueilCle, NotesCle), pile)
        assertEquals(NotesCle, nav.ongletCourant)
        assertEquals(3, nav.indexOngletCourant)
    }

    @Test
    fun `un detail garde son onglet actif`() {
        val pile = mutableListOf<NavKey>(AccueilCle)
        val nav = NavigationPrincipale(pile)
        nav.ouvrirOnglet(CycleCle)
        nav.ouvrir(Detail)
        assertEquals(CycleCle, nav.ongletCourant)
    }

    @Test
    fun `le retour ramene a l'accueil puis rend la main au systeme`() {
        val pile = mutableListOf<NavKey>(AccueilCle)
        val nav = NavigationPrincipale(pile)
        nav.ouvrirOnglet(CalendrierCle)
        assertTrue(nav.retour())
        assertEquals(listOf<NavKey>(AccueilCle), pile)
        assertFalse(nav.retour())
    }

    @Test
    fun `revenir a l'accueil vide la pile au-dessus`() {
        val pile = mutableListOf<NavKey>(AccueilCle)
        val nav = NavigationPrincipale(pile)
        nav.ouvrirOnglet(MessagesCle)
        nav.ouvrirOnglet(0)
        assertEquals(listOf<NavKey>(AccueilCle), pile)
    }

    @Test
    fun `le S O S n'est visible que lorsque l'accueil est au-dessus`() {
        val pile = mutableListOf<NavKey>(AccueilCle)
        val nav = NavigationPrincipale(pile)
        assertTrue(nav.surAccueil)

        nav.ouvrir(Detail)
        assertFalse("détail ouvert depuis l'accueil", nav.surAccueil)
        nav.retour()
        assertTrue(nav.surAccueil)

        for (onglet in listOf(MessagesCle, CycleCle, NotesCle, CalendrierCle)) {
            nav.ouvrirOnglet(onglet)
            assertFalse("onglet $onglet", nav.surAccueil)
        }
        nav.ouvrirOnglet(AccueilCle)
        assertTrue(nav.surAccueil)
    }
}
