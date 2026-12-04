package fr.agdc.cocooning.core.agenda.synchro

import fr.agdc.cocooning.core.agenda.domaine.DocumentEvenement
import fr.agdc.cocooning.core.agenda.donnees.AgendaRepositoryLocal
import fr.agdc.cocooning.core.notes.synchro.ChiffreurCouple
import fr.agdc.cocooning.core.notes.synchro.RapportNotes
import fr.agdc.cocooning.core.notes.synchro.ResultatDepotNote
import fr.agdc.cocooning.core.notes.synchro.ServeurNotes
import fr.agdc.cocooning.core.notes.synchro.TrousseauCouple

/** Chiffrement des évènements : même clé de couple que les notes, autres données associées. */
class ChiffreurEvenements(espace: String, trousseau: suspend () -> TrousseauCouple) :
    ChiffreurCouple<DocumentEvenement>("cocooning-agenda-v1", espace, DocumentEvenement.serializer(), DocumentEvenement::id, trousseau)

/**
 * Synchro du calendrier commun avec le serveur (EF-CAL-05), sur le modèle exact des notes
 * (docs/notes-synchro.md, option A) : relève des versions déposées depuis le dernier numéro vu,
 * puis envoi des évènements partagés qui ont changé, en fusionnant une version dépassée avant de
 * réessayer. Les évènements privés ne partent jamais.
 *
 * @param serveur les routes `/v1/agenda` du serveur.
 */
class SynchroAgenda(
    private val depot: AgendaRepositoryLocal,
    private val serveur: ServeurNotes,
    private val chiffreur: ChiffreurEvenements,
) {
    suspend fun synchroniser(): RapportNotes {
        val (recues, illisiblesReleve) = relever()
        val (envoyees, illisiblesEnvoi) = envoyer()
        return RapportNotes(recues, envoyees, illisiblesReleve + illisiblesEnvoi)
    }

    private suspend fun relever(): Pair<Int, Int> {
        var curseur = depot.curseur()
        var recues = 0
        do {
            val lot = serveur.relever(curseur)
            for (version in lot.notes) {
                // Clé de couple pas encore reçue : on s'arrête sans avancer, la relève suivante reprendra ici.
                val document = chiffreur.dechiffrer(version.id, version.contenu) ?: return recues to 1
                depot.recevoirDuServeur(document, version.seq)
                recues++
                curseur = version.seq
                depot.ecrireCurseur(curseur)
            }
        } while (lot.suite && lot.notes.isNotEmpty())
        return recues to 0
    }

    private suspend fun envoyer(): Pair<Int, Int> {
        if (!chiffreur.pretAChiffrer()) return 0 to 0
        var envoyees = 0
        var illisibles = 0
        for (aEnvoyer in depot.aEnvoyer()) {
            var rangee = aEnvoyer
            for (essai in 1..ESSAIS_MAX) {
                when (val resultat = serveur.deposer(rangee.document.id, rangee.seqServeur, chiffreur.chiffrer(rangee.document))) {
                    is ResultatDepotNote.Deposee -> {
                        depot.marquerEnvoye(rangee.document, resultat.seq)
                        envoyees++
                        break
                    }
                    is ResultatDepotNote.VersionDepassee -> {
                        val actuelle = resultat.actuelle
                        val document = actuelle?.let { chiffreur.dechiffrer(it.id, it.contenu) }
                        if (actuelle == null || document == null) {
                            illisibles++
                            break
                        }
                        depot.recevoirDuServeur(document, actuelle.seq)
                        rangee = depot.evenementRange(rangee.document.id) ?: break
                        if (!rangee.aEnvoyer || rangee.prive) break
                    }
                }
            }
        }
        return envoyees to illisibles
    }

    private companion object {
        const val ESSAIS_MAX = 5
    }
}
