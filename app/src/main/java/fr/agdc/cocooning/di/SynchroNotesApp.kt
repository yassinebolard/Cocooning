package fr.agdc.cocooning.di

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import fr.agdc.cocooning.core.messagerie.donnees.CleCouple
import fr.agdc.cocooning.core.notes.donnees.NotesRepositoryLocal
import fr.agdc.cocooning.core.notes.synchro.AncienneTable
import fr.agdc.cocooning.core.notes.synchro.ChiffreurCarnet
import fr.agdc.cocooning.core.notes.synchro.ChiffreurNotes
import fr.agdc.cocooning.core.notes.synchro.LotNotes
import fr.agdc.cocooning.core.notes.synchro.NoteDistante
import fr.agdc.cocooning.core.notes.synchro.RapportNotes
import fr.agdc.cocooning.core.notes.synchro.ResultatDepotNote
import fr.agdc.cocooning.core.notes.synchro.ServeurNotes
import fr.agdc.cocooning.core.notes.synchro.SynchroNotes
import fr.agdc.cocooning.core.notes.synchro.TrousseauCouple
import fr.agdc.cocooning.core.reseau.ErreurReseau
import fr.agdc.cocooning.core.reseau.Synchroniseur
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import fr.agdc.cocooning.protocole.api.CheminsApi
import java.util.Base64

/**
 * Trousseau des clés de couple (ENF-SEC-01), rangé dans les préférences chiffrées : il entre
 * donc dans la sauvegarde, et un téléphone restauré relit toutes les notes du serveur.
 */
class TrousseauPreferences(private val preferences: DataStore<Preferences>) {
    private val verrou = Mutex()

    suspend fun lire(): TrousseauCouple = TrousseauCouple(decoder(preferences.data.first()[CLES]))

    /** Ajoute des clés reçues ; s'il y en avait une nouvelle, le trousseau complet devra repartir. */
    suspend fun ajouter(cles: List<CleCouple>) = verrou.withLock {
        val (enrichi, nouveau) = lire().avec(cles.associate { it.id to it.cle })
        if (nouveau) {
            preferences.edit {
                it[CLES] = encoder(enrichi.cles)
                it[A_ENVOYER] = true
            }
        }
    }

    /** Crée la première clé si le trousseau est vide (aucune reçue de l'autre membre). */
    suspend fun assurer() = verrou.withLock {
        if (lire().cles.isNotEmpty()) return@withLock
        val (id, cle) = TrousseauCouple.nouvelleCle()
        preferences.edit {
            it[CLES] = encoder(mapOf(id to cle))
            it[A_ENVOYER] = true
        }
    }

    suspend fun aEnvoyer(): Boolean = preferences.data.first()[A_ENVOYER] == true

    suspend fun envoye() {
        preferences.edit { it[A_ENVOYER] = false }
    }

    private fun encoder(cles: Map<String, ByteArray>): String =
        cles.entries.joinToString(";") { (id, cle) -> "$id:${Base64.getEncoder().encodeToString(cle)}" }

    private fun decoder(texte: String?): Map<String, ByteArray> =
        texte.orEmpty().split(';').filter { ':' in it }.associate { entree ->
            entree.substringBefore(':') to Base64.getDecoder().decode(entree.substringAfter(':'))
        }

    private companion object {
        val CLES = stringPreferencesKey("notes_cles_couple")
        val A_ENVOYER = booleanPreferencesKey("notes_cles_a_envoyer")
    }
}

/**
 * Une table de documents chiffrés du serveur ([CheminsApi.NOTES2], l'ancienne [CheminsApi.NOTES]
 * ou le calendrier [CheminsApi.AGENDA]) à travers le
 * [Synchroniseur] (authentification, sérialisation des appels).
 */
class ServeurNotesSynchroniseur(private val synchroniseur: Synchroniseur, private val chemin: String = CheminsApi.NOTES) : ServeurNotes {
    override suspend fun relever(depuis: Long): LotNotes {
        val releve = synchroniseur.releverNotes(depuis, chemin)
        return LotNotes(releve.notes.map { NoteDistante(it.id, it.seq, it.contenu) }, releve.suite)
    }

    override suspend fun deposer(id: String, base: Long, contenu: ByteArray): ResultatDepotNote = try {
        ResultatDepotNote.Deposee(synchroniseur.deposerNote(id, base, contenu, chemin).seq)
    } catch (e: ErreurReseau.Http) {
        if (e.statut != 409 || e.erreur?.code != "version_depassee") throw e
        ResultatDepotNote.VersionDepassee(e.erreur?.note?.let { NoteDistante(it.id, it.seq, it.contenu) })
    }
}

/**
 * Synchro des notes, après celle des messages (même réveil, même WebSocket, même WorkManager) :
 * la première clé de couple est créée quand une note doit partir, le trousseau part chez l'autre
 * membre tant qu'il ne l'a pas reçu, la corbeille est purgée de ce qui y dort depuis 30 jours,
 * puis le carnet (format 2, `/v1/notes2`) est relevé et envoyé. L'ancienne table `/v1/notes` est
 * seulement relue, pour ce qu'y écrit encore un téléphone pas encore à jour (ADR 0006).
 */
class SynchroNotesApp(
    private val synchroniseur: Synchroniseur,
    private val trousseau: TrousseauPreferences,
    private val depot: NotesRepositoryLocal,
    private val medias: fr.agdc.cocooning.core.notes.medias.MediasNotes,
    private val espace: suspend () -> String?,
) {
    suspend fun synchroniser(): RapportNotes? {
        val idEspace = espace() ?: return null
        // Pas de clé avant d'avoir quelque chose à chiffrer : celle de l'autre membre arrivera peut-être d'ici là.
        depot.purgerCorbeille()
        if (depot.aEnvoyer().isNotEmpty()) trousseau.assurer()
        if (trousseau.aEnvoyer()) {
            val cles = trousseau.lire().cles.map { (id, cle) -> CleCouple(id, cle) }
            if (synchroniseur.envoyerClesCouple(cles)) trousseau.envoye()
        }
        // Les images d'abord : l'autre téléphone les trouve en recevant la note.
        medias.envoyer()
        val rapport = SynchroNotes(
            depot,
            ServeurNotesSynchroniseur(synchroniseur, CheminsApi.NOTES2),
            ChiffreurCarnet(idEspace) { trousseau.lire() },
            AncienneTable(ServeurNotesSynchroniseur(synchroniseur, CheminsApi.NOTES), ChiffreurNotes(idEspace) { trousseau.lire() }),
        ).synchroniser()
        medias.menage(depot.tousLesDocuments())
        return rapport
    }
}

/** Grille ou liste et ordre des notes, gardés par téléphone dans les préférences. */
class ReglagesNotesPreferences(private val preferences: DataStore<Preferences>) : fr.agdc.cocooning.feature.notes.ReglagesNotes {
    override val grille = preferences.data.map { it[GRILLE] ?: true }
    override val tri = preferences.data.map { p ->
        fr.agdc.cocooning.feature.notes.TriNotes.entries.firstOrNull { it.name == p[TRI] } ?: fr.agdc.cocooning.feature.notes.TriNotes.Modification
    }

    override suspend fun changerGrille(grille: Boolean) {
        preferences.edit { it[GRILLE] = grille }
    }

    override suspend fun changerTri(tri: fr.agdc.cocooning.feature.notes.TriNotes) {
        preferences.edit { it[TRI] = tri.name }
    }

    private companion object {
        val GRILLE = booleanPreferencesKey("notes_grille")
        val TRI = stringPreferencesKey("notes_tri")
    }
}
