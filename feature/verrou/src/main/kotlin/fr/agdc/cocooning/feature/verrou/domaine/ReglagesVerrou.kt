package fr.agdc.cocooning.feature.verrou.domaine

import fr.agdc.cocooning.core.securite.sauvegarde.CodeAnnulation
import kotlinx.serialization.Serializable

/**
 * Réglages et état durable du verrou de l'appli (EF-CPT-01 et 07), rangés dans les préférences
 * chiffrées. Ils suivent donc la sauvegarde EF-CPT-08 : sur un nouveau téléphone, le même code
 * ouvre l'appli ; l'empreinte, liée au Keystore de l'ancien, est à réactiver.
 *
 * @param temoinCode témoin Argon2id du code ([fr.agdc.cocooning.core.securite.sauvegarde.TemoinSecret]) ;
 * nul tant que le verrou n'a jamais été activé. Le code n'est gardé nulle part en clair.
 * @param delaiSecondes inactivité avant le verrou, une valeur de [RegleVerrou.DELAIS].
 * @param biometrie l'empreinte ouvre l'appli ; le code reste toujours possible.
 * @param echecs erreurs de code (ou de phrase) depuis la dernière ouverture réussie.
 * @param dernierEchec heure murale de la dernière erreur, en millisecondes.
 * @param quitteLe horloge monotone (`elapsedRealtime`) au dernier départ de l'écran principal ;
 * -1 si inconnue. Sert au démarrage : Android ferme souvent l'appli en arrière-plan (ColorOS),
 * et la rouvrir ne doit pas exiger le code si le délai n'est pas écoulé.
 * @param demarrage numéro de démarrage du téléphone (`Settings.Global.BOOT_COUNT`) à ce départ.
 */
@Serializable
data class ReglagesVerrou(
    val temoinCode: String? = null,
    val delaiSecondes: Int = RegleVerrou.DELAI_PAR_DEFAUT,
    val biometrie: Boolean = false,
    val echecs: Int = 0,
    val dernierEchec: Long = 0,
    val quitteLe: Long = -1,
    val demarrage: Int = -1,
) {
    /** Le verrou est actif dès qu'un code existe : pas de verrou sans repli. */
    val actif: Boolean get() = temoinCode != null
}

/** Réponse à un code ou à une phrase saisis sur l'écran du verrou. */
sealed interface ResultatSaisie {
    data object Bon : ResultatSaisie

    /** @param essaisLibres erreurs encore possibles avant la première attente. */
    data class Faux(val essaisLibres: Int) : ResultatSaisie

    /** Trop d'erreurs : nouvel essai possible dans [millisecondes]. */
    data class Attendre(val millisecondes: Long) : ResultatSaisie
}

/** Pourquoi un nouveau code est refusé. */
enum class RefusCode { Longueur, PasQueDesChiffres, TropSimple, PareilQueSos, Differents }

/** Règles pures du verrou, testées sans Android. */
object RegleVerrou {
    /** 5 min, la valeur du cahier (EF-CPT-07). */
    const val DELAI_PAR_DEFAUT = 300

    /** Pas de verrou par inactivité : seulement après un redémarrage du téléphone. */
    const val AU_REDEMARRAGE = 0

    /**
     * Délais proposés. Pas de « immédiat » : choisir une photo ou un contact passe par une autre
     * appli, et l'utilisateur retomberait sur le verrou à chaque fois.
     */
    val DELAIS = listOf(30, 60, 300, 900, 1800, 3600, AU_REDEMARRAGE)

    /** Longueur du code de l'appli (choix de Yassine du 30/11/2026 : 4 à 12 chiffres). */
    const val CODE_MIN = 4
    const val CODE_MAX = 12

    /**
     * Pourquoi [code] est refusé, ou nul. Mêmes règles que le code d'annulation du S.O.S à partir de
     * 6 chiffres ; en dessous, seulement les chiffres tous pareils et les suites (1111, 1234, 4321).
     */
    fun refusCode(code: String): RefusCode? {
        if (code.any { !it.isDigit() }) return RefusCode.PasQueDesChiffres
        if (code.length !in CODE_MIN..CODE_MAX) return RefusCode.Longueur
        if (code.length >= 6) return if (CodeAnnulation.refus(code) == null) null else RefusCode.TropSimple
        if (code.toSet().size == 1) return RefusCode.TropSimple
        val ecarts = code.zipWithNext { a, b -> b - a }.toSet()
        if (ecarts == setOf(1) || ecarts == setOf(-1)) return RefusCode.TropSimple
        return null
    }

    /**
     * L'appli démarre-t-elle verrouillée ? Oui après un redémarrage du téléphone ou sans trace du
     * dernier départ ; sinon seulement si le délai est écoulé depuis ce départ.
     */
    fun verrouAuDemarrage(reglages: ReglagesVerrou, maintenant: Long, demarrage: Int): Boolean {
        if (!reglages.actif) return false
        if (reglages.quitteLe < 0 || demarrage < 0 || reglages.demarrage != demarrage) return true
        val ecoule = maintenant - reglages.quitteLe
        if (ecoule < 0) return true
        if (reglages.delaiSecondes == AU_REDEMARRAGE) return false
        return ecoule >= reglages.delaiSecondes * 1_000L
    }

    /** Erreurs permises avant la première attente. */
    const val ESSAIS_LIBRES = 5

    /**
     * Doit-on verrouiller ? [derniereActivite] et [maintenant] viennent d'une horloge monotone
     * (`SystemClock.elapsedRealtime`) : changer l'heure du téléphone n'y fait rien.
     */
    fun doitVerrouiller(reglages: ReglagesVerrou, derniereActivite: Long, maintenant: Long): Boolean =
        reglages.actif && reglages.delaiSecondes != AU_REDEMARRAGE &&
            maintenant - derniereActivite >= reglages.delaiSecondes * 1_000L

    /** Attente imposée après [echecs] erreurs : rien, puis 30 s, 1 min, 5 min, puis 15 min. */
    fun attenteApres(echecs: Int): Long = when {
        echecs <= ESSAIS_LIBRES -> 0
        echecs == ESSAIS_LIBRES + 1 -> 30_000
        echecs == ESSAIS_LIBRES + 2 -> 60_000
        echecs == ESSAIS_LIBRES + 3 -> 300_000
        else -> 900_000
    }

    /**
     * Temps à attendre avant le prochain essai, en millisecondes (0 si permis). Une heure murale
     * qui recule sous [ReglagesVerrou.dernierEchec] (téléphone remis à l'heure, ou triche) compte
     * comme une erreur à l'instant : l'attente entière repart.
     */
    fun attenteRestante(reglages: ReglagesVerrou, maintenant: Long): Long {
        val attente = attenteApres(reglages.echecs)
        if (attente == 0L) return 0
        val depuis = maintenant - reglages.dernierEchec
        if (depuis < 0) return attente
        return (attente - depuis).coerceAtLeast(0)
    }

    /** L'état après une erreur à [maintenant]. */
    fun apresEchec(reglages: ReglagesVerrou, maintenant: Long): ReglagesVerrou =
        reglages.copy(echecs = reglages.echecs + 1, dernierEchec = maintenant)

    /** Réponse à montrer après une erreur enregistrée. */
    fun reponseEchec(apres: ReglagesVerrou): ResultatSaisie {
        val attente = attenteApres(apres.echecs)
        return if (attente > 0) ResultatSaisie.Attendre(attente) else ResultatSaisie.Faux(ESSAIS_LIBRES - apres.echecs)
    }
}
