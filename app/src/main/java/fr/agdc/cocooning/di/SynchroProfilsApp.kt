package fr.agdc.cocooning.di

import fr.agdc.cocooning.core.messagerie.donnees.EvenementRecu
import fr.agdc.cocooning.core.profil.CouleurProfil
import fr.agdc.cocooning.core.profil.EnvoiHumeur
import fr.agdc.cocooning.core.profil.EtatProfils
import fr.agdc.cocooning.core.profil.PhotosProfils
import fr.agdc.cocooning.core.profil.PhotosProfilsMemoire
import fr.agdc.cocooning.core.profil.empreintePhoto
import fr.agdc.cocooning.core.profil.MagasinProfils
import fr.agdc.cocooning.core.profil.Profil
import fr.agdc.cocooning.core.profil.Sexe
import fr.agdc.cocooning.core.profil.recevoirHumeur
import fr.agdc.cocooning.core.profil.recevoirProfil
import fr.agdc.cocooning.core.reseau.ErreurReseau
import fr.agdc.cocooning.core.reseau.Synchroniseur
import fr.agdc.cocooning.protocole.contenu.ContenuClair
import java.time.Clock
import java.time.ZoneId

/**
 * Profils et humeurs entre les membres (EF-ONB-05, EF-NTF-08 à 11), par la messagerie Signal :
 * le serveur ne voit passer que des messages chiffrés.
 *
 * Le profil part chez chaque appareil des autres membres qui ne l'a pas encore reçu : un
 * partenaire qui rejoint plus tard, ou qui change de téléphone, le reçoit à la synchro suivante.
 * L'humeur part une fois ; sans destinataire (personne n'a rejoint), elle attend, sauf si elle a
 * expiré entre-temps.
 *
 * @param notifier appelé pour une humeur reçue (membre, envoi), ou son retrait (envoi nul).
 */
class SynchroProfilsApp(
    private val synchroniseur: Synchroniseur,
    private val magasin: MagasinProfils,
    private val photos: PhotosProfils = PhotosProfilsMemoire(),
    private val horloge: Clock = Clock.systemUTC(),
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val notifier: suspend (membre: String, envoi: EnvoiHumeur?) -> Unit = { _, _ -> },
) {
    /** À appeler après la synchro des messages, une fois le téléphone inscrit. */
    suspend fun synchroniser() {
        val etat = magasin.lire()
        val moi = etat.moi ?: return
        oublierLesPartis(etat)
        val appareils = synchroniseur.appareilsDesAutres()
        if ((appareils - etat.profilEnvoyeA).isNotEmpty()) {
            val photo = if (moi.photo != null) photos.lire(PhotosProfils.MOI) else null
            val atteints = synchroniseur.envoyerProfil(moi.prenom, moi.sexe.versProtocole(), moi.couleur, photo)
            if (atteints != null) {
                // Ne retient que si le profil n'a pas changé pendant l'envoi.
                magasin.modifier { if (it.moi == moi) it.copy(profilEnvoyeA = it.profilEnvoyeA + atteints) else it }
            }
        }
        if (etat.humeurAEnvoyer) {
            val envoi = etat.maHumeur
            if (envoi != null && !envoi.actif(horloge.instant(), zone())) {
                magasin.modifier { if (it.maHumeur == envoi) it.copy(maHumeur = null, humeurAEnvoyer = false) else it }
                return
            }
            val contenu = envoi?.let { ContenuClair.Humeur(it.puces, it.texte) } ?: ContenuClair.Humeur(efface = true)
            if (synchroniseur.envoyerHumeur(contenu) != null) {
                magasin.modifier { if (it.maHumeur == envoi) it.copy(humeurAEnvoyer = false) else it }
            }
        }
    }

    /**
     * Un membre qui a effacé son compte (ENF-RGPD-03) disparaît de l'espace : son prénom, sa
     * photo, son humeur et le résumé de son cycle sont retirés de ce téléphone.
     */
    private suspend fun oublierLesPartis(etat: EtatProfils) {
        if (etat.autres.isEmpty()) return
        // Hors ligne, rien n'est oublié : seul le serveur sait qui est parti.
        val presents = try {
            synchroniseur.autresMembres()
        } catch (e: ErreurReseau) {
            return
        }
        val partis = etat.autres.keys - presents
        if (partis.isEmpty()) return
        partis.forEach { photos.ecrire(it, null) }
        magasin.modifier { it.sans(partis) }
    }

    /** Range un profil ou une humeur reçus d'un autre membre. */
    suspend fun recevoir(evenement: EvenementRecu) {
        when (evenement) {
            is EvenementRecu.Profil -> {
                if (evenement.prenom.isBlank()) return
                val membre = evenement.auteur.valeur
                photos.ecrire(membre, evenement.photo)
                magasin.recevoirProfil(
                    membre,
                    Profil(
                        prenom = evenement.prenom,
                        sexe = evenement.sexe.versDomaine(),
                        couleur = CouleurProfil.depuisCode(evenement.couleur)?.code,
                        photo = evenement.photo?.let(::empreintePhoto),
                    ),
                )
            }
            is EvenementRecu.Humeur -> {
                val envoi = if (evenement.efface) {
                    null
                } else {
                    runCatching {
                        EnvoiHumeur(evenement.puces, evenement.texte?.takeIf { it.isNotBlank() }, evenement.le.toEpochMilli())
                    }.getOrNull() ?: return
                }
                magasin.recevoirHumeur(evenement.auteur.valeur, envoi)
                notifier(evenement.auteur.valeur, envoi)
            }
            else -> Unit
        }
    }
}

/** L'état des profils sans aucune trace des membres [partis]. */
internal fun EtatProfils.sans(partis: Set<String>): EtatProfils = copy(
    autres = autres - partis,
    humeursRecues = humeursRecues - partis,
    resumesCycle = resumesCycle - partis,
    alertesReglesFaites = alertesReglesFaites - partis,
    phasesEnAttente = phasesEnAttente - partis,
    surnoms = surnoms - partis,
)

fun Sexe.versProtocole(): ContenuClair.Sexe = when (this) {
    Sexe.Femme -> ContenuClair.Sexe.Femme
    Sexe.Homme -> ContenuClair.Sexe.Homme
}

fun ContenuClair.Sexe.versDomaine(): Sexe = when (this) {
    ContenuClair.Sexe.Femme -> Sexe.Femme
    ContenuClair.Sexe.Homme -> Sexe.Homme
}
