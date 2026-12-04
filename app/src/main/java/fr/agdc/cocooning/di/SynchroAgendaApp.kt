package fr.agdc.cocooning.di

import fr.agdc.cocooning.core.agenda.donnees.AgendaRepositoryLocal
import fr.agdc.cocooning.core.agenda.synchro.ChiffreurEvenements
import fr.agdc.cocooning.core.agenda.synchro.SynchroAgenda
import fr.agdc.cocooning.core.messagerie.donnees.CleCouple
import fr.agdc.cocooning.core.notes.synchro.RapportNotes
import fr.agdc.cocooning.core.reseau.Synchroniseur
import fr.agdc.cocooning.protocole.api.CheminsApi

/**
 * Synchro du calendrier commun (EF-CAL-05), juste après celle des notes et sur le même modèle :
 * même clé de couple, mêmes réveils, routes `/v1/agenda` du serveur. La première clé est créée
 * quand un évènement doit partir et qu'aucune n'existe encore (ni créée par les notes, ni reçue).
 */
class SynchroAgendaApp(
    private val synchroniseur: Synchroniseur,
    private val trousseau: TrousseauPreferences,
    private val depot: AgendaRepositoryLocal,
    private val espace: suspend () -> String?,
) {
    suspend fun synchroniser(): RapportNotes? {
        val idEspace = espace() ?: return null
        if (depot.aEnvoyer().isNotEmpty()) trousseau.assurer()
        if (trousseau.aEnvoyer()) {
            val cles = trousseau.lire().cles.map { (id, cle) -> CleCouple(id, cle) }
            if (synchroniseur.envoyerClesCouple(cles)) trousseau.envoye()
        }
        return SynchroAgenda(
            depot,
            ServeurNotesSynchroniseur(synchroniseur, CheminsApi.AGENDA),
            ChiffreurEvenements(idEspace) { trousseau.lire() },
        ).synchroniser()
    }
}
