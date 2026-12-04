package fr.agdc.cocooning.di

import fr.agdc.cocooning.core.messagerie.domaine.IdMessage
import fr.agdc.cocooning.core.messagerie.domaine.PieceJointe
import fr.agdc.cocooning.core.messagerie.donnees.ResultatMessagerie
import fr.agdc.cocooning.core.reseau.ServiceMessagerie
import fr.agdc.cocooning.core.synchro.Synchronisation

/**
 * La messagerie de l'onglet, reliée à la synchronisation en arrière-plan : un message écrit part
 * au retour du réseau même si l'appli est fermée entre-temps (ADR 0003, section 7), et le
 * réveil est donné au serveur dès que le téléphone est inscrit.
 *
 * @param onInscrit appelé après chaque inscription réussie (la pastille des non lus se rebranche).
 */
class ServiceMessagerieSynchronisee(
    private val service: ServiceMessagerie,
    private val onInscrit: () -> Unit = {},
    private val synchronisation: () -> Synchronisation,
) : ServiceMessagerie by service {

    override suspend fun creerEspace(): Pair<String, Long> =
        service.creerEspace().also { apresInscription() }

    override suspend fun rejoindre(code: String) {
        service.rejoindre(code)
        apresInscription()
    }

    override suspend fun reprendre() {
        service.reprendre()
        apresInscription()
    }

    private fun apresInscription() {
        synchronisation().apresInscription()
        onInscrit()
    }

    override suspend fun ecrire(texte: String, reponseA: IdMessage?): ResultatMessagerie =
        service.ecrire(texte, reponseA).also { if (it is ResultatMessagerie.Fait) synchronisation().demanderSynchro() }

    /** Un média part aussi en arrière-plan ; un envoi coupé reprend au morceau près. */
    override suspend fun envoyerMedia(piece: PieceJointe, reponseA: IdMessage?): ResultatMessagerie =
        service.envoyerMedia(piece, reponseA).also { if (it is ResultatMessagerie.Fait) synchronisation().demanderSynchro() }

    override suspend fun reessayer(id: IdMessage): ResultatMessagerie =
        service.reessayer(id).also { if (it is ResultatMessagerie.Fait) synchronisation().demanderSynchro() }

    override suspend fun supprimerPourTous(id: IdMessage): ResultatMessagerie =
        service.supprimerPourTous(id).also { if (it is ResultatMessagerie.Fait) synchronisation().demanderSynchro() }

    override suspend fun reagir(id: IdMessage, emoji: String?): ResultatMessagerie =
        service.reagir(id, emoji).also { if (it is ResultatMessagerie.Fait) synchronisation().demanderSynchro() }
}
