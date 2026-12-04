package fr.agdc.cocooning.core.synchro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class IdentifiantsNotificationsTest {

    /** Les membres sont des UUID (serveur, DepotEspaces). */
    private val membres = List(5_000) { UUID.randomUUID().toString() } + listOf("", "a", "elle", "lui")

    private val humeurs = 10_000 until 11_000
    private val phases = 11_000 until 12_000
    private val regles = 12_000 until 13_000

    /** Messages, synchro, écoute, notes ; S.O.S, questionnaire et alertes S.O.S ; réactions. */
    private val fixes = (100..103) + (4_200..4_555) + (100_000 until 101_000)

    @Test
    fun `humeur, phase et alerte des regles ont chacune leur plage, sans rien d'autre dedans`() {
        for (membre in membres) {
            assertTrue(NotificationsSynchro.idHumeur(membre) in humeurs)
            assertTrue(NotificationsSynchro.idCycle(membre, alerteRegles = false) in phases)
            assertTrue(NotificationsSynchro.idCycle(membre, alerteRegles = true) in regles)
        }
        for (plage in listOf(humeurs, phases, regles)) assertTrue(fixes.none { it in plage })
    }

    @Test
    fun `effacer l'humeur d'un membre ne touche jamais sa notification de cycle`() {
        // Cas réel de l'ancien calcul : un membre dont l'humeur avait le même identifiant que sa phase.
        val ancienneCollision = membres.firstOrNull { (it.hashCode() and 0xFFFF) in 1_000..1_999 }
        for (membre in membres + listOfNotNull(ancienneCollision)) {
            val ids = setOf(
                NotificationsSynchro.idHumeur(membre),
                NotificationsSynchro.idCycle(membre, alerteRegles = false),
                NotificationsSynchro.idCycle(membre, alerteRegles = true),
            )
            assertEquals(3, ids.size)
        }
    }

    @Test
    fun `un membre garde toujours les memes identifiants`() {
        val membre = UUID.randomUUID().toString()
        assertEquals(NotificationsSynchro.idHumeur(membre), NotificationsSynchro.idHumeur(membre))
        assertEquals(NotificationsSynchro.idCycle(membre, true), NotificationsSynchro.idCycle(membre, true))
    }
}
