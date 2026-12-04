package fr.agdc.cocooning.core.agenda.donnees

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** [SourceAgenda] en mémoire, pour les tests. */
class SourceAgendaMemoire : SourceAgenda {
    val evenements = MutableStateFlow<Map<String, EvenementRange>>(emptyMap())
    private var curseur = 0L

    override fun observerDocuments(): Flow<List<EvenementRange>> = evenements.map { it.values.toList() }
    override fun observerDocument(id: String): Flow<EvenementRange?> = evenements.map { it[id] }
    override suspend fun evenement(id: String): EvenementRange? = evenements.value[id]
    override suspend fun enregistrer(evenement: EvenementRange) {
        evenements.value = evenements.value + (evenement.document.id to evenement)
    }
    override suspend fun aEnvoyer(): List<EvenementRange> = evenements.value.values.filter { it.aEnvoyer && !it.prive }
    override suspend fun curseur(): Long = curseur
    override suspend fun ecrireCurseur(curseur: Long) {
        this.curseur = curseur
    }
    override suspend fun <R> enTransaction(bloc: suspend () -> R): R = bloc()
}
