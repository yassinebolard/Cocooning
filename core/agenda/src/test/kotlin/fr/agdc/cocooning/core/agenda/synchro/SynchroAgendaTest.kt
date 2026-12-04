package fr.agdc.cocooning.core.agenda.synchro

import fr.agdc.cocooning.core.agenda.domaine.BrouillonEvenement
import fr.agdc.cocooning.core.agenda.domaine.Horaire
import fr.agdc.cocooning.core.agenda.domaine.Rappel
import fr.agdc.cocooning.core.agenda.donnees.AgendaRepositoryLocal
import fr.agdc.cocooning.core.agenda.donnees.SourceAgendaMemoire
import fr.agdc.cocooning.core.notes.synchro.LotNotes
import fr.agdc.cocooning.core.notes.synchro.NoteDistante
import fr.agdc.cocooning.core.notes.synchro.ResultatDepotNote
import fr.agdc.cocooning.core.notes.synchro.ServeurNotes
import fr.agdc.cocooning.core.notes.synchro.TrousseauCouple
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class SynchroAgendaTest {
    private class ServeurMemoire : ServeurNotes {
        val documents = linkedMapOf<String, NoteDistante>()
        private var seq = 0L

        override suspend fun relever(depuis: Long): LotNotes {
            val suivantes = documents.values.filter { it.seq > depuis }.sortedBy { it.seq }
            return LotNotes(suivantes.take(2), suite = suivantes.size > 2)
        }

        override suspend fun deposer(id: String, base: Long, contenu: ByteArray): ResultatDepotNote {
            val actuelle = documents[id]
            if ((actuelle?.seq ?: 0L) != base) return ResultatDepotNote.VersionDepassee(actuelle)
            val nouvelle = NoteDistante(id, ++seq, contenu)
            documents[id] = nouvelle
            return ResultatDepotNote.Deposee(nouvelle.seq)
        }
    }

    private class Telephone(nom: String, serveur: ServeurNotes, trousseau: TrousseauCouple, horloge: () -> Long) {
        val source = SourceAgendaMemoire()
        private var ids = 0
        val depot = AgendaRepositoryLocal(source, { nom }, maintenant = horloge, nouvelId = { "$nom-${++ids}" })
        val synchro = SynchroAgenda(depot, serveur, ChiffreurEvenements("espace-1") { trousseau })
    }

    private var horloge = 1_000L
    private val cle = TrousseauCouple.nouvelleCle()
    private val serveur = ServeurMemoire()
    private val yassine = Telephone("yassine", serveur, TrousseauCouple(mapOf(cle)), { horloge })
    private val myla = Telephone("myla", serveur, TrousseauCouple(mapOf(cle)), { horloge })

    private val brouillon = BrouillonEvenement(
        titre = "Anniversaire de Léa",
        lieu = "Lyon",
        horaire = Horaire.heures(LocalDateTime.parse("2026-12-12T19:00"), LocalDateTime.parse("2026-12-12T23:00"), ZoneId.of("Europe/Paris")),
    )

    @Test
    fun `un evenement cree chez l'un arrive chez l'autre, illisible pour le serveur`() = runTest {
        val id = yassine.depot.creer(brouillon)
        assertEquals(1, yassine.synchro.synchroniser().envoyees)
        val chiffre = serveur.documents.getValue(id).contenu.toString(Charsets.ISO_8859_1)
        assertFalse("Lyon" in chiffre || "2026-12-12" in chiffre)

        assertEquals(1, myla.synchro.synchroniser().recues)
        assertEquals("Anniversaire de Léa", myla.depot.evenement(id).first()!!.titre)
    }

    @Test
    fun `modifications des deux cotes fusionnees, suppression qui gagne partout`() = runTest {
        val id = yassine.depot.creer(brouillon)
        yassine.synchro.synchroniser()
        myla.synchro.synchroniser()

        horloge = 5_000
        yassine.depot.modifier(id, brouillon.copy(lieu = "Villeurbanne"))
        horloge = 6_000
        myla.depot.modifier(id, brouillon.copy(rappelMinutes = Rappel.UneHeure.minutes))
        yassine.synchro.synchroniser()
        myla.synchro.synchroniser()
        yassine.synchro.synchroniser()

        for (tel in listOf(yassine, myla)) {
            val e = tel.depot.evenement(id).first()!!
            assertEquals("Villeurbanne", e.lieu)
            assertEquals(60, e.rappelMinutes)
        }

        horloge = 7_000
        myla.depot.supprimer(id)
        myla.synchro.synchroniser()
        yassine.synchro.synchroniser()
        assertNull(yassine.depot.evenement(id).first())
    }

    @Test
    fun `l'evenement prive reste sur son telephone`() = runTest {
        yassine.depot.creer(brouillon.copy(prive = true))
        assertEquals(0, yassine.synchro.synchroniser().envoyees)
        assertTrue(serveur.documents.isEmpty())
    }

    @Test
    fun `sans la cle, la releve attend sans perdre sa place`() = runTest {
        yassine.depot.creer(brouillon)
        yassine.synchro.synchroniser()
        val sansCle = Telephone("autre", serveur, TrousseauCouple(emptyMap()), { horloge })
        assertEquals(1, sansCle.synchro.synchroniser().illisibles)
        assertEquals(0L, sansCle.depot.curseur())
    }
}
