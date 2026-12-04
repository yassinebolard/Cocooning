package fr.agdc.cocooning.serveur

import fr.agdc.cocooning.protocole.api.NoteChiffree
import fr.agdc.cocooning.protocole.api.NoteDeposee
import fr.agdc.cocooning.protocole.api.ReleveNotes
import io.ktor.http.HttpStatusCode
import java.time.Clock

/**
 * Notes partagées d'un espace (EF-NOT-06), chiffrées par la clé de couple des téléphones
 * (ENF-SEC-01, docs/notes-synchro.md) : le serveur garde seulement la dernière version de chaque
 * note, sans pouvoir la lire, et un numéro d'ordre pour que chaque téléphone relève ce qui a
 * changé. Contrairement aux messages, rien n'expire : un nouveau téléphone retrouve tout.
 *
 * Depuis le format 2 des notes (ADR 0006), notes et dossiers vont dans la table `notes2`, avec
 * leurs propres numéros ; l'ancienne table `notes` n'est plus que relue, pendant la transition.
 *
 * Le même dépôt sert au calendrier partagé (EF-CAL-05, table `agenda`) : chaque évènement y est
 * un document chiffré par la même clé de couple, avec ses propres numéros d'ordre.
 */
class DepotNotes(
    private val base: Base,
    private val config: ConfigServeur,
    private val horloge: Clock,
    private val table: Table = Table.Notes,
) {
    /** Tables de documents chiffrés : le nom vient d'ici, jamais de la requête. */
    enum class Table(val nom: String) { Notes("notes"), Notes2("notes2"), Agenda("agenda") }


    /**
     * Dépose une nouvelle version, si [baseVue] est bien la version actuelle (0 pour une note
     * nouvelle). Sinon lève `version_depassee` (409) avec la version actuelle : le téléphone la
     * fusionne avec la sienne et réessaie.
     *
     * @return la note déposée et les autres appareils de l'espace, à prévenir.
     */
    suspend fun deposer(appelant: Appelant, id: String, baseVue: Long, contenu: ByteArray): Pair<NoteDeposee, List<String>> {
        if (!ID_VALIDE.matches(id)) throw ErreurServeur(HttpStatusCode.BadRequest, "id_invalide", "Identifiant de note invalide")
        if (contenu.isEmpty() || contenu.size > config.tailleMaxEnveloppe) {
            throw ErreurServeur(HttpStatusCode.PayloadTooLarge, "trop_gros", "Note chiffrée vide ou trop grosse")
        }
        return base.tx {
            val actuelle = premier(
                "SELECT id, seq, contenu, modifiee_le FROM ${table.nom} WHERE espace = ? AND id = ?", appelant.espace, id,
            ) { NoteChiffree(it.getString(1), it.getLong(2), it.getBytes(3), it.getLong(4)) }
            if ((actuelle?.seq ?: 0L) != baseVue) {
                throw ErreurServeur(HttpStatusCode.Conflict, "version_depassee", "Une version plus récente existe", actuelle)
            }
            val seq = (premier("SELECT MAX(seq) FROM ${table.nom} WHERE espace = ?", appelant.espace) { it.getLong(1) } ?: 0L) + 1
            val maintenant = horloge.millis()
            executer(
                """INSERT INTO ${table.nom}(espace, id, seq, contenu, modifiee_par, modifiee_le) VALUES (?, ?, ?, ?, ?, ?)
                   ON CONFLICT(espace, id) DO UPDATE SET
                     seq = excluded.seq, contenu = excluded.contenu,
                     modifiee_par = excluded.modifiee_par, modifiee_le = excluded.modifiee_le""",
                appelant.espace, id, seq, contenu, appelant.appareil, maintenant,
            )
            val autres = lister(
                """SELECT a.id FROM appareils a JOIN membres m ON m.id = a.membre
                   WHERE m.espace = ? AND a.actif = 1 AND a.id <> ?""",
                appelant.espace, appelant.appareil,
            ) { it.getString(1) }
            NoteDeposee(id, seq) to autres
        }
    }

    /** Notes changées après le numéro [depuis], dans l'ordre. */
    suspend fun relever(appelant: Appelant, depuis: Long, limite: Int): ReleveNotes {
        val n = limite.coerceIn(1, config.releveMax)
        return base.tx {
            val lignes = lister(
                "SELECT id, seq, contenu, modifiee_le FROM ${table.nom} WHERE espace = ? AND seq > ? ORDER BY seq LIMIT ?",
                appelant.espace, depuis, n + 1,
            ) { NoteChiffree(it.getString(1), it.getLong(2), it.getBytes(3), it.getLong(4)) }
            ReleveNotes(lignes.take(n), suite = lignes.size > n)
        }
    }

    private companion object {
        /** UUID ou tout identifiant court et sans surprise dans une adresse. */
        val ID_VALIDE = Regex("^[A-Za-z0-9_-]{1,64}$")
    }
}
