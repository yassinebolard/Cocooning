package fr.agdc.cocooning.core.notes.donnees

import fr.agdc.cocooning.core.notes.domaine.Brouillon
import fr.agdc.cocooning.core.notes.domaine.Case
import fr.agdc.cocooning.core.notes.domaine.CategorieNote
import fr.agdc.cocooning.core.notes.domaine.DUREE_CORBEILLE_MS
import fr.agdc.cocooning.core.notes.domaine.Estampille
import fr.agdc.cocooning.core.notes.domaine.GenreChangement
import fr.agdc.cocooning.core.notes.domaine.Registre
import fr.agdc.cocooning.core.notes.domaine.ancien.DocumentNoteV1
import fr.agdc.cocooning.core.notes.domaine.dossierDeCategorie
import fr.agdc.cocooning.core.notes.domaine.versBrouillon
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotesRepositoryLocalTest {
    private var horloge = 1_000L
    private var ids = 0
    private var ecritures = 0

    private fun depot(source: SourceNotes = SourceMemoire(), auteur: String = "madame") =
        NotesRepositoryLocal(source, { auteur }, apresEcriture = { ecritures++ }, maintenant = { horloge }, nouvelId = { "n${++ids}" })

    @Test
    fun `creer, modifier, supprimer`() = runTest {
        val source = SourceMemoire()
        val depot = depot(source)
        val id = depot.creer()
        depot.enregistrer(id, Brouillon(titre = "Maison", cases = listOf(Case("c1", "Plombier", false))))

        val note = depot.note(id).first()!!
        assertEquals("Maison", note.titre)
        assertEquals("madame", note.modifieePar)
        assertTrue("à envoyer au serveur", source.objet(id)!!.aEnvoyer)

        depot.supprimer(id)
        assertNull(depot.note(id).first())
        assertTrue(depot.notes().first().isEmpty())
        assertEquals("chaque écriture demande une synchro", 3, ecritures)
    }

    @Test
    fun `les epinglees d'abord, puis les plus recentes`() = runTest {
        val depot = depot()
        val ancienne = depot.creer()
        horloge = 2_000
        val recente = depot.creer()
        horloge = 3_000
        val epinglee = depot.creer()
        depot.enregistrer(epinglee, Brouillon(titre = "Épinglée", epinglee = true))
        horloge = 4_000
        depot.enregistrer(recente, Brouillon(titre = "Récente"))

        assertEquals(listOf(epinglee, recente, ancienne), depot.notes().first().map { it.id })
    }

    @Test
    fun `l'horloge qui recule n'efface pas une ecriture plus recente`() = runTest {
        val depot = depot()
        val id = depot.creer()
        horloge = 5_000
        depot.enregistrer(id, Brouillon(titre = "Premier"))
        horloge = 1_000 // Heure du téléphone remise en arrière.
        depot.enregistrer(id, Brouillon(titre = "Second"))
        assertEquals("Second", depot.note(id).first()!!.titre)
    }

    @Test
    fun `une version du serveur se fusionne avec la notre`() = runTest {
        val chezMadame = SourceMemoire()
        val chezMonsieur = SourceMemoire()
        val madame = depot(chezMadame, "madame")
        val monsieur = depot(chezMonsieur, "monsieur")

        val id = madame.creer()
        monsieur.recevoirDuServeur(chezMadame.document(id)!!, seq = 1)
        assertFalse("rien de neuf pour le serveur", chezMonsieur.objet(id)!!.aEnvoyer)

        horloge = 10_000
        madame.enregistrer(id, Brouillon(titre = "Courses"))
        horloge = 11_000
        monsieur.enregistrer(id, Brouillon(texte = "Pour samedi"))

        madame.recevoirDuServeur(chezMonsieur.document(id)!!, seq = 2)
        monsieur.recevoirDuServeur(chezMadame.document(id)!!, seq = 3)

        val vueMadame = madame.note(id).first()!!
        assertEquals("Courses", vueMadame.titre)
        assertEquals("Pour samedi", vueMadame.texte)
        assertEquals(vueMadame, monsieur.note(id).first())
        assertTrue("la fusion a des écritures que le serveur n'a pas", chezMadame.objet(id)!!.aEnvoyer)
    }

    @Test
    fun `enregistrer sans changement ne marque rien`() = runTest {
        val depot = depot()
        val id = depot.creer()
        depot.enregistrer(id, Brouillon())
        assertEquals(1, ecritures)
    }

    @Test
    fun `envoyee puis modifiee pendant l'envoi, elle reste a envoyer`() = runTest {
        val source = SourceMemoire()
        val depot = depot(source)
        val id = depot.creer()
        val envoyee = source.document(id)!!
        horloge = 2_000
        depot.enregistrer(id, Brouillon(titre = "Pendant l'envoi"))
        depot.marquerEnvoye(envoyee, seq = 7)
        assertTrue(source.objet(id)!!.aEnvoyer)
        assertEquals(7, source.objet(id)!!.seqServeur)

        depot.marquerEnvoye(source.document(id)!!, seq = 8)
        assertFalse(source.objet(id)!!.aEnvoyer)
    }

    @Test
    fun `supprimer met a la corbeille, restaurer la rend, une note vide part pour de bon`() = runTest {
        val source = SourceMemoire()
        val depot = depot(source)
        val id = depot.creer()
        depot.enregistrer(id, Brouillon(titre = "Garder"))
        depot.supprimer(id)
        assertEquals(listOf("Garder"), depot.corbeille().first().map { it.titre })
        depot.restaurer(id)
        assertEquals("Garder", depot.note(id).first()?.titre)
        assertTrue(depot.corbeille().first().isEmpty())

        val vide = depot.creer()
        depot.supprimer(vide)
        assertTrue(source.document(vide)!!.supprimee.valeur)
        assertTrue("une note vide ne va pas à la corbeille", depot.corbeille().first().isEmpty())
    }

    @Test
    fun `la corbeille se purge apres trente jours`() = runTest {
        val source = SourceMemoire()
        val depot = depot(source)
        val id = depot.creer()
        depot.enregistrer(id, Brouillon(titre = "Vieille"))
        horloge = 2_000
        depot.supprimer(id)
        horloge = 2_000 + DUREE_CORBEILLE_MS - 1
        assertEquals(0, depot.purgerCorbeille())
        horloge = 2_000 + DUREE_CORBEILLE_MS
        assertEquals(1, depot.purgerCorbeille())
        assertTrue(source.document(id)!!.supprimee.valeur)
        assertTrue(depot.corbeille().first().isEmpty())
    }

    @Test
    fun `choisir une categorie cree son dossier, une seule fois`() = runTest {
        val source = SourceMemoire()
        val depot = depot(source)
        val id = depot.creer()
        depot.enregistrer(id, Brouillon(titre = "Lait", categorie = CategorieNote.Courses))
        assertEquals(dossierDeCategorie(CategorieNote.Courses), source.dossier("cat-Courses"))
        assertTrue(source.objet("cat-Courses")!!.aEnvoyer)
        assertEquals(listOf("Courses"), depot.dossiers().first().map { it.nom })
        assertEquals(CategorieNote.Courses, depot.note(id).first()?.categorie)
    }

    @Test
    fun `une note de l'ancienne table arrive convertie, avec son dossier`() = runTest {
        val source = SourceMemoire()
        val depot = depot(source, "monsieur")
        val quand = Estampille(500, "madame")
        val ancienne = DocumentNoteV1(
            id = "v1", creeLe = quand, titre = Registre("Idées resto", quand), texte = Registre("Thaï", quand),
            couleur = Registre("Miel", quand), categorie = Registre("Sorties", quand), epinglee = Registre(false, quand),
            supprimee = Registre(false, quand),
        )
        val change = depot.recevoirAncienne(ancienne)
        assertEquals(GenreChangement.Ajoutee, change?.genre)
        assertEquals("Thaï", depot.note("v1").first()?.texte)
        assertTrue("à envoyer au format 2", source.objet("v1")!!.aEnvoyer)
        assertEquals(0L, source.objet("v1")!!.seqServeur)
        assertTrue(source.objet("cat-Sorties") != null)

        // La même, relue une seconde fois : rien ne change.
        depot.marquerEnvoye(source.document("v1")!!, 4)
        assertNull(depot.recevoirAncienne(ancienne))
        assertFalse(source.objet("v1")!!.aEnvoyer)
    }
}

class NotesRepositoryLot2Test {
    private var horloge = 1_000L
    private var ids = 0
    private val source = SourceMemoire()
    private val depot = NotesRepositoryLocal(source, { "madame" }, maintenant = { horloge }, nouvelId = { "i${++ids}" })

    @Test
    fun `creation rapide d'une liste dans un dossier, puis edition en blocs`() = kotlinx.coroutines.test.runTest {
        val dossier = depot.creerDossier("  Vacances ", fr.agdc.cocooning.core.notes.domaine.CouleurNote.Ciel)
        val id = depot.creer(dossier, liste = true)
        val doc = depot.document(id).first()!!
        assertEquals(dossier, doc.dossier.valeur)
        val base = doc.versBrouillon()
        assertEquals(listOf("paragraphe", "case"), base.blocs.map { it.type })
        horloge = 2_000
        depot.enregistrer(id, base.copy(titre = "Valise"), base)
        assertEquals("Valise", depot.note(id).first()?.titre)
        assertEquals(listOf("Vacances"), depot.dossiers().first().map { it.nom })

        depot.modifierDossier(dossier, "Été", fr.agdc.cocooning.core.notes.domaine.CouleurNote.Miel)
        assertEquals(listOf("Été"), depot.dossiers().first().map { it.nom })
        depot.supprimerDossier(dossier)
        assertTrue(depot.dossiers().first().isEmpty())
        assertEquals("la note reste", "Valise", depot.note(id).first()?.titre)
    }

    @Test
    fun `vider la corbeille`() = kotlinx.coroutines.test.runTest {
        val a = depot.creer()
        depot.enregistrer(a, Brouillon(titre = "A"))
        depot.supprimer(a)
        depot.viderCorbeille()
        assertTrue(depot.corbeille().first().isEmpty())
        assertTrue(source.document(a)!!.supprimee.valeur)
    }
}
