package fr.agdc.cocooning.core.profil

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Tout ce que ce téléphone sait des profils et des humeurs.
 *
 * @param profilEnvoyeA appareils des autres membres qui ont reçu la version actuelle de [moi] ;
 *   vidé à chaque changement de profil, pour que le nouveau reparte chez tout le monde.
 * @param humeurAEnvoyer [maHumeur] (ou son retrait, si elle est nulle) n'est pas encore partie.
 */
@Serializable
data class EtatProfils(
    val moi: Profil? = null,
    val autres: Map<String, Profil> = emptyMap(),
    val humeursRecues: Map<String, EnvoiHumeur> = emptyMap(),
    val maHumeur: EnvoiHumeur? = null,
    val humeurAEnvoyer: Boolean = false,
    val profilEnvoyeA: Set<String> = emptySet(),
    /** Où en est le parcours du premier lancement ; nul quand il n'a jamais commencé. */
    val parcours: EtatParcours? = null,
    /** Ce que je partage de mon cycle (EF-CYC-12), si je suis une femme. */
    val partageCycle: ReglagesPartageCycle = ReglagesPartageCycle(),
    /** Dernier résumé de mon cycle envoyé ; nul tant que rien n'est jamais parti. */
    val envoiCycle: EnvoiCycle? = null,
    /** Résumés reçus de chaque partenaire, par identifiant de membre. */
    val resumesCycle: Map<String, ResumeCycle> = emptyMap(),
    /** Ce que je veux recevoir des résumés (EF-NTF-01 et 03). */
    val alertesCycle: AlertesCycle = AlertesCycle(),
    /** Début de fourchette (jour depuis 1970) déjà annoncé par l'alerte avant les règles, par membre. */
    val alertesReglesFaites: Map<String, Long> = emptyMap(),
    /** Partenaires dont le changement de phase attend l'heure d'envoi. */
    val phasesEnAttente: Set<String> = emptySet(),
    /** Réglages des notifications de ce téléphone (EF-NTF-04 et 05). */
    val notifications: ReglagesNotifications = ReglagesNotifications(),
    /** Configuration guidée (EF-ONB-11) ; nulle tant qu'elle n'a jamais été ouverte. */
    val configuration: EtatConfiguration? = null,
    /** Blocage des captures d'écran sur ce téléphone (ENF-SEC-08). */
    val captures: ReglagesCaptures = ReglagesCaptures(),
    /**
     * Accord explicite de madame pour le suivi de son cycle, donnée de santé (ENF-RGPD-01), en
     * millisecondes depuis 1970 ; nul tant qu'elle n'a pas accepté, ou après « Effacer le cycle ».
     */
    val consentementCycle: Long? = null,
    /** Réglages de la messagerie de ce téléphone (réaction du double tap). */
    val messagerie: ReglagesMessagerie = ReglagesMessagerie(),
    /** Surnoms donnés aux autres membres sur ce téléphone, par identifiant ([Surnom]). Jamais envoyés. */
    val surnoms: Map<String, String> = emptyMap(),
)

/**
 * Reprise du parcours à la même étape après une fermeture de l'appli (EF-ONB-01).
 *
 * @param etape nom de l'étape, défini par l'écran du parcours.
 * @param code code d'invitation affiché, pour le remontrer sans en créer un autre.
 * @param codeExpireLe expiration du code, en millisecondes depuis 1970.
 */
@Serializable
data class EtatParcours(
    val etape: String,
    val code: String? = null,
    val codeExpireLe: Long? = null,
)

interface MagasinProfils {
    val etat: Flow<EtatProfils>

    suspend fun lire(): EtatProfils = etat.first()

    /** Modifie l'état d'un seul tenant, sans écriture concurrente perdue. */
    suspend fun modifier(transformation: (EtatProfils) -> EtatProfils)
}

/** Mon profil choisi ou modifié : il devra repartir chez tous les autres membres. */
suspend fun MagasinProfils.choisirProfil(profil: Profil) = modifier {
    // Le parcours ne connaît que le prénom et le sexe : la couleur et la photo déjà choisies restent.
    val complet = profil.copy(couleur = profil.couleur ?: it.moi?.couleur, photo = profil.photo ?: it.moi?.photo)
    if (it.moi == complet) it else it.copy(moi = complet, profilEnvoyeA = emptySet())
}

suspend fun MagasinProfils.recevoirProfil(membre: String, profil: Profil) = modifier {
    it.copy(autres = it.autres + (membre to profil))
}

/** Remplace mon envoi en cours, ou le retire si [envoi] est nul (EF-NTF-11). */
suspend fun MagasinProfils.changerMaHumeur(envoi: EnvoiHumeur?) = modifier {
    it.copy(maHumeur = envoi, humeurAEnvoyer = true)
}

/** Un retrait efface la carte ; un nouvel envoi remplace le précédent du même membre. */
suspend fun MagasinProfils.recevoirHumeur(membre: String, envoi: EnvoiHumeur?) = modifier {
    it.copy(humeursRecues = if (envoi == null) it.humeursRecues - membre else it.humeursRecues + (membre to envoi))
}

/** Madame change ce qu'elle partage : le résumé repart à la synchro suivante. */
suspend fun MagasinProfils.changerPartageCycle(reglages: ReglagesPartageCycle) = modifier { it.copy(partageCycle = reglages) }

suspend fun MagasinProfils.changerAlertesCycle(alertes: AlertesCycle) = modifier { it.copy(alertesCycle = alertes) }

/**
 * Range un résumé reçu, ou l'efface ([resume] nul) quand madame coupe le partage : rien de ce
 * qu'elle a partagé ne reste sur le téléphone de monsieur. Renvoie le résumé précédent.
 */
suspend fun MagasinProfils.recevoirResumeCycle(membre: String, resume: ResumeCycle?): ResumeCycle? {
    var precedent: ResumeCycle? = null
    modifier {
        precedent = it.resumesCycle[membre]
        if (resume == null) {
            it.copy(
                resumesCycle = it.resumesCycle - membre,
                alertesReglesFaites = it.alertesReglesFaites - membre,
                phasesEnAttente = it.phasesEnAttente - membre,
            )
        } else {
            it.copy(resumesCycle = it.resumesCycle + (membre to resume))
        }
    }
    return precedent
}

class MagasinProfilsMemoire(initial: EtatProfils = EtatProfils()) : MagasinProfils {
    private val flux = MutableStateFlow(initial)
    override val etat: Flow<EtatProfils> = flux
    override suspend fun modifier(transformation: (EtatProfils) -> EtatProfils) = flux.update(transformation)
}

/**
 * Rangé dans les préférences chiffrées (ENF-SEC-04), donc dans la sauvegarde EF-CPT-08 : un
 * téléphone restauré garde les prénoms sans attendre que l'autre les renvoie.
 */
class MagasinProfilsPreferences(private val preferences: DataStore<Preferences>) : MagasinProfils {
    override val etat: Flow<EtatProfils> = preferences.data.map { decoder(it[CLE]) }.distinctUntilChanged()

    override suspend fun modifier(transformation: (EtatProfils) -> EtatProfils) {
        preferences.edit { p -> p[CLE] = json.encodeToString(EtatProfils.serializer(), transformation(decoder(p[CLE]))) }
    }

    private fun decoder(texte: String?): EtatProfils =
        texte?.let { runCatching { json.decodeFromString(EtatProfils.serializer(), it) }.getOrNull() } ?: EtatProfils()

    private companion object {
        val CLE = stringPreferencesKey("profils_etat")
        val json = Json { ignoreUnknownKeys = true }
    }
}
