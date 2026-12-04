package fr.agdc.cocooning.serveur

import fr.agdc.cocooning.protocole.api.AppareilDonnees
import fr.agdc.cocooning.protocole.api.DonneesServeur
import fr.agdc.cocooning.protocole.api.SauvegardeDeposee
import fr.agdc.cocooning.protocole.api.TypeReveil
import io.ktor.http.HttpStatusCode
import java.sql.Connection

/**
 * Droits d'accès et d'effacement d'un membre (ENF-RGPD-03, EF-CPT-06).
 *
 * L'effacement est immédiat et complet pour ce qui appartient au membre : compte, appareils,
 * clés publiques, jetons de notification, messages qui l'attendent, sauvegarde, transferts,
 * médias qu'il a envoyés et que tous ont reçus. Ce qui appartient au couple (notes et calendrier
 * communs, médias pas encore reçus par l'autre) reste à l'autre membre ; si personne ne reste,
 * tout l'espace est effacé.
 */
class DepotDonnees(
    private val base: Base,
    private val medias: DepotMedias,
    private val sauvegardes: DepotSauvegardes,
) {

    /** Ce que le serveur garde sur le membre de [appelant] (droit d'accès). */
    suspend fun lire(appelant: Appelant): DonneesServeur = base.tx {
        val inscritLe = premier("SELECT cree_le FROM membres WHERE id = ?", appelant.membre) { it.getLong(1) }
            ?: throw ErreurServeur(HttpStatusCode.NotFound, "membre_inconnu", "Membre inconnu")
        val appareils = lister(
            "SELECT numero, cree_le, actif, reveil_type FROM appareils WHERE membre = ? ORDER BY cree_le",
            appelant.membre,
        ) { AppareilDonnees(it.getInt(1), it.getLong(2), it.getInt(3) == 1, TypeReveil.valueOf(it.getString(4))) }
        val ids = appareilsDe(appelant.membre)
        val (medias, octets) = premier(
            "SELECT COUNT(*), COALESCE(SUM(taille), 0) FROM medias WHERE auteur IN (${marques(ids)})", *ids.toTypedArray(),
        ) { it.getInt(1) to it.getLong(2) }!!
        DonneesServeur(
            membre = appelant.membre,
            inscritLe = inscritLe,
            membresEspace = compter("SELECT COUNT(*) FROM membres WHERE espace = ?", appelant.espace),
            appareils = appareils,
            sauvegarde = premier("SELECT taille, depose_le FROM sauvegardes WHERE membre = ?", appelant.membre) {
                SauvegardeDeposee(it.getLong(1), it.getLong(2))
            },
            transferts = compter("SELECT COUNT(*) FROM transferts WHERE appareil IN (${marques(ids)})", *ids.toTypedArray()),
            messagesEnAttente = compter("SELECT COUNT(*) FROM boites WHERE destinataire IN (${marques(ids)})", *ids.toTypedArray()),
            medias = medias,
            octetsMedias = octets,
            // Une note convertie au format 2 garde son identifiant : comptée une fois.
            notesCommunes = compter(
                "SELECT COUNT(*) FROM (SELECT id FROM notes WHERE espace = ? UNION SELECT id FROM notes2 WHERE espace = ?)",
                appelant.espace,
                appelant.espace,
            ),
            evenementsCommuns = compter("SELECT COUNT(*) FROM agenda WHERE espace = ?", appelant.espace),
        )
    }

    /**
     * Efface le membre de [appelant] (droit à l'effacement).
     *
     * @return les appareils effacés, pour couper leurs jetons et leurs connexions.
     */
    suspend fun effacer(appelant: Appelant): List<String> {
        val bilan = base.tx {
            val appareils = appareilsDe(appelant.membre)
            val transferts = lister(
                "SELECT id FROM transferts WHERE appareil IN (${marques(appareils)})", *appareils.toTypedArray(),
            ) { it.getString(1) }
            val dernier = compter("SELECT COUNT(*) FROM membres WHERE espace = ?", appelant.espace) <= 1

            // Médias : ceux de tout l'espace s'il se vide, sinon les siens que personne n'attend plus.
            val mediasEffaces = if (dernier) {
                lister("SELECT id FROM medias WHERE espace = ?", appelant.espace) { it.getString(1) }
            } else {
                executer(
                    "DELETE FROM medias_destinataires WHERE appareil IN (${marques(appareils)})", *appareils.toTypedArray(),
                )
                lister(
                    """SELECT m.id FROM medias m WHERE m.auteur IN (${marques(appareils)}) AND m.persistant = 0 AND NOT EXISTS
                       (SELECT 1 FROM medias_destinataires d WHERE d.media = m.id AND d.recu_le IS NULL)""",
                    *appareils.toTypedArray(),
                ) { it.getString(1) }
            }
            mediasEffaces.forEach { executer("DELETE FROM medias WHERE id = ?", it) }

            appareils.forEach { appareil ->
                executer("DELETE FROM boites WHERE destinataire = ?", appareil)
                executer("DELETE FROM depots WHERE expediteur = ?", appareil)
                executer("DELETE FROM transferts WHERE appareil = ?", appareil)
                // Clés publiques et pré-clés partent avec l'appareil (ON DELETE CASCADE).
                executer("DELETE FROM appareils WHERE id = ?", appareil)
            }
            executer("DELETE FROM sauvegardes WHERE membre = ?", appelant.membre)
            executer("DELETE FROM membres WHERE id = ?", appelant.membre)

            if (dernier) {
                executer("DELETE FROM notes WHERE espace = ?", appelant.espace)
                executer("DELETE FROM notes2 WHERE espace = ?", appelant.espace)
                executer("DELETE FROM agenda WHERE espace = ?", appelant.espace)
                executer("DELETE FROM invitations WHERE espace = ?", appelant.espace)
                executer("DELETE FROM espaces WHERE id = ?", appelant.espace)
            }
            Bilan(appareils, transferts, mediasEffaces)
        }
        medias.effacerFichiers(bilan.medias)
        sauvegardes.effacerFichiers(appelant.membre, bilan.transferts)
        return bilan.appareils
    }

    private class Bilan(val appareils: List<String>, val transferts: List<String>, val medias: List<String>)

    private fun Connection.appareilsDe(membre: String): List<String> =
        lister("SELECT id FROM appareils WHERE membre = ?", membre) { it.getString(1) }

    private fun Connection.compter(sql: String, vararg parametres: Any?): Int =
        premier(sql, *parametres) { it.getInt(1) } ?: 0

    /** « ?, ?, ? » pour une clause IN ; « NULL » si la liste est vide, qui ne trouve rien. */
    private fun marques(liste: List<*>): String = if (liste.isEmpty()) "NULL" else liste.joinToString(", ") { "?" }
}
