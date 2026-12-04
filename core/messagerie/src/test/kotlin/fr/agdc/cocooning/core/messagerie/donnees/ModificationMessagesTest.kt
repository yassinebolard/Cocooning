package fr.agdc.cocooning.core.messagerie.donnees

import fr.agdc.cocooning.core.messagerie.domaine.ContenuMessage
import fr.agdc.cocooning.core.messagerie.domaine.ErreurMessagerie
import fr.agdc.cocooning.core.messagerie.domaine.EtatEnvoi
import fr.agdc.cocooning.core.messagerie.domaine.IdConversation
import fr.agdc.cocooning.core.messagerie.domaine.IdMembre
import fr.agdc.cocooning.core.messagerie.domaine.IdMessage
import fr.agdc.cocooning.core.messagerie.domaine.Message
import fr.agdc.cocooning.core.messagerie.domaine.MessageEntrant
import fr.agdc.cocooning.core.messagerie.domaine.TypeOperation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/** Modification d'un texte envoyé : chez l'auteur, dans la file, et chez le destinataire. */
class ModificationMessagesTest {

    private val yassine = IdMembre("yassine")
    private val alex = IdMembre("alex")
    private val couple = IdConversation("couple")
    private val t0: Instant = Instant.parse("2026-12-03T07:00:00Z")

    /** Horloge qu'on avance à la main. */
    private var maintenant = t0
    private val horloge = object : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId?): Clock = this
        override fun instant(): Instant = maintenant
    }
    private val source = SourceMessagesMemoire()
    private var compteur = 0
    private val depot = MessagerieRepositoryLocal(source, yassine, horloge, nouvelId = { IdMessage("id-${++compteur}") })

    private fun ResultatMessagerie.message(): Message = (this as ResultatMessagerie.Fait).message

    private suspend fun envoye(texte: String = "On mange à 20 h"): Message {
        val m = depot.ecrire(couple, listOf(alex), texte).message()
        depot.marquerEnvoye(m.id)
        return m
    }

    private fun texte(m: Message) = (m.contenu as ContenuMessage.Texte).corps

    @Test
    fun `un texte parti est remplace et marque modifie, le nouveau texte attend son envoi`() = runTest {
        val m = envoye()
        maintenant = t0.plusSeconds(60)
        val modifie = depot.modifier(m.id, " On mange à 21 h ").message()
        assertEquals("On mange à 21 h", texte(modifie))
        assertEquals(t0.plusSeconds(60), modifie.modifieLe)
        val op = depot.operationsAEnvoyer().single()
        assertEquals(TypeOperation.Modification, op.type)
        assertEquals(m.id, op.cible)
        assertEquals("On mange à 21 h", op.texte)
    }

    @Test
    fun `seule la derniere modification part, les textes intermediaires restent ici`() = runTest {
        val m = envoye()
        depot.modifier(m.id, "Version 2")
        depot.modifier(m.id, "Version 3")
        assertEquals(listOf("Version 3"), depot.operationsAEnvoyer().map { it.texte })
    }

    @Test
    fun `un texte identique ne change rien`() = runTest {
        val m = envoye("Coucou")
        val resultat = depot.modifier(m.id, "  Coucou ").message()
        assertNull(resultat.modifieLe)
        assertTrue(depot.operationsAEnvoyer().isEmpty())
    }

    @Test
    fun `un message pas encore parti change sans mention, et la modification suit au cas ou`() = runTest {
        val m = depot.ecrire(couple, listOf(alex), "Brouillon").message()
        val modifie = depot.modifier(m.id, "Texte final").message()
        assertNull(modifie.modifieLe)
        assertEquals(EtatEnvoi.EnAttente, modifie.etatEnvoi)
        assertEquals("Texte final", texte(depot.aEnvoyer().single()))
        assertEquals("Texte final", depot.operationsAEnvoyer().single().texte)
    }

    @Test
    fun `un message en echec change sans rien envoyer`() = runTest {
        val m = depot.ecrire(couple, listOf(alex), "Raté").message()
        depot.marquerEchec(m.id)
        assertNull(depot.modifier(m.id, "Réessayé").message().modifieLe)
        assertTrue(depot.operationsAEnvoyer().isEmpty())
    }

    @Test
    fun `apres 24 h, ni media, ni message de l'autre, ni message supprime`() = runTest {
        val m = envoye()
        maintenant = t0.plus(Duration.ofHours(24)).plusSeconds(1)
        assertEquals(ResultatMessagerie.Refuse(ErreurMessagerie.ModificationImpossible), depot.modifier(m.id, "Trop tard"))

        maintenant = t0
        depot.recevoir(MessageEntrant(IdMessage("r"), couple, alex, "Bonjour", null, t0))
        assertEquals(ResultatMessagerie.Refuse(ErreurMessagerie.PasAuteur), depot.modifier(IdMessage("r"), "Pas à moi"))

        val s = envoye("À effacer")
        depot.supprimerPourTous(s.id)
        assertEquals(ResultatMessagerie.Refuse(ErreurMessagerie.DejaSupprime), depot.modifier(s.id, "Non"))
        assertEquals(ResultatMessagerie.Refuse(ErreurMessagerie.TexteVide), depot.modifier(m.id, "   "))
    }

    @Test
    fun `supprimer pour les deux retire la modification en attente`() = runTest {
        val m = envoye()
        depot.modifier(m.id, "Oups")
        depot.supprimerPourTous(m.id)
        assertEquals(listOf(TypeOperation.Suppression), depot.operationsAEnvoyer().map { it.type })
    }

    // Chez le destinataire

    private suspend fun recu(texte: String = "Je rentre à 19 h") =
        depot.recevoir(MessageEntrant(IdMessage("r"), couple, alex, texte, null, t0)).message()

    @Test
    fun `une modification recue remplace le texte sans garder l'ancien`() = runTest {
        recu()
        val apres = depot.recevoirModification(IdMessage("r"), alex, "Je rentre à 20 h", t0.plusSeconds(30)).message()
        assertEquals("Je rentre à 20 h", texte(apres))
        assertEquals(t0.plusSeconds(30), apres.modifieLe)
        // Rien dans la base ne contient plus l'ancien texte.
        assertTrue(source.toutLeTexte().none { it.contains("19 h") })
    }

    @Test
    fun `une modification plus ancienne ou identique ne change rien`() = runTest {
        recu()
        depot.recevoirModification(IdMessage("r"), alex, "Version 3", t0.plusSeconds(60))
        val apres = depot.recevoirModification(IdMessage("r"), alex, "Version 2", t0.plusSeconds(30)).message()
        assertEquals("Version 3", texte(apres))
        // Rejouée : idempotente.
        assertEquals(t0.plusSeconds(60), depot.recevoirModification(IdMessage("r"), alex, "Version 3", t0.plusSeconds(60)).message().modifieLe)
    }

    @Test
    fun `seul l'auteur modifie, dans le delai, et rien n'est range pour un message supprime`() = runTest {
        recu()
        assertEquals(
            ResultatMessagerie.Refuse(ErreurMessagerie.PasAuteur),
            depot.recevoirModification(IdMessage("r"), yassine, "Usurpé", t0.plusSeconds(1)),
        )
        assertEquals(
            ResultatMessagerie.Refuse(ErreurMessagerie.ModificationImpossible),
            depot.recevoirModification(IdMessage("r"), alex, "Trop tard", t0.plus(Duration.ofHours(25))),
        )
        depot.supprimerPourMoi(IdMessage("r"))
        depot.recevoirModification(IdMessage("r"), alex, "Secret", t0.plusSeconds(2))
        assertTrue(source.toutLeTexte().none { it.contains("Secret") })
        assertEquals(
            ResultatMessagerie.Refuse(ErreurMessagerie.MessageInconnu),
            depot.recevoirModification(IdMessage("inconnu"), alex, "?", t0),
        )
    }

    @Test
    fun `la modification passe par le format chiffre et revient a l'identique`() = runTest {
        recu()
        val octets = FormatMessages.modification(IdMessage("op"), couple, IdMessage("r"), "Nouveau", t0.plusSeconds(5))
        val evenement = FormatMessages.lire(octets, alex)
        assertEquals(EvenementRecu.Modification(IdMessage("r"), alex, "Nouveau", t0.plusSeconds(5)), evenement)
        depot.appliquer(evenement)
        assertEquals("Nouveau", texte(depot.conversation(couple).first().single()))
    }

    private suspend fun SourceMessagesMemoire.toutLeTexte(): List<String> =
        observerConversation(couple).first().mapNotNull { (it.contenu as? ContenuMessage.Texte)?.corps }
}
