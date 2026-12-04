package fr.agdc.cocooning.di

import fr.agdc.cocooning.core.reseau.ChiffreurEcriture
import fr.agdc.cocooning.core.reseau.EcritureConversation
import fr.agdc.cocooning.core.reseau.IndicateurEcriture
import fr.agdc.cocooning.core.reseau.Synchroniseur
import fr.agdc.cocooning.core.synchro.Synchronisation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * « En train d'écrire » (EF-MSG-07) relié à la WebSocket : chaque état part chiffré par la clé de
 * couple vers les téléphones déjà vus du partenaire, seulement si la WebSocket est ouverte. Sans
 * clé de couple, la première est créée et part chez l'autre à la relève suivante : l'indicateur
 * marche dès qu'elle est arrivée.
 */
class EcritureApp(
    private val portee: CoroutineScope,
    private val synchroniseur: Synchroniseur,
    private val synchronisation: Synchronisation,
    private val trousseau: TrousseauPreferences,
) : EcritureConversation {
    private val indicateur = IndicateurEcriture(portee, envoyer = ::envoyer)

    override val partenaireEcrit: StateFlow<Boolean> get() = indicateur.partenaireEcrit

    override fun saisieModifiee(texte: String) = indicateur.saisieModifiee(texte)

    override fun arret() = indicateur.arret()

    init {
        portee.launch {
            synchronisation.ephemeres.collect { (expediteur, contenu) -> recevoir(expediteur, contenu) }
        }
    }

    private suspend fun recevoir(expediteur: String, contenu: ByteArray) {
        val destinations = synchroniseur.destinationsEphemeres() ?: return
        if (expediteur !in destinations.partenaires) return
        val ecrit = chiffreur(destinations.espace).dechiffrer(contenu, expediteur, destinations.moi) ?: return
        indicateur.recu(ecrit)
    }

    private suspend fun envoyer(ecrit: Boolean) {
        try {
            val destinations = synchroniseur.destinationsEphemeres() ?: return
            if (destinations.partenaires.isEmpty()) return
            if (trousseau.lire().active == null) {
                trousseau.assurer()
                synchronisation.demanderSynchro()
                return
            }
            val chiffreur = chiffreur(destinations.espace)
            for (appareil in destinations.partenaires) {
                val contenu = chiffreur.chiffrer(ecrit, destinations.moi, appareil) ?: return
                synchronisation.envoyerEphemere(appareil, contenu)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Un éphémère manqué ne compte pas.
        }
    }

    private fun chiffreur(espace: String) = ChiffreurEcriture(espace, cles = { trousseau.lire().cles })
}
