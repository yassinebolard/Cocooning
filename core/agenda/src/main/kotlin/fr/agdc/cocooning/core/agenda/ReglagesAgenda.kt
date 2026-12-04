package fr.agdc.cocooning.core.agenda

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Réglages du calendrier propres à ce téléphone, dans les préférences chiffrées.
 *
 * @param copieTelephone recopier les évènements dans l'agenda « Cocooning » du téléphone (EF-CAL-03).
 * @param agendasImportes agendas du téléphone montrés dans Cocooning, en lecture (EF-CAL-04).
 * @param reglesCycle règles prévues montrées dans le calendrier de ce téléphone (EF-CAL-06),
 *   coupé par défaut ; madame seulement.
 */
data class ReglagesAgenda(
    val copieTelephone: Boolean = false,
    val agendasImportes: Set<Long> = emptySet(),
    val reglesCycle: Boolean = false,
)

class MagasinReglagesAgenda(private val preferences: DataStore<Preferences>) {
    val reglages: Flow<ReglagesAgenda> = preferences.data.map { p ->
        ReglagesAgenda(
            copieTelephone = p[COPIE] == true,
            agendasImportes = p[IMPORTES].orEmpty().split(',').mapNotNull { it.toLongOrNull() }.toSet(),
            reglesCycle = p[REGLES_CYCLE] == true,
        )
    }.distinctUntilChanged()

    suspend fun lire(): ReglagesAgenda = reglages.first()

    suspend fun copieTelephone(active: Boolean) {
        preferences.edit { it[COPIE] = active }
    }

    suspend fun reglesCycle(active: Boolean) {
        preferences.edit { it[REGLES_CYCLE] = active }
    }

    suspend fun importer(agenda: Long, importe: Boolean) {
        preferences.edit { p ->
            val actuels = p[IMPORTES].orEmpty().split(',').mapNotNull { it.toLongOrNull() }.toSet()
            p[IMPORTES] = (if (importe) actuels + agenda else actuels - agenda).joinToString(",")
        }
    }

    /** Dernier instant jusqu'où les rappels ont été notifiés (millisecondes), nul au tout début. */
    suspend fun dernierRappel(): Long? = preferences.data.first()[DERNIER_RAPPEL]

    suspend fun ecrireDernierRappel(instant: Long) {
        preferences.edit { it[DERNIER_RAPPEL] = instant }
    }

    private companion object {
        val COPIE = booleanPreferencesKey("agenda_copie_telephone")
        val IMPORTES = stringPreferencesKey("agenda_agendas_importes")
        val DERNIER_RAPPEL = longPreferencesKey("agenda_dernier_rappel")
        val REGLES_CYCLE = booleanPreferencesKey("agenda_regles_cycle")
    }
}
