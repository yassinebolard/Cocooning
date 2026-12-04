package fr.agdc.cocooning.feature.sos

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import fr.agdc.cocooning.core.securite.sauvegarde.TemoinSecret
import fr.agdc.cocooning.feature.sos.domaine.EtatSos
import fr.agdc.cocooning.feature.sos.domaine.JournalSos
import fr.agdc.cocooning.feature.sos.domaine.ReglesJournalSos
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

/**
 * L'état S.O.S dans les préférences chiffrées de l'appli (ENF-SEC-04) : positions et numéro du
 * partenaire ne sont jamais écrits en clair sur le téléphone.
 */
class MagasinSos(private val preferences: DataStore<Preferences>) {
    val etat: Flow<EtatSos> = preferences.data.map { lire(it[CLE]) }.distinctUntilChanged()

    /** Journal des alertes (EF-SOS-11), tenu à chaque changement d'état. */
    val journal: Flow<JournalSos> = preferences.data.map { lireJournal(it[CLE_JOURNAL]) }.distinctUntilChanged()

    suspend fun lire(): EtatSos = etat.first()

    /**
     * Change l'état d'un coup ; [transformation] rend le nouvel état et une valeur pour
     * l'appelant (les effets à produire, par exemple).
     */
    suspend fun <T> modifier(transformation: (EtatSos) -> Pair<EtatSos, T>): T {
        var resultat: T? = null
        var calcule = false
        preferences.edit { prefs ->
            val (nouveau, valeur) = transformation(lire(prefs[CLE]))
            prefs[CLE] = json.encodeToString(EtatSos.serializer(), nouveau)
            val journal = lireJournal(prefs[CLE_JOURNAL])
            val note = ReglesJournalSos.noter(journal, nouveau)
            if (note != journal) prefs[CLE_JOURNAL] = json.encodeToString(JournalSos.serializer(), note)
            resultat = valeur
            calcule = true
        }
        check(calcule)
        @Suppress("UNCHECKED_CAST")
        return resultat as T
    }

    suspend fun changer(transformation: (EtatSos) -> EtatSos) = modifier { transformation(it) to Unit }

    /** Retire une alerte du journal, ou toutes avec [id] nul. Les alertes en cours restent. */
    suspend fun effacerDuJournal(id: String?, maintenant: Long = System.currentTimeMillis()) {
        preferences.edit { prefs ->
            val journal = lireJournal(prefs[CLE_JOURNAL])
            val apres = if (id == null) ReglesJournalSos.toutEffacer(journal, maintenant) else ReglesJournalSos.effacer(journal, id, maintenant)
            prefs[CLE_JOURNAL] = json.encodeToString(JournalSos.serializer(), apres)
        }
    }

    /** Témoin de la dernière phrase de sauvegarde exportée, écrit par l'écran d'export ; nul sans export. */
    suspend fun temoinPhrase(): String? = preferences.data.first()[TemoinSecret.CLE_TEMOIN_PHRASE]

    private fun lire(texte: String?): EtatSos =
        texte?.let { runCatching { json.decodeFromString(EtatSos.serializer(), it) }.getOrNull() } ?: EtatSos()

    private fun lireJournal(texte: String?): JournalSos =
        texte?.let { runCatching { json.decodeFromString(JournalSos.serializer(), it) }.getOrNull() } ?: JournalSos()

    private companion object {
        val CLE = stringPreferencesKey("sos_etat")
        val CLE_JOURNAL = stringPreferencesKey("sos_journal")
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    }
}
