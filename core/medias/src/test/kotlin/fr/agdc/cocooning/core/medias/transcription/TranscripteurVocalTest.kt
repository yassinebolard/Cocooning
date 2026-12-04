package fr.agdc.cocooning.core.medias.transcription

import fr.agdc.cocooning.core.messagerie.domaine.EtatPieceJointe
import fr.agdc.cocooning.core.messagerie.domaine.IdConversation
import fr.agdc.cocooning.core.messagerie.domaine.IdMessage
import fr.agdc.cocooning.core.messagerie.domaine.PieceJointe
import fr.agdc.cocooning.core.messagerie.domaine.TypeMedia
import fr.agdc.cocooning.core.messagerie.donnees.SourceTranscriptions
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class TranscripteurVocalTest {

    private class SourceEnMemoire : SourceTranscriptions {
        val textes = MutableStateFlow<Map<IdMessage, String>>(emptyMap())
        override fun observer(conversation: IdConversation): Flow<Map<IdMessage, String>> = textes
        override suspend fun enregistrer(id: IdMessage, texte: String, le: Instant) {
            textes.value = textes.value + (id to texte)
        }
        override suspend fun effacer(id: IdMessage) {
            textes.value = textes.value - id
        }
    }

    private fun vocal(etat: EtatPieceJointe = EtatPieceJointe.Prete, type: TypeMedia = TypeMedia.Vocal) =
        PieceJointe(type, "audio/ogg", 100, ByteArray(32), ByteArray(32), "blob", etat, dureeMs = 3000)

    private val id = IdMessage("v1")

    @Test
    fun gardeLeTexteNettoye() = runTest(UnconfinedTestDispatcher()) {
        val source = SourceEnMemoire()
        val t = TranscripteurVocal(File("."), { "  Bonjour mon cœur.  " }, source, portee = this, decoder = { _, _ -> FloatArray(16) })
        t.lancer(id, vocal())
        testScheduler.advanceUntilIdle()
        assertEquals(mapOf(id to "Bonjour mon cœur."), source.textes.value)
        assertTrue(t.enCours.value.isEmpty())
    }

    @Test
    fun signaleUnEchecSansRienGarder() = runTest(UnconfinedTestDispatcher()) {
        val source = SourceEnMemoire()
        var echecs = 0
        val t = TranscripteurVocal(File("."), { error("moteur absent") }, source, portee = this, decoder = { _, _ -> FloatArray(16) })
        t.lancer(id, vocal()) { echecs++ }
        testScheduler.advanceUntilIdle()
        assertEquals(1, echecs)
        assertTrue(source.textes.value.isEmpty())
        assertTrue(t.enCours.value.isEmpty())
    }

    @Test
    fun indiqueSiLeMoteurPeutTourner() = runTest(UnconfinedTestDispatcher()) {
        val oui = TranscripteurVocal(File("."), { "" }, SourceEnMemoire(), { true }, portee = this)
        val non = TranscripteurVocal(File("."), { "" }, SourceEnMemoire(), { error("processeur trop ancien") }, portee = this)
        assertTrue(oui.disponible.value)
        assertEquals(false, non.disponible.value)
    }

    @Test
    fun refuseUneNotePasEncoreRecue() = runTest(UnconfinedTestDispatcher()) {
        var echecs = 0
        val t = TranscripteurVocal(File("."), { "x" }, SourceEnMemoire(), portee = this, decoder = { _, _ -> FloatArray(16) })
        t.lancer(id, vocal(EtatPieceJointe.ATelecharger)) { echecs++ }
        t.lancer(id, vocal(type = TypeMedia.Image)) { echecs++ }
        assertEquals(2, echecs)
        assertTrue(t.enCours.value.isEmpty())
    }

    @Test
    fun neRelancePasUneNoteEnCours() = runTest(UnconfinedTestDispatcher()) {
        val attente = CompletableDeferred<Unit>()
        var appels = 0
        val t = TranscripteurVocal(
            File("."),
            { appels++; attente.await(); "Texte" },
            SourceEnMemoire(),
            portee = this,
            decoder = { _, _ -> FloatArray(16) },
        )
        t.lancer(id, vocal())
        t.lancer(id, vocal())
        assertEquals(setOf(id), t.enCours.value)
        attente.complete(Unit)
        testScheduler.advanceUntilIdle()
        assertEquals(1, appels)
    }
}
