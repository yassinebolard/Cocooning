package fr.agdc.cocooning.feature.sos

import fr.agdc.cocooning.feature.sos.domaine.DureesSos
import fr.agdc.cocooning.feature.sos.domaine.SuiviRythme
import fr.agdc.cocooning.feature.sos.domaine.attendreTour
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Passages d'un palier de batterie à l'autre pendant une alerte émise (cahier 6.9). */
class SuiviRythmeTest {
    private val normal = DureesSos.INTERVALLE_POSITION_MS
    private val economie = DureesSos.INTERVALLE_ECONOMIE_MS
    private val critique = DureesSos.INTERVALLE_CRITIQUE_MS

    @Test
    fun `descente puis remontee jusqu'au rythme normal`() {
        val suivi = SuiviRythme()
        assertNull(suivi.relever(100, false))
        assertNull(suivi.relever(16, false))
        assertEquals(economie, suivi.relever(15, false))
        assertNull(suivi.relever(10, false))
        assertNull(suivi.relever(6, false))
        assertEquals(critique, suivi.relever(5, false))
        assertNull(suivi.relever(1, false))
        // Le bug vu sur émulateur : de 5 % à 100 %, on doit repartir à 10 s.
        assertEquals(normal, suivi.relever(100, false))
        assertEquals(normal, suivi.intervalle)
    }

    @Test
    fun `remontee par paliers`() {
        val suivi = SuiviRythme()
        suivi.relever(3, false)
        assertEquals(critique, suivi.intervalle)
        assertEquals(economie, suivi.relever(6, false))
        assertEquals(normal, suivi.relever(16, false))
    }

    @Test
    fun `saut direct du normal au critique et retour`() {
        val suivi = SuiviRythme()
        assertEquals(critique, suivi.relever(4, false))
        assertEquals(normal, suivi.relever(50, false))
    }

    @Test
    fun `branche, le rythme normal revient quel que soit le niveau`() {
        val suivi = SuiviRythme()
        suivi.relever(5, false)
        assertEquals(normal, suivi.relever(5, true))
        assertEquals(critique, suivi.relever(5, false))
        assertEquals(normal, suivi.relever(12, true))
    }

    @Test
    fun `niveau inconnu, rythme normal`() {
        val suivi = SuiviRythme()
        suivi.relever(10, false)
        assertEquals(normal, suivi.relever(null, false))
    }

    @Test
    fun `change ne signale que les changements de palier`() {
        val suivi = SuiviRythme()
        assertFalse(suivi.change(80, false))
        assertFalse(suivi.change(16, false))
        assertTrue(suivi.change(15, false))
        suivi.relever(4, false)
        assertFalse(suivi.change(2, false))
        assertTrue(suivi.change(6, false))
        assertTrue(suivi.change(100, false))
        assertTrue(suivi.change(4, true))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `un changement de palier reveille l'alerte sans attendre 5 min`() = runTest {
        val reveil = Channel<Unit>(Channel.CONFLATED)
        val palier = Channel<Unit>(Channel.CONFLATED)
        var finiA = -1L
        launch {
            attendreTour(critique, reveil, palier)
            finiA = currentTime
        }
        advanceTimeBy(3_000)
        palier.trySend(Unit)
        runCurrent()
        assertEquals(3_000L, finiA)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `sans evenement, le tour attend l'intervalle complet`() = runTest {
        val reveil = Channel<Unit>(Channel.CONFLATED)
        val palier = Channel<Unit>(Channel.CONFLATED)
        attendreTour(economie, reveil, palier)
        assertEquals(economie, currentTime)
        reveil.trySend(Unit)
        attendreTour(economie, reveil, palier)
        assertEquals(economie, currentTime)
    }
}
