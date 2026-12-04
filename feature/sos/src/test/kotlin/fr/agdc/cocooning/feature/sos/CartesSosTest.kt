package fr.agdc.cocooning.feature.sos

import fr.agdc.cocooning.feature.sos.domaine.AlerteEmise
import fr.agdc.cocooning.feature.sos.domaine.AlerteRecueSos
import fr.agdc.cocooning.feature.sos.domaine.DureesSos
import fr.agdc.cocooning.feature.sos.domaine.EtatSos
import fr.agdc.cocooning.feature.sos.domaine.RaisonFin
import fr.agdc.cocooning.feature.sos.domaine.ReglesSos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Cartes de l'accueil pendant une alerte (cahier 6.10). */
class CartesSosTest {
    private val t0 = 1_800_000_000_000L
    private val emise = AlerteEmise(id = "a1", test = false, declencheeLe = t0)
    private fun recue(id: String = "b1", declencheeLe: Long = t0) =
        AlerteRecueSos(id = id, auteur = "m", test = false, declencheeLe = declencheeLe, recueLe = declencheeLe, sonne = true)

    @Test
    fun `rien sans alerte`() {
        val cartes = CartesSos.depuis(EtatSos(), t0)
        assertNull(cartes.emise)
        assertNull(cartes.recue)
    }

    @Test
    fun `mon alerte montree a sa carte`() {
        assertEquals("a1", CartesSos.depuis(EtatSos(emise = emise), t0 + 1_000).emise?.id)
    }

    @Test
    fun `une alerte cachee par Arreter n'a pas de carte, et la remontrer la rend`() {
        val cachee = ReglesSos.arretDemande(EtatSos(emise = emise), t0 + 5_000)
        assertTrue(cachee.emissionEnCours)
        assertNull(CartesSos.depuis(cachee, t0 + 6_000).emise)
        assertEquals("a1", CartesSos.depuis(ReglesSos.reafficher(cachee), t0 + 7_000).emise?.id)
    }

    @Test
    fun `mon alerte finie n'a plus de carte`() {
        val finie = ReglesSos.arreter(EtatSos(emise = emise), t0 + 5_000, RaisonFin.Partenaire)
        assertNull(CartesSos.depuis(finie, t0 + 6_000).emise)
    }

    @Test
    fun `l'alerte recue en cours a sa carte, meme vue, jusqu'a sa fin`() {
        val vue = recue().copy(vueLe = t0 + 2_000)
        assertEquals("b1", CartesSos.depuis(EtatSos(recues = listOf(vue)), t0 + 3_000).recue?.id)
        val finie = vue.copy(termineeLe = t0 + 4_000)
        assertNull(CartesSos.depuis(EtatSos(recues = listOf(finie)), t0 + 5_000).recue)
        val close = vue.copy(closeLe = t0 + 4_000)
        assertNull(CartesSos.depuis(EtatSos(recues = listOf(close)), t0 + 5_000).recue)
        assertNull(CartesSos.depuis(EtatSos(recues = listOf(vue)), t0 + DureesSos.DUREE_MAX_MS + DureesSos.INTERVALLE_CRITIQUE_MS + 1).recue)
    }

    @Test
    fun `la plus recente des alertes recues en cours`() {
        val etat = EtatSos(recues = listOf(recue("b1", t0), recue("b2", t0 + 60_000)))
        assertEquals("b2", CartesSos.depuis(etat, t0 + 61_000).recue?.id)
    }

    @Test
    fun `les textes suivent les accuses`() {
        assertTrue(TextesCartesSos.detailEmise(emise, "Yassine").startsWith("Pas encore partie"))
        assertTrue(TextesCartesSos.detailEmise(emise.copy(envoyeeLe = t0, recueLe = t0, vueLe = t0), "Yassine").startsWith("Vue par Yassine."))
        assertEquals("Ton essai S.O.S est en cours", TextesCartesSos.titreEmise(emise.copy(test = true)))
        assertEquals("S.O.S : Myla a besoin d'aide", TextesCartesSos.titreRecue(recue(), "Myla"))
        assertTrue(TextesCartesSos.detailRecue(recue().copy(arretDemandeLe = t0), "Myla").contains("l'alerte continue"))
    }

    @Test
    fun `aucun tiret cadratin dans les textes`() {
        val textes = listOf(
            TextesCartesSos.titreEmise(emise), TextesCartesSos.detailEmise(emise, "Y"),
            TextesCartesSos.titreRecue(recue(), "M"), TextesCartesSos.detailRecue(recue(), "M"),
        )
        assertFalse(textes.any { '—' in it })
    }
}
