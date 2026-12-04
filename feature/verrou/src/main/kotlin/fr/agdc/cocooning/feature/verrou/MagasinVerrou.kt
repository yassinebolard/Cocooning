package fr.agdc.cocooning.feature.verrou

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import fr.agdc.cocooning.core.securite.sauvegarde.TemoinSecret
import fr.agdc.cocooning.feature.verrou.domaine.ReglagesVerrou
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

/** Où vivent les réglages du verrou ; l'implémentation réelle est [MagasinVerrouPreferences]. */
interface MagasinVerrou {
    val reglages: Flow<ReglagesVerrou>

    suspend fun modifier(transformation: (ReglagesVerrou) -> ReglagesVerrou)

    /** Témoin de la phrase de sauvegarde, s'il y a eu un export : sert à remplacer un code oublié. */
    suspend fun temoinPhrase(): String?
}

/** Dans les préférences chiffrées de l'appli (ENF-SEC-04), clé `verrou_reglages`, en JSON. */
class MagasinVerrouPreferences(private val preferences: DataStore<Preferences>) : MagasinVerrou {
    override val reglages: Flow<ReglagesVerrou> = preferences.data.map { decoder(it[CLE]) }.distinctUntilChanged()

    override suspend fun modifier(transformation: (ReglagesVerrou) -> ReglagesVerrou) {
        preferences.edit { p -> p[CLE] = json.encodeToString(ReglagesVerrou.serializer(), transformation(decoder(p[CLE]))) }
    }

    override suspend fun temoinPhrase(): String? = preferences.data.first()[TemoinSecret.CLE_TEMOIN_PHRASE]

    private fun decoder(texte: String?): ReglagesVerrou =
        texte?.let { runCatching { json.decodeFromString(ReglagesVerrou.serializer(), it) }.getOrNull() } ?: ReglagesVerrou()

    private companion object {
        val CLE = stringPreferencesKey("verrou_reglages")
        val json = Json { ignoreUnknownKeys = true }
    }
}
