package fr.agdc.cocooning.feature.notes

import fr.agdc.cocooning.core.notes.domaine.GenreStyle
import fr.agdc.cocooning.core.notes.domaine.Style
import fr.agdc.cocooning.core.notes.domaine.TypeBloc
import fr.agdc.cocooning.core.notes.domaine.Case
import fr.agdc.cocooning.core.notes.domaine.CategorieNote
import fr.agdc.cocooning.core.notes.domaine.CouleurNote
import fr.agdc.cocooning.core.notes.domaine.DocumentDossier
import fr.agdc.cocooning.core.notes.domaine.DocumentNote
import fr.agdc.cocooning.core.notes.domaine.Note
import fr.agdc.cocooning.core.notes.domaine.PieceJointe
import fr.agdc.cocooning.core.notes.donnees.NotesRepositoryLocal
import fr.agdc.cocooning.core.notes.donnees.Flux
import fr.agdc.cocooning.core.notes.donnees.Rangee
import fr.agdc.cocooning.core.notes.donnees.SourceNotes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class NotesFeatureTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun avant() = Dispatchers.setMain(dispatcher)

    @After
    fun apres() = Dispatchers.resetMain()

    private class SourceMemoire : SourceNotes {
        val objets = MutableStateFlow<Map<String, Rangee>>(emptyMap())
        override fun observerNotes(): Flow<List<DocumentNote>> = objets.map { it.values.mapNotNull { r -> r.objet as? DocumentNote } }
        override fun observerNote(id: String): Flow<DocumentNote?> = objets.map { it[id]?.objet as? DocumentNote }
        override fun observerDossiers(): Flow<List<DocumentDossier>> = objets.map { it.values.mapNotNull { r -> r.objet as? DocumentDossier } }
        override suspend fun objet(id: String): Rangee? = objets.value[id]
        override suspend fun notes(): List<DocumentNote> = objets.value.values.mapNotNull { it.objet as? DocumentNote }
        override suspend fun enregistrer(rangee: Rangee) {
            objets.value = objets.value + (rangee.objet.id to rangee)
        }
        override suspend fun aEnvoyer(): List<Rangee> = objets.value.values.filter { it.aEnvoyer }
        override suspend fun curseur(flux: Flux): Long = 0
        override suspend fun ecrireCurseur(flux: Flux, curseur: Long) = Unit
        override suspend fun <R> enTransaction(bloc: suspend () -> R): R = bloc()
    }

    private fun note(titre: String, texte: String = "", categorie: CategorieNote = CategorieNote.Autre, cases: List<String> = emptyList()) =
        Note(titre, titre, texte, CouleurNote.Nuage, categorie, false, cases.map { Case(it, it, false) }, "moi", 0)

    @Test
    fun `la recherche ignore accents et majuscules et regarde aussi les cases`() {
        val notes = listOf(note("Idées sorties"), note("Courses", cases = listOf("Café", "Lait")), note("Maison", "Appeler le plombier"))
        assertEquals(listOf("Idées sorties"), filtrer(notes, FiltresNotes("idees")).map { it.titre })
        assertEquals(listOf("Courses"), filtrer(notes, FiltresNotes("CAFE")).map { it.titre })
        assertEquals(listOf("Maison"), filtrer(notes, FiltresNotes("plombier appeler")).map { it.titre })
        assertEquals(3, filtrer(notes, FiltresNotes("  ")).size)
    }

    @Test
    fun `le filtre par categorie`() {
        val notes = listOf(note("a", categorie = CategorieNote.Courses), note("b", categorie = CategorieNote.Maison))
        assertEquals(listOf("b"), filtrer(notes, FiltresNotes(categorie = CategorieNote.Maison)).map { it.titre })
    }

    @Test
    fun `dates lisibles`() {
        val zone = ZoneOffset.UTC
        val aujourdhui = LocalDate.of(2026, 11, 29)
        fun ms(t: LocalDateTime) = t.toInstant(zone).toEpochMilli()
        assertEquals("aujourd'hui à 10:42", quandLisible(ms(LocalDateTime.of(2026, 11, 29, 10, 42)), aujourdhui, zone))
        assertEquals("hier à 08:05", quandLisible(ms(LocalDateTime.of(2026, 11, 28, 8, 5)), aujourdhui, zone))
        assertEquals("le 3 novembre à 09:00", quandLisible(ms(LocalDateTime.of(2026, 11, 3, 9, 0)), aujourdhui, zone))
        assertEquals("le 3 novembre 2025 à 09:00", quandLisible(ms(LocalDateTime.of(2025, 11, 3, 9, 0)), aujourdhui, zone))
    }

    @Test
    fun `ligne d'auteur courte`() {
        val zone = ZoneOffset.UTC
        val aujourdhui = LocalDate.of(2026, 11, 29)
        fun ms(t: LocalDateTime) = t.toInstant(zone).toEpochMilli()
        val nom: (String) -> String = { if (it == "moi") "toi" else "Myla" }
        val n = note("a")
        assertEquals("✏️ toi · 10:42", ligneAuteurCourte(n.copy(modifieePar = "moi", modifieeLe = ms(LocalDateTime.of(2026, 11, 29, 10, 42))), nom, aujourdhui, zone))
        assertEquals("✏️ Myla · hier", ligneAuteurCourte(n.copy(modifieePar = "elle", modifieeLe = ms(LocalDateTime.of(2026, 11, 28, 8, 5))), nom, aujourdhui, zone))
        assertEquals("✏️ Myla · 3 nov.", ligneAuteurCourte(n.copy(modifieePar = "elle", modifieeLe = ms(LocalDateTime.of(2026, 11, 3, 9, 0))), nom, aujourdhui, zone))
    }

    @Test
    fun `resume des cases`() {
        val n = note("c", cases = listOf("a", "b", "c")).let { it.copy(cases = it.cases.mapIndexed { i, c -> c.copy(cochee = i < 2) }) }
        assertEquals("2 cases cochées sur 3", resumeCases(n))
        assertNull(resumeCases(note("vide")))
    }

    @Test
    fun `une note laissee vide disparait en fermant`() = runTest(dispatcher) {
        val depot = NotesRepositoryLocal(SourceMemoire(), { "moi" })
        val id = depot.creer()
        val vm = EditionNoteViewModel(DependancesNotes(depot, nomAuteur = { "toi" }), id, pause = 10)
        advanceUntilIdle()
        var ferme = false
        vm.fermer { ferme = true }
        advanceUntilIdle()
        assertEquals(true, ferme)
        assertNull(depot.note(id).first())
    }

    @Test
    fun `les changements s'enregistrent seuls apres une pause`() = runTest(dispatcher) {
        val depot = NotesRepositoryLocal(SourceMemoire(), { "moi" })
        val id = depot.creer(dossier = null, liste = true)
        val vm = EditionNoteViewModel(DependancesNotes(depot, nomAuteur = { "toi" }), id, pause = 10)
        advanceUntilIdle()
        vm.changerTitre("Courses")
        val idCase = (vm.etat.value as EditionNoteUiState.Pret).brouillon.blocs.single { it.type == TypeBloc.CASE }.id
        vm.changerTexte(idCase, "Lait")
        vm.cocher(idCase, true)
        vm.entreeDansCase(idCase)
        val seconde = (vm.etat.value as EditionNoteUiState.Pret).focus!!
        vm.changerTexte(seconde, "Œufs")
        vm.changerCouleur(CouleurNote.Menthe)
        advanceUntilIdle()

        val rangee = depot.note(id).first()!!
        assertEquals("Courses", rangee.titre)
        assertEquals(listOf(Case(idCase, "Lait", true), Case(seconde, "Œufs", false)), rangee.cases)
        assertEquals(CouleurNote.Menthe, rangee.couleur)
    }

    @Test
    fun `gras sur la selection puis texte tape avant`() = runTest(dispatcher) {
        val depot = NotesRepositoryLocal(SourceMemoire(), { "moi" })
        val id = depot.creer(dossier = null)
        val vm = EditionNoteViewModel(DependancesNotes(depot, nomAuteur = { "toi" }), id, pause = 10)
        advanceUntilIdle()
        // Une note neuve offre déjà un paragraphe vide où écrire.
        val idBloc = (vm.etat.value as EditionNoteUiState.Pret).brouillon.blocs.single().id
        vm.changerTexte(idBloc, "Bonjour")
        vm.focaliser(idBloc, 0 until 3)
        vm.basculerStyle(GenreStyle.GRAS)
        vm.changerTexte(idBloc, "Oh Bonjour")
        advanceUntilIdle()
        val texte = depot.document(id).first()!!.blocs.getValue(idBloc).texte!!.valeur
        assertEquals(listOf(Style(3, 6, GenreStyle.GRAS)), texte.styles)
    }

    private class GardeFactice(override val disponible: Boolean = true, private val bon: String = "2580") : GardeNotes {
        var essais = 0
        override suspend fun essayer(code: String): Boolean {
            essais++
            return code == bon
        }
    }

    private class VocauxFactices(private val piece: PieceJointe?, private val texte: String? = null) : VocauxNotes {
        override fun demarrer() = true
        override fun niveau() = 0.5f
        override val duree: Long = 3_000
        override suspend fun terminer(): PieceJointe? = piece
        override fun annuler() = Unit
        override val lecture: StateFlow<String?> = MutableStateFlow(null)
        override suspend fun lire(piece: PieceJointe) = Unit
        override fun arreter() = Unit
        override suspend fun transcrire(piece: PieceJointe): String? = texte
    }

    private fun TestScope.pret(vm: EditionNoteViewModel): EditionNoteUiState.Pret {
        advanceUntilIdle()
        return vm.etat.value as EditionNoteUiState.Pret
    }

    @Test
    fun `une note verrouillee reste fermee jusqu'au bon code`() = runTest(dispatcher) {
        val depot = NotesRepositoryLocal(SourceMemoire(), { "moi" })
        val garde = GardeFactice()
        val dependances = DependancesNotes(depot, nomAuteur = { "toi" }, garde = garde)
        val id = depot.creer()
        val premier = EditionNoteViewModel(dependances, id, pause = 10)
        advanceUntilIdle()
        premier.changerTitre("Cadeau")
        val bloc = pret(premier).brouillon.blocs.single().id
        premier.changerTexte(bloc, "Un week-end à Annecy")
        premier.basculerVerrou()
        // Verrouillée ici : elle reste ouverte dans cet écran.
        assertTrue(pret(premier).ouverte)
        assertTrue(depot.document(id).first()!!.verrouillee.valeur)

        val vm = EditionNoteViewModel(dependances, id, pause = 10)
        assertFalse(pret(vm).ouverte)
        // Rien ne s'écrit tant qu'elle est fermée.
        vm.changerTitre("Autre")
        vm.fermer {}
        advanceUntilIdle()
        assertEquals("Cadeau", depot.document(id).first()!!.titre.valeur)

        vm.ouvrir("1111")
        assertFalse(pret(vm).ouverte)
        assertEquals("Code faux", pret(vm).message)

        vm.ouvrir("2580")
        assertTrue(pret(vm).ouverte)
        assertEquals(2, garde.essais)
        vm.changerTitre("Cadeau de Noël")
        advanceUntilIdle()
        assertEquals("Cadeau de Noël", depot.document(id).first()!!.titre.valeur)
    }

    @Test
    fun `sans code d'appli on ne peut ni verrouiller ni ouvrir`() = runTest(dispatcher) {
        val depot = NotesRepositoryLocal(SourceMemoire(), { "moi" })
        val garde = GardeFactice(disponible = false)
        val id = depot.creer()
        val vm = EditionNoteViewModel(DependancesNotes(depot, nomAuteur = { "toi" }, garde = garde), id, pause = 10)
        vm.changerTitre("Liste")
        pret(vm)
        vm.basculerVerrou()
        assertEquals("Choisis d'abord un code dans Réglages", pret(vm).message)
        assertFalse(pret(vm).brouillon.verrouillee)
        vm.ouvrir("2580")
        advanceUntilIdle()
        assertEquals(0, garde.essais)
    }

    @Test
    fun `un vocal ajoute un bloc vocal avec son texte`() = runTest(dispatcher) {
        val depot = NotesRepositoryLocal(SourceMemoire(), { "moi" })
        val piece = PieceJointe("m1", "Y2xl", "ab", "audio/ogg", 2_048, dureeMs = 3_000)
        val vocaux = VocauxFactices(piece, texte = "Penser au pain")
        val id = depot.creer()
        val vm = EditionNoteViewModel(DependancesNotes(depot, nomAuteur = { "toi" }, vocaux = vocaux), id, pause = 10)
        pret(vm)
        vm.ajouterVocal()
        val bloc = pret(vm).brouillon.blocs.single { it.type == TypeBloc.VOCAL }
        assertEquals(piece, bloc.piece)
        assertEquals("Penser au pain", bloc.transcription)
        val range = depot.document(id).first()!!.blocs.getValue(bloc.id)
        assertEquals(piece, range.piece!!.valeur)
        assertEquals("Penser au pain", range.transcription!!.valeur)
    }

    @Test
    fun `un vocal trop court n'ajoute rien`() = runTest(dispatcher) {
        val depot = NotesRepositoryLocal(SourceMemoire(), { "moi" })
        val id = depot.creer()
        val vm = EditionNoteViewModel(DependancesNotes(depot, nomAuteur = { "toi" }, vocaux = VocauxFactices(null)), id, pause = 10)
        pret(vm)
        vm.ajouterVocal()
        assertTrue(pret(vm).brouillon.blocs.none { it.type == TypeBloc.VOCAL })
        assertEquals("Vocal trop court", pret(vm).message)
    }

    @Test
    fun `le filtre par dossier`() {
        val notes = listOf(note("a").copy(dossier = "d1"), note("b"))
        assertEquals(listOf("a"), filtrer(notes, FiltresNotes(dossier = "d1")).map { it.titre })
    }
}
