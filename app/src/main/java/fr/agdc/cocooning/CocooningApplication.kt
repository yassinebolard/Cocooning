package fr.agdc.cocooning

import android.app.Application
import fr.agdc.cocooning.core.agenda.rappels.HoteAgenda
import fr.agdc.cocooning.core.agenda.rappels.RappelsAgenda
import fr.agdc.cocooning.core.cycle.rappel.HoteQuestionnaire
import fr.agdc.cocooning.core.cycle.rappel.RappelQuestionnaire
import fr.agdc.cocooning.core.medias.NettoyageMediasClairs
import fr.agdc.cocooning.core.profil.NotificationsVerrou
import fr.agdc.cocooning.di.ConteneurApp
import fr.agdc.cocooning.core.synchro.HoteSynchro
import fr.agdc.cocooning.core.synchro.Synchronisation
import fr.agdc.cocooning.feature.sos.CentraleSos
import fr.agdc.cocooning.feature.sos.HoteSos
import fr.agdc.cocooning.feature.sauvegarde.HoteSauvegarde
import fr.agdc.cocooning.feature.sauvegarde.SauvegardeAutomatique
import fr.agdc.cocooning.feature.sauvegarde.TravailSauvegarde

class CocooningApplication : Application(), HoteSynchro, HoteSos, HoteAgenda, HoteQuestionnaire, HoteSauvegarde {
    val conteneur: ConteneurApp by lazy { ConteneurApp(this) }

    override val synchronisation: Synchronisation get() = conteneur.synchronisation

    override val sos: CentraleSos get() = conteneur.sos

    override val rappelsAgenda: RappelsAgenda get() = conteneur.rappelsAgenda

    override val rappelQuestionnaire: RappelQuestionnaire get() = conteneur.rappelQuestionnaire

    override val sauvegardeAutomatique: SauvegardeAutomatique? get() = conteneur.dependancesSauvegarde.automatique

    override fun onCreate() {
        super.onCreate()
        // Notifications discrètes : neutres sur l'écran verrouillé, complètes une fois déverrouillé (EF-NTF-06).
        NotificationsVerrou.ecouter(this)
        // Verrou de l'appli : notifications neutres tant qu'il demande son code.
        conteneur.brancherVerrouNotifications()
        synchronisation.demarrer()
        // Canaux du S.O.S, son d'origine après un plantage, alerte en cours après un redémarrage.
        sos.demarrer()
        // Copie dans l'agenda du téléphone et alarme du prochain rappel (EF-CAL-02 et 03).
        conteneur.demarrerCalendrier()
        // Rappel du questionnaire du cycle (EF-CYC-06), reposé après un redémarrage du téléphone.
        conteneur.demarrerQuestionnaire()
        // Alertes du cycle de la partenaire, à l'heure d'envoi choisie (EF-NTF-04).
        conteneur.demarrerAlertesCycle()
        // Sauvegarde quotidienne sur le serveur (EF-CPT-08) ; sans effet tant qu'elle n'est pas activée.
        TravailSauvegarde.planifier(this)
        // Médias en clair laissés dans le cache par un arrêt brutal (revue MASVS, STORAGE-2).
        Thread({ NettoyageMediasClairs.nettoyer(cacheDir) }, "nettoyage-medias").start()
    }
}
