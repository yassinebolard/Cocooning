package fr.agdc.cocooning.core.notes.donnees

import fr.agdc.cocooning.core.notes.domaine.DocumentDossier
import fr.agdc.cocooning.core.notes.domaine.DocumentNote
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** [SourceNotes] en mémoire, pour les tests. Chaque objet passe par le JSON, comme dans Room. */
class SourceMemoire : SourceNotes {
    val objets = MutableStateFlow<Map<String, Rangee>>(emptyMap())
    private val curseurs = mutableMapOf<Flux, Long>()

    override fun observerNotes(): Flow<List<DocumentNote>> = objets.map { it.values.mapNotNull { r -> r.objet as? DocumentNote } }
    override fun observerNote(id: String): Flow<DocumentNote?> = objets.map { it[id]?.objet as? DocumentNote }
    override fun observerDossiers(): Flow<List<DocumentDossier>> = objets.map { it.values.mapNotNull { r -> r.objet as? DocumentDossier } }
    override suspend fun objet(id: String): Rangee? = objets.value[id]
    override suspend fun notes(): List<DocumentNote> = objets.value.values.mapNotNull { it.objet as? DocumentNote }
    override suspend fun enregistrer(rangee: Rangee) {
        val relu = checkNotNull(FormatCarnet.decoder(FormatCarnet.encoder(rangee.objet)))
        check(relu == rangee.objet) { "L'objet ne survit pas au JSON" }
        objets.value = objets.value + (rangee.objet.id to rangee.copy(objet = relu))
    }
    override suspend fun aEnvoyer(): List<Rangee> = objets.value.values.filter { it.aEnvoyer }
    override suspend fun curseur(flux: Flux): Long = curseurs[flux] ?: 0L
    override suspend fun ecrireCurseur(flux: Flux, curseur: Long) {
        curseurs[flux] = curseur
    }
    override suspend fun <R> enTransaction(bloc: suspend () -> R): R = bloc()

    fun document(id: String): DocumentNote? = objets.value[id]?.objet as? DocumentNote
    fun dossier(id: String): DocumentDossier? = objets.value[id]?.objet as? DocumentDossier
}
