package fr.agdc.cocooning.feature.sauvegarde

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.byteArrayPreferencesKey
import fr.agdc.cocooning.core.securite.sauvegarde.CleDerivee
import java.time.Instant
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import fr.agdc.cocooning.core.securite.sauvegarde.TemoinSecret
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.time.LocalDate

/**
 * [SuiviSauvegarde] dans les préférences chiffrées de l'appli. Ces valeurs partent dans la
 * sauvegarde avec le reste des préférences.
 *
 * @param donneesDejaPresentes vrai si le téléphone a déjà des données : une installation mise à
 *   jour ne doit pas revoir l'accueil du premier lancement.
 */
class SuiviSauvegardePreferences(
    private val magasin: DataStore<Preferences>,
    private val donneesDejaPresentes: () -> Boolean = { false },
) : SuiviSauvegarde, SuiviSauvegardeAuto {

    override val reglage: Flow<ReglageSauvegardeAuto?> = magasin.data.map { p ->
        val cle = p[AUTO_CLE]?.let(CleDerivee::decoder)
        val localisateur = p[AUTO_LOCALISATEUR]
        if (cle != null && localisateur != null) ReglageSauvegardeAuto(cle, localisateur) else null
    }

    override val derniereSauvegarde: Flow<Instant?> =
        magasin.data.map { it[AUTO_DERNIERE]?.let(Instant::ofEpochMilli) }.distinctUntilChanged()

    override val dernierEchec: Flow<Instant?> =
        magasin.data.map { it[AUTO_ECHEC]?.let(Instant::ofEpochMilli) }.distinctUntilChanged()

    override suspend fun activer(reglage: ReglageSauvegardeAuto) {
        magasin.edit {
            it[AUTO_CLE] = reglage.cle.encoder()
            it[AUTO_LOCALISATEUR] = reglage.localisateur
        }
    }

    override suspend fun desactiver() {
        magasin.edit {
            it.remove(AUTO_CLE)
            it.remove(AUTO_LOCALISATEUR)
            it.remove(AUTO_ECHEC)
        }
    }

    override suspend fun noterSauvegarde(le: Instant) {
        magasin.edit {
            it[AUTO_DERNIERE] = le.toEpochMilli()
            // Une sauvegarde sur le serveur vaut un export : le rappel de l'accueil se tait.
            it[DERNIER_EXPORT] = le.atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay()
            it.remove(RAPPEL_REPORTE)
            it.remove(AUTO_ECHEC)
        }
    }

    override suspend fun noterEchec(le: Instant) {
        magasin.edit { it[AUTO_ECHEC] = le.toEpochMilli() }
    }

    override val dernierExport: Flow<LocalDate?> =
        magasin.data.map { it[DERNIER_EXPORT]?.let(LocalDate::ofEpochDay) }.distinctUntilChanged()

    override val rappelReporteJusquau: Flow<LocalDate?> =
        magasin.data.map { it[RAPPEL_REPORTE]?.let(LocalDate::ofEpochDay) }.distinctUntilChanged()

    override val premierLancementTermine: Flow<Boolean> =
        magasin.data.map { it[PREMIER_LANCEMENT_TERMINE] == true || donneesDejaPresentes() }
            .distinctUntilChanged()
            .flowOn(Dispatchers.IO)

    override suspend fun noterExport(jour: LocalDate) {
        magasin.edit {
            it[DERNIER_EXPORT] = jour.toEpochDay()
            it.remove(RAPPEL_REPORTE)
        }
    }

    override suspend fun reporterRappel(jusquau: LocalDate) {
        magasin.edit { it[RAPPEL_REPORTE] = jusquau.toEpochDay() }
    }

    override suspend fun retenirTemoinPhrase(temoin: String) {
        magasin.edit { it[TemoinSecret.CLE_TEMOIN_PHRASE] = temoin }
    }

    override suspend fun terminerPremierLancement() {
        magasin.edit { it[PREMIER_LANCEMENT_TERMINE] = true }
    }

    private companion object {
        val DERNIER_EXPORT = longPreferencesKey("sauvegarde_dernier_export_jour")
        val RAPPEL_REPORTE = longPreferencesKey("sauvegarde_rappel_reporte_jour")
        val PREMIER_LANCEMENT_TERMINE = booleanPreferencesKey("premier_lancement_termine")
        val AUTO_CLE = byteArrayPreferencesKey("sauvegarde_auto_cle")
        val AUTO_LOCALISATEUR = byteArrayPreferencesKey("sauvegarde_auto_localisateur")
        val AUTO_DERNIERE = longPreferencesKey("sauvegarde_auto_derniere")
        val AUTO_ECHEC = longPreferencesKey("sauvegarde_auto_echec")
    }
}
