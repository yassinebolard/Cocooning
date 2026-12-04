package fr.agdc.cocooning.feature.sos.domaine

import fr.agdc.cocooning.protocole.contenu.ContenuClair
import kotlinx.serialization.Serializable

/*
 * État du S.O.S sur ce téléphone (cahier, section 6 ; EF-SOS-03 à 10, EF-NTF-07) : l'alerte que
 * j'ai déclenchée, celles que j'ai reçues, mes réglages, et le son d'origine à rétablir. Rangé en
 * JSON dans les préférences chiffrées. Aucune dépendance Android : les règles se testent sur la JVM.
 */

/** Durées du cahier des charges. */
object DureesSos {
    /** La position est envoyée toutes les 10 s (EF-SOS-04)… */
    const val INTERVALLE_POSITION_MS = 10_000L

    /** … toutes les minutes en économie extrême, batterie à 15 % ou moins (cahier 6.9)… */
    const val INTERVALLE_ECONOMIE_MS = 60_000L

    /** … et toutes les 5 min à 5 % ou moins, pour tenir le plus longtemps possible. */
    const val INTERVALLE_CRITIQUE_MS = 5 * 60_000L

    /**
     * Repli : sans clôture par le partenaire ni par la phrase, l'alerte s'éteint seule au bout de
     * 72 h (cahier 6.8). Il n'y a plus de limite de 30 min : la position part tant que la batterie tient.
     */
    const val DUREE_MAX_MS = 72 * 3_600_000L

    /** Délai entre la phrase de sauvegarde saisie chez l'émetteur et la fin de l'alerte (cahier 6.8). */
    const val DELAI_PHRASE_MS = 3_600_000L

    /** Sans « J'ai vu » après 60 s, le SMS de secours et le 112 sont proposés (EF-SOS-08). */
    const val DELAI_ACCUSE_MS = 60_000L

    /** Une alerte reçue en retard au-delà de ce délai ne sonne plus (téléphone éteint toute la durée). */
    const val RETARD_MAX_MS = DUREE_MAX_MS

    /** Une alerte reçue terminée reste consultable un jour, puis disparaît de l'écran. */
    const val CONSERVATION_MS = 24 * 3_600_000L
}

/**
 * Rythme de l'alerte selon la batterie (cahier 6.9). En charge, toujours le rythme normal.
 * À [SEUIL_ECONOMIE] % ou moins, « économie extrême » : position espacée, écrans sobres, rien d'animé.
 */
object RythmeSos {
    const val SEUIL_ECONOMIE = 15
    const val SEUIL_CRITIQUE = 5

    fun economie(batterie: Int?, enCharge: Boolean): Boolean = !enCharge && batterie != null && batterie <= SEUIL_ECONOMIE

    fun intervalle(batterie: Int?, enCharge: Boolean): Long = when {
        !economie(batterie, enCharge) -> DureesSos.INTERVALLE_POSITION_MS
        batterie!! <= SEUIL_CRITIQUE -> DureesSos.INTERVALLE_CRITIQUE_MS
        else -> DureesSos.INTERVALLE_ECONOMIE_MS
    }
}

/** Pourquoi une alerte émise s'est arrêtée (cahier 6.8). */
@Serializable
enum class RaisonFin {
    /** Alerte d'essai arrêtée par l'émetteur, sans code. */
    Essai,

    /** Close par le partenaire avec le code d'annulation (ou sa confirmation, sans code). */
    Partenaire,

    /** Fin programmée par la phrase de sauvegarde de l'émetteur, que le partenaire n'a pas refusée. */
    Phrase,

    /** Repli automatique au bout de [DureesSos.DUREE_MAX_MS]. */
    Repli,
}

/** Un point GPS (cahier 6.3). [precision] en mètres, [mesureeLe] en ms depuis 1970. */
@Serializable
data class PointSos(
    val latitude: Double,
    val longitude: Double,
    val precision: Float,
    val mesureeLe: Long,
    val vitesse: Float? = null,
) {
    fun versProtocole() = ContenuClair.PositionSos(latitude, longitude, precision, mesureeLe, vitesse)

    companion object {
        fun depuis(p: ContenuClair.PositionSos) = PointSos(p.latitude, p.longitude, p.precision, p.mesureeLe, p.vitesse)
    }
}

/**
 * L'alerte déclenchée sur ce téléphone.
 *
 * Une vraie alerte ne s'arrête jamais par un geste fait sur ce téléphone (cahier 6.8) : un
 * agresseur peut forcer la victime à poser son doigt ou à donner son code. « Arrêter »
 * ([arretDemandeLe]) ferme seulement l'écran ; l'alerte et la position continuent en silence. Elle
 * finit par le code d'annulation saisi sur le téléphone du partenaire, par la phrase de sauvegarde
 * (avec un délai que le partenaire peut refuser), ou par le repli automatique.
 *
 * @param envoyeeLe heure où le serveur a accepté le début de l'alerte ; nulle tant qu'elle n'est pas partie.
 * @param echecEnvoi le dernier essai d'envoi a échoué (pas de réseau, serveur injoignable).
 * @param temoinCode témoin du code d'annulation, figé au déclenchement.
 * @param arretDemandeLe « Arrêter » touché : plus rien ne s'affiche ici, l'alerte continue.
 * @param finProgrammeeLe fin programmée par la phrase de sauvegarde.
 * @param phraseRefusee le partenaire a refusé la fin par la phrase : elle ne sert plus pour cette alerte.
 * @param sansRepli pas d'extinction automatique au bout de 72 h (choix de l'émetteur, figé au déclenchement).
 */
@Serializable
data class AlerteEmise(
    val id: String,
    val test: Boolean,
    val declencheeLe: Long,
    val envoyeeLe: Long? = null,
    val recueLe: Long? = null,
    val vueLe: Long? = null,
    val finLe: Long? = null,
    val derniere: PointSos? = null,
    val echecEnvoi: Boolean = false,
    val batterie: Int? = null,
    val temoinCode: String? = null,
    val arretDemandeLe: Long? = null,
    val finProgrammeeLe: Long? = null,
    val phraseRefusee: Boolean = false,
    val raisonFin: RaisonFin? = null,
    val sansRepli: Boolean = false,
) {
    val enCours: Boolean get() = finLe == null

    /** En cours et montrée sur ce téléphone : ni finie, ni cachée par « Arrêter ». */
    val visible: Boolean get() = enCours && arretDemandeLe == null

    private val repli: Long get() = if (sansRepli) Long.MAX_VALUE else declencheeLe + DureesSos.DUREE_MAX_MS

    /** L'heure où l'alerte s'arrêtera seule : fin programmée par la phrase, sinon le repli. */
    val finPrevue: Long get() = minOf(repli, finProgrammeeLe ?: Long.MAX_VALUE)

    /** Raison de la fin si elle arrive seule à [finPrevue]. */
    val raisonFinPrevue: RaisonFin get() = if (finProgrammeeLe != null && finProgrammeeLe <= repli) RaisonFin.Phrase else RaisonFin.Repli

    /**
     * SMS de secours et 112 proposés (EF-SOS-08) : pas de « J'ai vu » 60 s après le déclenchement,
     * ou alerte qui n'a pas pu partir du tout. Jamais une fois l'alerte cachée.
     */
    fun secoursPropose(maintenant: Long): Boolean =
        visible && vueLe == null && (maintenant - declencheeLe >= DureesSos.DELAI_ACCUSE_MS || (echecEnvoi && envoyeeLe == null))

    fun versProtocole(type: ContenuClair.TypeSos, point: PointSos? = derniere) = ContenuClair.Sos(
        alerte = id,
        type = type,
        test = test,
        declencheeLe = declencheeLe,
        position = point?.versProtocole(),
        batterie = batterie,
        temoinCode = temoinCode,
        arretDemande = arretDemandeLe != null,
        finProgrammeeLe = finProgrammeeLe ?: 0,
        sansRepli = sansRepli,
    )
}

/**
 * Une alerte reçue d'un autre membre.
 *
 * @param recueLe heure d'arrivée sur ce téléphone.
 * @param sonne la sonnerie a été lancée (réception active) ; faux si l'utilisateur a coupé la
 *   réception des S.O.S (EF-NTF-07) : l'alerte n'est alors qu'une notification.
 * @param adresse adresse approximative de [derniere], trouvée sur ce téléphone.
 * @param temoinCode témoin du code d'annulation de l'émetteur ; nul s'il n'en a pas créé.
 * @param arretDemandeLe l'émetteur a touché « Arrêter » : son écran est fermé, l'alerte continue.
 * @param finProgrammeeLe fin programmée par la phrase de sauvegarde de l'émetteur.
 * @param maintenueLe j'ai refusé cette fin programmée.
 * @param closeLe je l'ai close avec le code (ou ma confirmation) ; la clôture est renvoyée tant que
 *   l'émetteur continue d'envoyer sa position.
 * @param sansRepli l'émetteur a choisi qu'elle ne s'éteigne jamais seule : pas de fin au bout de 72 h ici non plus.
 */
@Serializable
data class AlerteRecueSos(
    val id: String,
    val auteur: String,
    val test: Boolean,
    val declencheeLe: Long,
    val recueLe: Long,
    val sonne: Boolean,
    val vueLe: Long? = null,
    val termineeLe: Long? = null,
    val derniere: PointSos? = null,
    val batterie: Int? = null,
    val adresse: String? = null,
    val temoinCode: String? = null,
    val arretDemandeLe: Long? = null,
    val finProgrammeeLe: Long? = null,
    val maintenueLe: Long? = null,
    val closeLe: Long? = null,
    val sansRepli: Boolean = false,
) {
    /** Terminée par l'émetteur, close ici, ou sans nouvelles au-delà de la durée maximale. */
    fun terminee(maintenant: Long): Boolean =
        termineeLe != null || closeLe != null ||
            (!sansRepli && maintenant - declencheeLe > DureesSos.DUREE_MAX_MS + DureesSos.INTERVALLE_CRITIQUE_MS)

    /** La fin programmée par la phrase, si je ne l'ai pas refusée. */
    val finProgrammeeActive: Long? get() = finProgrammeeLe?.takeIf { maintenueLe == null }
}

/** Volume et modes du téléphone avant la sonnerie, à rétablir à l'arrêt, même après un plantage. */
@Serializable
data class SonAvant(val volumeAlarme: Int, val modeSonnerie: Int, val filtreNePasDeranger: Int)

/**
 * Réglages S.O.S de ce téléphone.
 *
 * @param numeroPartenaire numéro de l'autre membre, pour « Appeler » et le SMS de secours, relu
 *   dans la fiche du contact [contactCle] ; il reste sur ce téléphone.
 * @param contactCle clé (`LOOKUP_KEY`) du contact du partenaire choisi dans le carnet du téléphone.
 * @param contactNom nom de ce contact, pour l'afficher dans les réglages.
 * @param receptionActive faux seulement après confirmation explicite (EF-NTF-07).
 * @param temoinCode témoin du code d'annulation de mes alertes (cahier 6.8) ; le code lui-même
 *   n'est jamais gardé.
 * @param sansRepli mes alertes ne s'éteignent jamais seules au bout de 72 h (choix de Yassine du 30/11/2026).
 */
@Serializable
data class ReglagesSos(
    val numeroPartenaire: String = "",
    val contactCle: String? = null,
    val contactNom: String? = null,
    val receptionActive: Boolean = true,
    val temoinCode: String? = null,
    val sansRepli: Boolean = false,
)

@Serializable
data class EtatSos(
    val emise: AlerteEmise? = null,
    val recues: List<AlerteRecueSos> = emptyList(),
    val reglages: ReglagesSos = ReglagesSos(),
    val sonAvant: SonAvant? = null,
) {
    fun recue(id: String): AlerteRecueSos? = recues.firstOrNull { it.id == id }

    /** L'alerte reçue à montrer en premier : la plus récente encore en cours, sinon la plus récente. */
    fun recueAffichee(maintenant: Long): AlerteRecueSos? =
        recues.filterNot { it.terminee(maintenant) }.maxByOrNull { it.declencheeLe } ?: recues.maxByOrNull { it.declencheeLe }

    /** Une alerte émise est en cours, montrée ou cachée par « Arrêter ». */
    val emissionEnCours: Boolean get() = emise?.enCours == true

    /**
     * Une alerte émise est en cours et montrée. C'est la seule chose que l'interface regarde : une
     * alerte cachée par « Arrêter » ne doit se trahir nulle part (accueil, réglages).
     */
    val emissionVisible: Boolean get() = emise?.visible == true
}

/** Ce que le téléphone doit faire après un changement d'état. */
sealed interface EffetSos {
    /** Lancer la sonnerie et l'écran plein écran de l'alerte [id]. */
    data class Sonner(val id: String) : EffetSos

    /** Réception coupée (EF-NTF-07) : notification visible, sans sonnerie. */
    data class NotifierSansSon(val id: String) : EffetSos

    /** Couper la sonnerie de l'alerte [id] (« J'ai vu » ou fin de l'alerte). */
    data class CouperSon(val id: String) : EffetSos

    /** Envoyer à [auteur] le message [type] sur son alerte [id] (accusés EF-SOS-07, clôture, refus). */
    data class Accuser(val id: String, val auteur: String, val type: ContenuClair.TypeSos, val test: Boolean, val declencheeLe: Long) : EffetSos

    /** Chercher l'adresse approximative de la position de l'alerte reçue [id]. */
    data class ChercherAdresse(val id: String) : EffetSos

    /** L'alerte reçue [id] a changé (arrêt demandé, fin programmée, refus) : notification à jour, sans son. */
    data class Informer(val id: String) : EffetSos

    /** Côté émetteur : l'alerte est finie, son service s'arrête et la fin part aux autres membres. */
    data class FinirEmission(val raison: RaisonFin) : EffetSos
}

/** Les règles du S.O.S : chaque fonction rend le nouvel état et les effets à produire. */
object ReglesSos {

    /** Un témoin plus long n'est pas un témoin Cocooning : ignoré. */
    private const val TEMOIN_MAX = 200

    /**
     * Déclenchement sur ce téléphone (EF-SOS-02, à la fin du compte à rebours). Le témoin du code
     * d'annulation est figé dans l'alerte : le changer ensuite ne change pas celui de l'alerte en cours.
     */
    fun declencher(etat: EtatSos, id: String, test: Boolean, maintenant: Long, batterie: Int?): EtatSos {
        if (etat.emissionEnCours) return etat
        val temoin = etat.reglages.temoinCode.takeUnless { test }
        val emise = AlerteEmise(
            id = id, test = test, declencheeLe = maintenant, batterie = batterie, temoinCode = temoin,
            sansRepli = etat.reglages.sansRepli && !test,
        )
        return etat.copy(emise = emise)
    }

    /** Le S.O.S de l'accueil déclenché de nouveau pendant une alerte cachée : elle redevient visible. */
    fun reafficher(etat: EtatSos): EtatSos {
        val emise = etat.emise?.takeIf { it.enCours && it.arretDemandeLe != null } ?: return etat
        return etat.copy(emise = emise.copy(arretDemandeLe = null))
    }

    /**
     * « Arrêter » chez l'émetteur (cahier 6.8). Une alerte d'essai s'arrête vraiment ; une vraie
     * alerte est seulement cachée : l'écran se ferme et la position continue de partir.
     */
    fun arretDemande(etat: EtatSos, maintenant: Long): EtatSos {
        val emise = etat.emise?.takeIf { it.enCours } ?: return etat
        if (emise.test) return arreter(etat, maintenant, RaisonFin.Essai)
        return etat.copy(emise = emise.copy(arretDemandeLe = emise.arretDemandeLe ?: maintenant))
    }

    /**
     * Phrase de sauvegarde vérifiée chez l'émetteur (cahier 6.8) : l'alerte en cours finira dans
     * [DureesSos.DELAI_PHRASE_MS], sauf refus du partenaire. Sans effet si le partenaire a déjà
     * refusé une fois pour cette alerte, ou si une fin est déjà programmée.
     */
    fun finParPhrase(etat: EtatSos, maintenant: Long): EtatSos {
        val emise = etat.emise?.takeIf { it.enCours } ?: return etat
        if (emise.test) return arreter(etat, maintenant, RaisonFin.Essai)
        if (emise.phraseRefusee || emise.finProgrammeeLe != null) return etat
        return etat.copy(emise = emise.copy(finProgrammeeLe = maintenant + DureesSos.DELAI_PHRASE_MS))
    }

    /** Une position de plus pour l'alerte émise : seule la plus récente est gardée. */
    fun nouvellePosition(etat: EtatSos, point: PointSos, batterie: Int?): EtatSos {
        val emise = etat.emise?.takeIf { it.enCours } ?: return etat
        val garde = emise.derniere?.takeIf { it.mesureeLe > point.mesureeLe } ?: point
        return etat.copy(emise = emise.copy(derniere = garde, batterie = batterie ?: emise.batterie))
    }

    fun envoiReussi(etat: EtatSos, id: String, maintenant: Long): EtatSos {
        val emise = etat.emise?.takeIf { it.id == id } ?: return etat
        return etat.copy(emise = emise.copy(envoyeeLe = emise.envoyeeLe ?: maintenant, echecEnvoi = false))
    }

    fun envoiEchoue(etat: EtatSos, id: String): EtatSos {
        val emise = etat.emise?.takeIf { it.id == id } ?: return etat
        return etat.copy(emise = emise.copy(echecEnvoi = true))
    }

    /** Fin réelle de l'alerte émise, pour [raison]. */
    fun arreter(etat: EtatSos, maintenant: Long, raison: RaisonFin): EtatSos {
        val emise = etat.emise?.takeIf { it.enCours } ?: return etat
        return etat.copy(emise = emise.copy(finLe = maintenant, raisonFin = raison))
    }

    /** « J'ai vu » sur l'alerte reçue [id] : la sonnerie se coupe, l'alerte reste affichée. */
    fun jaiVu(etat: EtatSos, id: String, maintenant: Long): Pair<EtatSos, List<EffetSos>> {
        val alerte = etat.recue(id) ?: return etat to emptyList()
        if (alerte.vueLe != null) return etat to listOf(EffetSos.CouperSon(id))
        val vue = alerte.copy(vueLe = maintenant)
        return etat.remplacer(vue) to listOf(
            EffetSos.CouperSon(id),
            EffetSos.Accuser(id, alerte.auteur, ContenuClair.TypeSos.Vue, alerte.test, alerte.declencheeLe),
        )
    }

    /**
     * Le code d'annulation a été vérifié sur ce téléphone (ou, sans code, ma confirmation) : je
     * clos l'alerte reçue [id]. La sonnerie se coupe et la clôture part à l'émetteur.
     */
    fun clore(etat: EtatSos, id: String, maintenant: Long): Pair<EtatSos, List<EffetSos>> {
        val alerte = etat.recue(id) ?: return etat to emptyList()
        if (alerte.termineeLe != null || alerte.closeLe != null) return etat to emptyList()
        return etat.remplacer(alerte.copy(closeLe = maintenant)) to listOf(
            EffetSos.CouperSon(id),
            EffetSos.Accuser(id, alerte.auteur, ContenuClair.TypeSos.Close, alerte.test, alerte.declencheeLe),
        )
    }

    /** Je refuse la fin programmée par la phrase de l'émetteur : l'alerte continue. */
    fun maintenir(etat: EtatSos, id: String, maintenant: Long): Pair<EtatSos, List<EffetSos>> {
        val alerte = etat.recue(id) ?: return etat to emptyList()
        if (alerte.finProgrammeeLe == null || alerte.maintenueLe != null || alerte.terminee(maintenant)) return etat to emptyList()
        return etat.remplacer(alerte.copy(maintenueLe = maintenant)) to listOf(
            EffetSos.CouperSon(id),
            EffetSos.Accuser(id, alerte.auteur, ContenuClair.TypeSos.Maintenue, alerte.test, alerte.declencheeLe),
        )
    }

    /** L'écran de l'alerte reçue terminée est fermé : elle disparaît. */
    fun fermer(etat: EtatSos, id: String): EtatSos = etat.copy(recues = etat.recues.filterNot { it.id == id })

    fun adresseTrouvee(etat: EtatSos, id: String, point: PointSos, adresse: String?): EtatSos {
        val alerte = etat.recue(id) ?: return etat
        // L'adresse n'est gardée que si la position n'a pas changé entre-temps.
        if (alerte.derniere != point) return etat
        return etat.remplacer(alerte.copy(adresse = adresse))
    }

    /**
     * Un message S.O.S reçu de [auteur]. Un début, une position ou une fin d'une alerte de
     * l'autre membre ; ou un accusé, une clôture ou un refus sur l'alerte que j'ai émise.
     */
    fun recevoir(etat: EtatSos, auteur: String, sos: ContenuClair.Sos, maintenant: Long): Pair<EtatSos, List<EffetSos>> {
        val nettoye = etat.copy(recues = etat.recues.filter { maintenant - (it.termineeLe ?: it.closeLe ?: it.declencheeLe) < DureesSos.CONSERVATION_MS })
        return when (sos.type) {
            ContenuClair.TypeSos.Recue, ContenuClair.TypeSos.Vue -> accuseRecu(nettoye, sos, maintenant) to emptyList()
            ContenuClair.TypeSos.Close -> closeRecue(nettoye, sos, maintenant)
            ContenuClair.TypeSos.Maintenue -> maintenueRecue(nettoye, sos) to emptyList()
            ContenuClair.TypeSos.Fin -> finRecue(nettoye, sos, maintenant)
            ContenuClair.TypeSos.Debut, ContenuClair.TypeSos.Position -> alerteRecue(nettoye, auteur, sos, maintenant)
        }
    }

    private fun accuseRecu(etat: EtatSos, sos: ContenuClair.Sos, maintenant: Long): EtatSos {
        val emise = etat.emise?.takeIf { it.id == sos.alerte } ?: return etat
        val recue = emise.recueLe ?: maintenant
        val vue = if (sos.type == ContenuClair.TypeSos.Vue) emise.vueLe ?: maintenant else emise.vueLe
        return etat.copy(emise = emise.copy(recueLe = recue, vueLe = vue))
    }

    /** Le partenaire a clos mon alerte avec le code d'annulation : elle finit vraiment. */
    private fun closeRecue(etat: EtatSos, sos: ContenuClair.Sos, maintenant: Long): Pair<EtatSos, List<EffetSos>> {
        if (etat.emise?.takeIf { it.id == sos.alerte && it.enCours } == null) return etat to emptyList()
        return arreter(etat, maintenant, RaisonFin.Partenaire) to listOf(EffetSos.FinirEmission(RaisonFin.Partenaire))
    }

    /** Le partenaire refuse la fin par la phrase : elle est annulée, et la phrase ne sert plus pour cette alerte. */
    private fun maintenueRecue(etat: EtatSos, sos: ContenuClair.Sos): EtatSos {
        val emise = etat.emise?.takeIf { it.id == sos.alerte && it.enCours } ?: return etat
        return etat.copy(emise = emise.copy(finProgrammeeLe = null, phraseRefusee = true))
    }

    private fun finRecue(etat: EtatSos, sos: ContenuClair.Sos, maintenant: Long): Pair<EtatSos, List<EffetSos>> {
        val alerte = etat.recue(sos.alerte) ?: return etat to emptyList()
        if (alerte.termineeLe != null) return etat to emptyList()
        return etat.remplacer(alerte.copy(termineeLe = maintenant)) to listOf(EffetSos.CouperSon(alerte.id))
    }

    private fun alerteRecue(etat: EtatSos, auteur: String, sos: ContenuClair.Sos, maintenant: Long): Pair<EtatSos, List<EffetSos>> {
        val point = sos.position?.let(PointSos::depuis)
        val temoin = sos.temoinCode?.takeIf { it.length <= TEMOIN_MAX }
        val finProgrammee = sos.finProgrammeeLe.takeIf { it > 0 }
        val existante = etat.recue(sos.alerte)
        if (existante != null) return alerteMiseAJour(etat, existante, auteur, sos, point, temoin, finProgrammee, maintenant)
        // Heure de déclenchement absente (ancienne version) : l'heure d'arrivée en tient lieu.
        val declenchee = sos.declencheeLe.takeIf { it > 0 }?.coerceAtMost(maintenant) ?: maintenant
        // Rattrapée après la fin de toute alerte possible : rien ne sonne, rien ne s'affiche.
        if (maintenant - declenchee > DureesSos.RETARD_MAX_MS) return etat to emptyList()
        val sonne = etat.reglages.receptionActive
        val nouvelle = AlerteRecueSos(
            id = sos.alerte,
            auteur = auteur,
            test = sos.test,
            declencheeLe = declenchee,
            recueLe = maintenant,
            sonne = sonne,
            derniere = point,
            batterie = sos.batterie,
            temoinCode = temoin,
            arretDemandeLe = if (sos.arretDemande) maintenant else null,
            finProgrammeeLe = finProgrammee,
            sansRepli = sos.sansRepli,
        )
        val effets = buildList {
            add(if (sonne) EffetSos.Sonner(nouvelle.id) else EffetSos.NotifierSansSon(nouvelle.id))
            add(EffetSos.Accuser(nouvelle.id, auteur, ContenuClair.TypeSos.Recue, nouvelle.test, declenchee))
            if (point != null) add(EffetSos.ChercherAdresse(nouvelle.id))
        }
        return etat.copy(recues = etat.recues + nouvelle) to effets
    }

    private fun alerteMiseAJour(
        etat: EtatSos,
        existante: AlerteRecueSos,
        auteur: String,
        sos: ContenuClair.Sos,
        point: PointSos?,
        temoin: String?,
        finProgrammee: Long?,
        maintenant: Long,
    ): Pair<EtatSos, List<EffetSos>> {
        if (existante.auteur != auteur) return etat to emptyList()
        // Close ici, mais l'émetteur envoie encore : il n'a pas eu la clôture, elle repart.
        if (existante.closeLe != null) {
            return etat to listOf(EffetSos.Accuser(existante.id, auteur, ContenuClair.TypeSos.Close, existante.test, existante.declencheeLe))
        }
        if (existante.termineeLe != null) return etat to emptyList()
        val plusRecente = point != null && (existante.derniere == null || point.mesureeLe > existante.derniere.mesureeLe)
        val arret = if (sos.arretDemande) existante.arretDemandeLe ?: maintenant else null
        val refusee = existante.maintenueLe != null
        val nouvelleFin = !refusee && finProgrammee != null && existante.finProgrammeeLe == null
        val resonne = nouvelleFin && existante.sonne
        val misAJour = existante.copy(
            derniere = if (plusRecente) point else existante.derniere,
            adresse = if (plusRecente) null else existante.adresse,
            batterie = sos.batterie ?: existante.batterie,
            // Le témoin du début fait foi ; un message qui l'a manqué le complète seulement.
            temoinCode = existante.temoinCode ?: temoin,
            arretDemandeLe = arret,
            finProgrammeeLe = if (refusee) existante.finProgrammeeLe else finProgrammee,
            // Fin programmée par la phrase : l'alerte se remet à sonner, pour que je puisse la refuser à temps.
            vueLe = if (resonne) null else existante.vueLe,
            sansRepli = existante.sansRepli || sos.sansRepli,
        )
        val effets = buildList {
            if (plusRecente) add(EffetSos.ChercherAdresse(existante.id))
            if (resonne) {
                add(EffetSos.Sonner(existante.id))
            } else if (nouvelleFin || (arret != null) != (existante.arretDemandeLe != null)) {
                add(EffetSos.Informer(existante.id))
            }
            // L'émetteur annonce encore la fin programmée que j'ai refusée : le refus repart.
            if (refusee && finProgrammee != null) {
                add(EffetSos.Accuser(existante.id, auteur, ContenuClair.TypeSos.Maintenue, existante.test, existante.declencheeLe))
            }
        }
        return (if (misAJour == existante) etat else etat.remplacer(misAJour)) to effets
    }

    private fun EtatSos.remplacer(alerte: AlerteRecueSos) = copy(recues = recues.map { if (it.id == alerte.id) alerte else it })
}
