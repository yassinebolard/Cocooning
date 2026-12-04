package fr.agdc.cocooning.feature.verrou

import android.os.SystemClock
import fr.agdc.cocooning.core.securite.sauvegarde.ParametresArgon2
import fr.agdc.cocooning.core.securite.sauvegarde.TemoinSecret
import fr.agdc.cocooning.feature.verrou.domaine.RefusCode
import fr.agdc.cocooning.feature.verrou.domaine.ReglagesVerrou
import fr.agdc.cocooning.feature.verrou.domaine.RegleVerrou
import fr.agdc.cocooning.feature.verrou.domaine.ResultatSaisie
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Ce que l'écran principal doit montrer.
 *
 * @param charge les réglages ont été lus : avant, rien n'est affiché (ni l'appli, ni le verrou).
 */
data class EtatVerrou(
    val charge: Boolean = false,
    val reglages: ReglagesVerrou = ReglagesVerrou(),
    val verrouille: Boolean = false,
)

/**
 * Le verrou de l'appli (EF-CPT-01 et 07), une instance par processus (dans le conteneur).
 *
 * Il ne couvre que l'écran principal (MainActivity). Ce qui touche au S.O.S n'y passe jamais :
 * l'alerte reçue, l'alerte envoyée et leurs notifications ont leurs propres activités, et l'écran
 * du verrou garde le bouton S.O.S.
 *
 * L'appli démarre verrouillée si un code existe ; ensuite elle se verrouille quand
 * [RegleVerrou.doitVerrouiller] le dit, que l'appli soit au premier plan sans un geste ou en
 * arrière-plan. Le temps vient d'une horloge monotone, les attentes après erreurs de l'heure
 * murale (elles doivent survivre à un redémarrage).
 *
 * @param estCodeAnnulation vrai si le code est celui d'annulation du S.O.S, qui doit rester secret :
 * le code du verrou se tape devant d'autres personnes.
 */
class Verrou(
    private val magasin: MagasinVerrou,
    private val cle: CleBiometrie,
    private val portee: CoroutineScope,
    private val numeroDemarrage: () -> Int = { -1 },
    private val estCodeAnnulation: suspend (String) -> Boolean = { false },
    private val monotone: () -> Long = SystemClock::elapsedRealtime,
    private val murale: () -> Long = System::currentTimeMillis,
    private val calcul: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.Default,
) {
    private val _etat = MutableStateFlow(EtatVerrou())
    val etat: StateFlow<EtatVerrou> = _etat.asStateFlow()

    @Volatile
    private var derniereActivite = monotone()

    /** Phrase de sauvegarde juste vérifiée : seul cas où un nouveau code ouvre l'appli sans l'ancien. */
    @Volatile
    private var phraseVerifiee = false

    private val saisies = Mutex()

    init {
        portee.launch {
            magasin.reglages.collect { reglages ->
                _etat.update { avant ->
                    // Premier chargement : l'appli démarre verrouillée si un code existe. Ensuite, un
                    // verrou retiré dans les réglages ouvre, un verrou ajouté ne ferme pas l'écran en cours.
                    val verrouille = if (!avant.charge) {
                        RegleVerrou.verrouAuDemarrage(reglages, monotone(), numeroDemarrage())
                    } else {
                        avant.verrouille && reglages.actif
                    }
                    EtatVerrou(charge = true, reglages = reglages, verrouille = verrouille)
                }
            }
        }
    }

    /** Un geste de l'utilisateur dans l'écran principal. */
    fun interaction() {
        derniereActivite = monotone()
    }

    /** L'écran principal passe en arrière-plan : l'inactivité compte à partir de maintenant. */
    fun quitte() {
        derniereActivite = monotone()
        // Gardé pour le prochain démarrage, si Android ferme l'appli entre-temps. Pas pendant le
        // verrou : sans trace fraîche, l'appli rouverte reste verrouillée.
        val etat = _etat.value
        if (etat.verrouille || !etat.reglages.actif) return
        val quitteLe = derniereActivite
        val demarrage = numeroDemarrage()
        portee.launch { magasin.modifier { it.copy(quitteLe = quitteLe, demarrage = demarrage) } }
    }

    /** Retour au premier plan, et vérification régulière tant qu'il y reste. */
    fun verifier() {
        val etat = _etat.value
        if (!etat.charge || etat.verrouille) return
        if (RegleVerrou.doitVerrouiller(etat.reglages, derniereActivite, monotone())) {
            _etat.update { it.copy(verrouille = true) }
        }
    }

    /**
     * Vrai si l'appli demanderait son code maintenant : déjà verrouillée, ou délai d'inactivité
     * écoulé depuis le départ de l'écran principal (en arrière-plan, [etat] ne passe à verrouillé
     * qu'au retour). Les notifications cachent alors leur contenu. Réglages pas encore lus : faux,
     * attendre [pret] d'abord.
     */
    fun exigeraitCode(): Boolean {
        val etat = _etat.value
        if (!etat.charge || !etat.reglages.actif) return false
        return etat.verrouille || RegleVerrou.doitVerrouiller(etat.reglages, derniereActivite, monotone())
    }

    /** Attend la lecture des réglages, faite au démarrage du processus. */
    suspend fun pret() {
        _etat.first { it.charge }
    }

    /** Attente restante avant un nouvel essai, en millisecondes. */
    fun attenteRestante(): Long = RegleVerrou.attenteRestante(_etat.value.reglages, murale())

    /** Code saisi sur l'écran du verrou, ou pour confirmer un changement dans les réglages. */
    suspend fun essayerCode(code: String): ResultatSaisie = saisir { reglages ->
        val temoin = reglages.temoinCode ?: return@saisir true
        withContext(calcul) { TemoinSecret.verifier(code, temoin, TemoinSecret.Usage.CodeVerrou) }
    }.also { if (it == ResultatSaisie.Bon) ouvrir() }

    /**
     * Code oublié : la phrase de sauvegarde le remplace (choix du 30/11/2026). Mêmes limites
     * d'essais que le code. L'appli ne s'ouvre qu'avec le nouveau code ([remplacerApresPhrase]).
     */
    suspend fun essayerPhrase(phrase: String): ResultatSaisie {
        val temoin = magasin.temoinPhrase() ?: return ResultatSaisie.Faux(0)
        return saisir {
            withContext(calcul) { TemoinSecret.verifier(phrase, temoin, TemoinSecret.Usage.PhraseSauvegarde) }
        }.also { phraseVerifiee = it == ResultatSaisie.Bon }
    }

    /** Vrai si une phrase de sauvegarde a été exportée : « Code oublié » est alors proposé. */
    suspend fun phraseDisponible(): Boolean = magasin.temoinPhrase() != null

    /** Nouveau code après la phrase : l'empreinte est coupée, puisqu'on ne sait plus qui l'a mise. */
    suspend fun remplacerApresPhrase(code: String, confirmation: String): RefusCode? {
        check(phraseVerifiee) { "Phrase non vérifiée" }
        val refus = definirCode(code, confirmation) { it.copy(biometrie = false) }
        if (refus == null) {
            phraseVerifiee = false
            cle.supprimer()
            ouvrir()
        }
        return refus
    }

    /**
     * Active le verrou, ou change son code. L'appelant a déjà fait confirmer l'ancien code s'il y en
     * avait un ([essayerCode]).
     */
    suspend fun definirCode(code: String, confirmation: String, ajuster: (ReglagesVerrou) -> ReglagesVerrou = { it }): RefusCode? {
        refus(code, confirmation)?.let { return it }
        val temoin = withContext(calcul) {
            TemoinSecret.creer(code, TemoinSecret.Usage.CodeVerrou, ParametresArgon2.CODE_VERROU)
        }
        magasin.modifier { ajuster(it.copy(temoinCode = temoin, echecs = 0, dernierEchec = 0)) }
        derniereActivite = monotone()
        return null
    }

    /** Coupe le verrou : plus de code, plus d'empreinte. */
    suspend fun desactiver() {
        magasin.modifier { ReglagesVerrou(delaiSecondes = it.delaiSecondes) }
        cle.supprimer()
    }

    suspend fun changerDelai(secondes: Int) {
        require(secondes in RegleVerrou.DELAIS)
        magasin.modifier { it.copy(delaiSecondes = secondes) }
    }

    /** Prépare la clé de l'empreinte avant l'invite d'activation ; nul si le Keystore refuse. */
    fun preparerBiometrie(): javax.crypto.Cipher? = runCatching { cle.creer(); cle.chiffreur() }.getOrNull()

    /** Chiffreur pour l'invite de l'écran du verrou ; nul si l'empreinte n'est plus valable. */
    fun chiffreurBiometrie(): javax.crypto.Cipher? = cle.chiffreur()

    /** Empreinte confirmée par l'invite d'activation (le chiffreur a été prouvé). */
    suspend fun activerBiometrie() = magasin.modifier { it.copy(biometrie = true) }

    suspend fun couperBiometrie() {
        magasin.modifier { it.copy(biometrie = false) }
        cle.supprimer()
    }

    /** L'invite d'empreinte a réussi et son chiffreur a bien chiffré. */
    suspend fun ouvrirParBiometrie(chiffreur: javax.crypto.Cipher?): Boolean {
        if (!CleBiometrie.prouve(chiffreur)) return false
        saisies.withLock { magasin.modifier { it.copy(echecs = 0, dernierEchec = 0) } }
        ouvrir()
        return true
    }

    /** Une nouvelle empreinte a invalidé la clé : l'empreinte est coupée dans les réglages. */
    suspend fun biometrieInvalidee() {
        if (_etat.value.reglages.biometrie) magasin.modifier { it.copy(biometrie = false) }
    }

    private fun ouvrir() {
        derniereActivite = monotone()
        _etat.update { it.copy(verrouille = false) }
    }

    private suspend fun refus(code: String, confirmation: String): RefusCode? {
        RegleVerrou.refusCode(code)?.let { return it }
        if (code != confirmation) return RefusCode.Differents
        if (estCodeAnnulation(code)) return RefusCode.PareilQueSos
        return null
    }

    /** Une saisie à la fois, attentes respectées, erreur comptée avant le calcul (arrêt brutal compris). */
    private suspend fun saisir(verifier: suspend (ReglagesVerrou) -> Boolean): ResultatSaisie = saisies.withLock {
        val maintenant = murale()
        var reglages = magasin.reglages.first()
        if (reglages.dernierEchec > maintenant) {
            // Heure reculée : l'attente repart de maintenant au lieu de durer jusqu'à l'ancienne heure.
            magasin.modifier { it.copy(dernierEchec = maintenant) }
            reglages = reglages.copy(dernierEchec = maintenant)
        }
        val attente = RegleVerrou.attenteRestante(reglages, maintenant)
        if (attente > 0) return@withLock ResultatSaisie.Attendre(attente)
        // L'erreur est comptée d'avance : couper l'appli pendant le calcul ne donne pas d'essai gratuit.
        val apres = RegleVerrou.apresEchec(reglages, maintenant)
        magasin.modifier { apres }
        if (verifier(reglages)) {
            magasin.modifier { it.copy(echecs = 0, dernierEchec = 0) }
            ResultatSaisie.Bon
        } else {
            RegleVerrou.reponseEchec(apres)
        }
    }
}
