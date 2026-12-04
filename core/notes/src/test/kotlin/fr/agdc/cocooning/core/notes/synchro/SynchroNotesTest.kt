package fr.agdc.cocooning.core.notes.synchro

import fr.agdc.cocooning.core.notes.domaine.Brouillon
import fr.agdc.cocooning.core.notes.domaine.Case
import fr.agdc.cocooning.core.notes.domaine.ChangementNote
import fr.agdc.cocooning.core.notes.domaine.GenreChangement
import fr.agdc.cocooning.core.notes.domaine.CouleurNote
import fr.agdc.cocooning.core.notes.donnees.Flux
import fr.agdc.cocooning.core.notes.donnees.FormatCarnet
import fr.agdc.cocooning.core.notes.donnees.NotesRepositoryLocal
import fr.agdc.cocooning.core.notes.donnees.Rangee
import fr.agdc.cocooning.core.notes.domaine.CategorieNote
import fr.agdc.cocooning.core.notes.domaine.DocumentNote
import fr.agdc.cocooning.core.notes.domaine.Estampille
import fr.agdc.cocooning.core.notes.domaine.Registre
import fr.agdc.cocooning.core.notes.domaine.ancien.DocumentNoteV1
import fr.agdc.cocooning.core.notes.domaine.ancien.ElementListeV1
import fr.agdc.cocooning.core.notes.donnees.SourceMemoire
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SynchroNotesTest {

    /** Le serveur, comme DepotNotes : dernière version par note, numéro d'ordre, contrôle de version. */
    private class ServeurMemoire : ServeurNotes {
        val notes = linkedMapOf<String, NoteDistante>()
        private var seq = 0L
        var avantDepot: suspend () -> Unit = {}

        override suspend fun relever(depuis: Long): LotNotes {
            val suivantes = notes.values.filter { it.seq > depuis }.sortedBy { it.seq }
            return LotNotes(suivantes.take(2), suite = suivantes.size > 2)
        }

        override suspend fun deposer(id: String, base: Long, contenu: ByteArray): ResultatDepotNote {
            val avant = avantDepot
            avantDepot = {}
            avant()
            val actuelle = notes[id]
            if ((actuelle?.seq ?: 0L) != base) return ResultatDepotNote.VersionDepassee(actuelle)
            val nouvelle = NoteDistante(id, ++seq, contenu)
            notes[id] = nouvelle
            return ResultatDepotNote.Deposee(nouvelle.seq)
        }
    }

    private class Telephone(
        nom: String,
        serveur: ServeurNotes,
        var trousseau: TrousseauCouple,
        horloge: () -> Long,
        ancienServeur: ServeurNotes? = null,
        val source: SourceMemoire = SourceMemoire(),
    ) {
        private var ids = 0
        val depot = NotesRepositoryLocal(source, { nom }, maintenant = horloge, nouvelId = { "$nom-${++ids}" })
        val synchro = SynchroNotes(
            depot,
            serveur,
            ChiffreurCarnet("espace-1") { trousseau },
            ancienServeur?.let { AncienneTable(it, ChiffreurNotes("espace-1") { trousseau }) },
        )
    }

    private var horloge = 1_000L
    private val cle = TrousseauCouple.nouvelleCle()
    private val serveur = ServeurMemoire()
    private val madame = Telephone("madame", serveur, TrousseauCouple(mapOf(cle)), { horloge })
    private val monsieur = Telephone("monsieur", serveur, TrousseauCouple(mapOf(cle)), { horloge })

    @Test
    fun `une note ecrite chez l'un arrive chez l'autre, chiffree sur le serveur`() = runTest {
        val id = madame.depot.creer()
        madame.depot.enregistrer(id, Brouillon(titre = "Courses", cases = listOf(Case("c1", "Lait", false))))
        assertEquals(1, madame.synchro.synchroniser().envoyees)

        val chiffre = serveur.notes.getValue(id).contenu.toString(Charsets.ISO_8859_1)
        assertFalse("le serveur ne lit pas la note", "Courses" in chiffre || "Lait" in chiffre)

        assertEquals(1, monsieur.synchro.synchroniser().recues)
        assertEquals("Courses", monsieur.depot.note(id).first()!!.titre)
        assertEquals(0, monsieur.synchro.synchroniser().envoyees)
    }

    @Test
    fun `les changements de l'autre sont rapportes pour la notification, jamais les siens`() = runTest {
        val id = madame.depot.creer()
        madame.depot.enregistrer(id, Brouillon(titre = "Courses"))
        madame.synchro.synchroniser()
        // Première relève de monsieur (nouveau téléphone) : rien n'est une nouveauté.
        assertEquals(emptyList<ChangementNote>(), monsieur.synchro.synchroniser().changements)

        horloge = 5_000
        madame.depot.enregistrer(id, Brouillon(titre = "Courses samedi"))
        madame.depot.creer() // encore vide : pas de notification
        val autre = madame.depot.creer()
        madame.depot.enregistrer(autre, Brouillon(texte = "Appeler le plombier"))
        assertEquals(emptyList<ChangementNote>(), madame.synchro.synchroniser().changements)

        assertEquals(
            listOf(
                ChangementNote(id, "Courses samedi", "madame", GenreChangement.Modifiee),
                ChangementNote(autre, "", "madame", GenreChangement.Ajoutee),
            ),
            monsieur.synchro.synchroniser().changements.sortedByDescending { it.genre },
        )
        assertEquals(emptyList<ChangementNote>(), monsieur.synchro.synchroniser().changements)

        horloge = 6_000
        madame.depot.supprimer(id)
        madame.synchro.synchroniser()
        assertEquals(
            listOf(ChangementNote(id, "Courses samedi", "madame", GenreChangement.Supprimee)),
            monsieur.synchro.synchroniser().changements,
        )
        // Madame relit sa propre suppression revenue du serveur : rien pour elle.
        assertEquals(emptyList<ChangementNote>(), madame.synchro.synchroniser().changements)
    }

    @Test
    fun `modifications hors ligne des deux cotes, fusionnees champ par champ`() = runTest {
        val id = madame.depot.creer()
        madame.depot.enregistrer(id, Brouillon(titre = "Courses", cases = listOf(Case("c1", "Lait", false), Case("c2", "Pain", false))))
        madame.synchro.synchroniser()
        monsieur.synchro.synchroniser()

        horloge = 10_000
        val base = Brouillon.depuis(madame.depot.note(id).first()!!)
        madame.depot.enregistrer(id, base.copy(titre = "Courses samedi", cases = base.cases.map { if (it.id == "c1") it.copy(cochee = true) else it }))
        horloge = 11_000
        monsieur.depot.enregistrer(id, base.copy(couleur = CouleurNote.Menthe, cases = base.cases.map { if (it.id == "c2") it.copy(cochee = true) else it }))

        madame.synchro.synchroniser()
        // Monsieur envoie sur une version dépassée : il reçoit celle de madame, fusionne, renvoie.
        monsieur.synchro.synchroniser()
        madame.synchro.synchroniser()

        val chezMadame = madame.depot.note(id).first()!!
        val chezMonsieur = monsieur.depot.note(id).first()!!
        assertEquals(chezMadame, chezMonsieur)
        assertEquals("Courses samedi", chezMadame.titre)
        assertEquals(CouleurNote.Menthe, chezMadame.couleur)
        assertTrue(chezMadame.cases.all { it.cochee })
        assertTrue(madame.depot.aEnvoyer().isEmpty())
        assertTrue(monsieur.depot.aEnvoyer().isEmpty())
    }

    @Test
    fun `une ecriture arrivee pendant l'envoi n'est jamais ecrasee`() = runTest {
        val id = madame.depot.creer()
        madame.synchro.synchroniser()
        monsieur.synchro.synchroniser()

        horloge = 20_000
        madame.depot.enregistrer(id, Brouillon(titre = "Titre de madame"))
        horloge = 21_000
        monsieur.depot.enregistrer(id, Brouillon(texte = "Texte de monsieur"))
        // Juste avant que madame dépose, monsieur passe devant.
        serveur.avantDepot = { monsieur.synchro.synchroniser() }
        madame.synchro.synchroniser()
        monsieur.synchro.synchroniser()

        val finale = monsieur.depot.note(id).first()!!
        assertEquals("Titre de madame", finale.titre)
        assertEquals("Texte de monsieur", finale.texte)
        assertEquals(finale, madame.depot.note(id).first())
    }

    @Test
    fun `la suppression passe d'un telephone a l'autre`() = runTest {
        val id = madame.depot.creer()
        madame.depot.enregistrer(id, Brouillon(titre = "À jeter"))
        madame.synchro.synchroniser()
        monsieur.synchro.synchroniser()
        monsieur.depot.supprimer(id)
        monsieur.synchro.synchroniser()
        madame.synchro.synchroniser()
        assertNull(madame.depot.note(id).first())
    }

    @Test
    fun `sans la cle, la releve attend sans perdre la note`() = runTest {
        monsieur.trousseau = TrousseauCouple(emptyMap())
        val id = madame.depot.creer()
        madame.depot.enregistrer(id, Brouillon(titre = "Secret"))
        madame.synchro.synchroniser()

        val rapport = monsieur.synchro.synchroniser()
        assertEquals(1, rapport.illisibles)
        assertNull(monsieur.depot.note(id).first())
        assertEquals("le curseur n'avance pas", 0L, monsieur.depot.curseur(Flux.Carnet))

        monsieur.trousseau = TrousseauCouple(mapOf(cle))
        monsieur.synchro.synchroniser()
        assertEquals("Secret", monsieur.depot.note(id).first()!!.titre)
    }

    @Test
    fun `releve par pages`() = runTest {
        repeat(5) { madame.depot.creer().also { id -> madame.depot.enregistrer(id, Brouillon(titre = "Note $it")) } }
        madame.synchro.synchroniser()
        assertEquals(5, monsieur.synchro.synchroniser().recues)
        assertEquals(5, monsieur.depot.notes().first().size)
    }

    @Test
    fun `deux cles de couple creees chacun de son cote, tout reste lisible`() = runTest {
        val cleMonsieur = TrousseauCouple.nouvelleCle()
        madame.trousseau = TrousseauCouple(mapOf(cle))
        monsieur.trousseau = TrousseauCouple(mapOf(cleMonsieur))
        val deMadame = madame.depot.creer().also { madame.depot.enregistrer(it, Brouillon(titre = "De madame")) }
        val deMonsieur = monsieur.depot.creer().also { monsieur.depot.enregistrer(it, Brouillon(titre = "De monsieur")) }
        madame.synchro.synchroniser()
        monsieur.synchro.synchroniser()

        // Les trousseaux s'échangent par Signal : chacun finit avec les deux clés.
        madame.trousseau = madame.trousseau.avec(monsieur.trousseau.cles).first
        monsieur.trousseau = monsieur.trousseau.avec(madame.trousseau.cles).first
        assertEquals(madame.trousseau.active!!.first, monsieur.trousseau.active!!.first)
        madame.synchro.synchroniser()
        monsieur.synchro.synchroniser()

        assertNotNull(madame.depot.note(deMonsieur).first())
        assertNotNull(monsieur.depot.note(deMadame).first())
    }

    // Passage au format 2

    private fun noteV1(
        id: String,
        titre: String,
        temps: Long,
        categorie: String = "Courses",
        cases: Map<String, Boolean> = emptyMap(),
        auteur: String = "madame",
    ): DocumentNoteV1 {
        val q = Estampille(temps, auteur)
        return DocumentNoteV1(
            id, q, Registre(titre, q), Registre("texte de $titre", q), Registre("Nuage", q), Registre(categorie, q),
            Registre(false, q), Registre(false, q),
            cases.entries.mapIndexed { i, (texte, cochee) ->
                ElementListeV1("$id-c$i", Registre(texte, q), Registre(cochee, q), Registre(i.toDouble(), q), Registre(false, q))
            }.associateBy { it.id },
        )
    }

    /** Ce que la migration Room 2 vers 3 range dans le carnet d'un téléphone. */
    private suspend fun migrer(source: SourceMemoire, anciennes: List<DocumentNoteV1>) {
        val json = kotlinx.serialization.json.Json
        val lignes = FormatCarnet.convertirAnciennes(anciennes.map { json.encodeToString(DocumentNoteV1.serializer(), it) })
        lignes.forEach { source.enregistrer(Rangee(FormatCarnet.decoder(it.document)!!, seqServeur = 0, aEnvoyer = true)) }
    }

    @Test
    fun `les deux telephones migrent chacun de leur cote, rien ne se perd ni ne se double`() = runTest {
        val anciennes = listOf(
            noteV1("a", "Courses", 100, cases = mapOf("Lait" to true, "Pain" to false)),
            noteV1("b", "Idées", 200, categorie = "Idees"),
            noteV1("c", "Divers", 300, categorie = "Autre"),
        )
        val chezMadame = SourceMemoire().also { migrer(it, anciennes) }
        val chezMonsieur = SourceMemoire().also { migrer(it, anciennes) }
        val madame = Telephone("madame", serveur, TrousseauCouple(mapOf(cle)), { horloge }, source = chezMadame)
        val monsieur = Telephone("monsieur", serveur, TrousseauCouple(mapOf(cle)), { horloge }, source = chezMonsieur)

        assertEquals("3 notes et 2 dossiers", 5, madame.synchro.synchroniser().envoyees)
        val rapport = monsieur.synchro.synchroniser()
        assertEquals("aucune notification pour la migration", emptyList<ChangementNote>(), rapport.changements)
        assertEquals("tout était déjà là à l'identique : rien à renvoyer", 0, rapport.envoyees)
        assertEquals(5, serveur.notes.size)
        assertTrue(madame.depot.aEnvoyer().isEmpty())
        assertTrue(monsieur.depot.aEnvoyer().isEmpty())

        val notes = monsieur.depot.notes().first()
        assertEquals(setOf("Courses", "Idées", "Divers"), notes.map { it.titre }.toSet())
        assertEquals(notes.toSet(), madame.depot.notes().first().toSet())
        assertEquals(listOf(true, false), notes.first { it.id == "a" }.cases.map { it.cochee })
        assertEquals(CategorieNote.Idees, notes.first { it.id == "b" }.categorie)
        assertEquals(listOf("Courses", "Idées"), monsieur.depot.dossiers().first().map { it.nom })
    }

    @Test
    fun `un telephone pas encore a jour ecrit dans l'ancienne table, l'autre le voit`() = runTest {
        val ancienServeur = ServeurMemoire()
        val chiffreurV1 = ChiffreurNotes("espace-1") { TrousseauCouple(mapOf(cle)) }
        val anciennes = listOf(noteV1("a", "Courses", 100))
        val chezMadame = SourceMemoire().also { migrer(it, anciennes) }
        val madame = Telephone("madame", serveur, TrousseauCouple(mapOf(cle)), { horloge }, ancienServeur, chezMadame)
        // Ce qui était déjà sur l'ancienne table avant la mise à jour.
        ancienServeur.deposer("a", 0, chiffreurV1.chiffrer(anciennes.single()))
        madame.synchro.synchroniser()
        assertEquals("la note et son dossier", setOf("a", "cat-Courses"), serveur.notes.keys)

        // Monsieur, encore au format 1, coche une case et crée une note.
        horloge = 9_000
        val q = Estampille(9_000, "monsieur")
        val modifiee = anciennes.single().copy(titre = Registre("Courses samedi", q))
        ancienServeur.deposer("a", 1, chiffreurV1.chiffrer(modifiee))
        ancienServeur.deposer("z", 0, chiffreurV1.chiffrer(noteV1("z", "Nouvelle", 9_000, categorie = "Maison", auteur = "monsieur")))

        val rapport = madame.synchro.synchroniser()
        assertEquals(setOf("Courses samedi", "Nouvelle"), madame.depot.notes().first().map { it.titre }.toSet())
        assertEquals(
            setOf(GenreChangement.Modifiee, GenreChangement.Ajoutee),
            rapport.changements.map { it.genre }.toSet(),
        )
        // Tout est reparti au format 2 : notes a et z, dossiers Courses et Maison.
        assertEquals(setOf("a", "z", "cat-Courses", "cat-Maison"), serveur.notes.keys)
        assertTrue(madame.depot.aEnvoyer().isEmpty())
        assertEquals("rien n'est écrit dans l'ancienne table", setOf("a", "z"), ancienServeur.notes.keys)
        assertEquals(2L, ancienServeur.notes.getValue("a").seq)

        val chezMonsieur = Telephone("monsieur", serveur, TrousseauCouple(mapOf(cle)), { horloge })
        chezMonsieur.synchro.synchroniser()
        assertEquals("Courses samedi", (chezMonsieur.source.document("a") as DocumentNote).titre.valeur)
    }
}
