package fr.agdc.cocooning.core.chiffrement.room

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.agdc.cocooning.core.chiffrement.AdresseAppareil
import fr.agdc.cocooning.core.chiffrement.ChangementIdentite
import fr.agdc.cocooning.core.chiffrement.ExceptionChiffrement
import fr.agdc.cocooning.core.chiffrement.MoteurSignal
import fr.agdc.cocooning.core.chiffrement.PaquetDestinataire
import fr.agdc.cocooning.core.chiffrement.TypeEnveloppe
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith

/**
 * libsignal pour Android (bibliothèque native du téléphone) sur la vraie base Room. Deux bases
 * en mémoire jouent les deux téléphones ; SQLCipher est testé par :core:securite.
 */
@RunWith(AndroidJUnit4::class)
class StockageSignalRoomTest {

    private val contexte = InstrumentationRegistry.getInstrumentation().targetContext
    private val baseYassine = Room.inMemoryDatabaseBuilder(contexte, BaseSignal::class.java).build()
    private val baseAlex = Room.inMemoryDatabaseBuilder(contexte, BaseSignal::class.java).build()

    @After
    fun fermer() {
        baseYassine.close()
        baseAlex.close()
    }

    @Test
    fun conversationChiffreeEntreDeuxTelephones() {
        val adresseYassine = AdresseAppareil("yassine")
        val adresseAlex = AdresseAppareil("alex")
        val yassine = MoteurSignal(StockageSignalRoom(baseYassine))
        val alex = MoteurSignal(StockageSignalRoom(baseAlex))
        yassine.initialiser()
        alex.initialiser()

        val publication = alex.clesAPublier()!!
        assertEquals(100, publication.preClesUniques.size)
        val paquet = PaquetDestinataire(
            publication.idEnregistrement, publication.appareil, publication.identite,
            publication.preCleSignee, publication.preCleKyber, publication.preClesUniques.first(),
        )
        assertEquals(ChangementIdentite.Nouvelle, yassine.ouvrirSession(adresseAlex, paquet))

        val ouverture = yassine.chiffrer(adresseAlex, "Bonsoir mon cœur".toByteArray())
        assertEquals(TypeEnveloppe.OuvertureSession, ouverture.type)
        assertEquals("Bonsoir mon cœur", String(alex.dechiffrer(adresseYassine, ouverture).clair))
        val reponse = alex.chiffrer(adresseYassine, "Coucou".toByteArray())
        assertEquals("Coucou", String(yassine.dechiffrer(adresseAlex, reponse).clair))

        // La pré-clé unique utilisée a été effacée ; un rejeu de l'ouverture est refusé.
        assertThrows(ExceptionChiffrement::class.java) { alex.dechiffrer(adresseYassine, ouverture) }

        // Moteur recréé sur la même base (redémarrage de l'appli) : identité et session gardées.
        val relance = MoteurSignal(StockageSignalRoom(baseAlex))
        assertFalse(relance.initialiser())
        assertArrayEquals(alex.identitePublique(), relance.identitePublique())
        val suite = yassine.chiffrer(adresseAlex, "Après redémarrage".toByteArray())
        assertEquals(TypeEnveloppe.Message, suite.type)
        assertEquals("Après redémarrage", String(relance.dechiffrer(adresseYassine, suite).clair))

        assertEquals(
            yassine.codeSecurite("yassine", "alex", alex.identitePublique()).chiffres,
            alex.codeSecurite("alex", "yassine", yassine.identitePublique()).chiffres,
        )
    }
}
