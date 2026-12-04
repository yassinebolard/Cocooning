package fr.agdc.cocooning.core.securite.sauvegarde

import androidx.datastore.preferences.core.stringPreferencesKey
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * Témoin d'un secret : de quoi vérifier qu'un secret saisi est le bon, sans pouvoir le relire.
 * Argon2id sur le secret normalisé ([PhraseRecuperation.normaliser]) avec un sel aléatoire, au
 * même coût que la sauvegarde ([ParametresArgon2.PAR_DEFAUT]).
 *
 * Trois usages :
 * - la phrase de sauvegarde, retenue à chaque export. Le témoin n'apprend rien de plus qu'un
 *   fichier de sauvegarde, qui est déjà un témoin de la même phrase au même coût, et il reste dans
 *   les préférences chiffrées du téléphone : la phrase n'est pas affaiblie ;
 * - le code d'annulation des alertes, envoyé chiffré au partenaire dans chaque alerte : son
 *   téléphone vérifie le code saisi sans le connaître (S.O.S, cahier 6.8) ;
 * - le code du verrou de l'appli (EF-CPT-07), à un coût plus léger ([ParametresArgon2.CODE_VERROU]) :
 *   il se tape à chaque ouverture, et le nombre d'essais est limité.
 *
 * Format texte : `a2id$1$mémoire$passes$parallélisme$sel$empreinte` (sel et empreinte en Base64).
 * Le préfixe distingue chaque usage (séparation des domaines) : un témoin de code ne vérifie
 * jamais une phrase, et inversement.
 */
object TemoinSecret {

    /** Témoin de la dernière phrase de sauvegarde exportée, dans les préférences chiffrées. */
    val CLE_TEMOIN_PHRASE = stringPreferencesKey("sauvegarde_temoin_phrase")

    enum class Usage(internal val prefixe: String) {
        PhraseSauvegarde("cocooning/phrase-sauvegarde/"),
        CodeAnnulationSos("cocooning/code-annulation-sos/"),
        CodeVerrou("cocooning/code-verrou/"),
    }

    private const val ENTETE = "a2id"
    private const val VERSION = "1"
    private const val TAILLE_SEL = 16
    private const val TAILLE_EMPREINTE = 32

    fun creer(
        secret: CharSequence,
        usage: Usage,
        parametres: ParametresArgon2 = ParametresArgon2.PAR_DEFAUT,
        aleatoire: SecureRandom = SecureRandom(),
    ): String {
        val sel = ByteArray(TAILLE_SEL).also(aleatoire::nextBytes)
        val empreinte = empreinte(secret, usage, sel, parametres)
        val b64 = Base64.getEncoder().withoutPadding()
        return listOf(
            ENTETE, VERSION, parametres.memoireKio, parametres.iterations, parametres.parallelisme,
            b64.encodeToString(sel), b64.encodeToString(empreinte),
        ).joinToString("$")
    }

    /**
     * Vrai si [secret] est celui du [temoin]. Un témoin mal formé, ou dont le coût sort des bornes
     * (il peut venir d'un autre téléphone), rend faux sans calcul.
     */
    fun verifier(secret: CharSequence, temoin: String, usage: Usage): Boolean {
        val lu = lire(temoin) ?: return false
        val calculee = empreinte(secret, usage, lu.sel, lu.parametres)
        return MessageDigest.isEqual(calculee, lu.empreinte)
    }

    /** Vrai si [temoin] est lisible et dans les bornes : sert à rejeter un message piégé. */
    fun valide(temoin: String): Boolean = lire(temoin) != null

    private class Lu(val parametres: ParametresArgon2, val sel: ByteArray, val empreinte: ByteArray)

    private fun lire(temoin: String): Lu? {
        if (temoin.length > 200) return null
        val morceaux = temoin.split('$')
        if (morceaux.size != 7 || morceaux[0] != ENTETE || morceaux[1] != VERSION) return null
        val p = ParametresArgon2(
            memoireKio = morceaux[2].toIntOrNull() ?: return null,
            iterations = morceaux[3].toIntOrNull() ?: return null,
            parallelisme = morceaux[4].toIntOrNull() ?: return null,
        )
        val valides = p.parallelisme in 1..ParametresArgon2.PARALLELISME_MAX &&
            p.memoireKio in 8 * p.parallelisme..ParametresArgon2.MEMOIRE_MAX_KIO &&
            p.iterations in 1..ParametresArgon2.ITERATIONS_MAX
        if (!valides) return null
        val b64 = Base64.getDecoder()
        val sel = runCatching { b64.decode(morceaux[5]) }.getOrNull() ?: return null
        val empreinte = runCatching { b64.decode(morceaux[6]) }.getOrNull() ?: return null
        if (sel.size != TAILLE_SEL || empreinte.size != TAILLE_EMPREINTE) return null
        return Lu(p, sel, empreinte)
    }

    private fun empreinte(secret: CharSequence, usage: Usage, sel: ByteArray, p: ParametresArgon2): ByteArray =
        SauvegardeChiffree.deriver(usage.prefixe + PhraseRecuperation.normaliser(secret), sel, p)
}

/**
 * Code d'annulation des alertes S.O.S (cahier 6.8) : de 6 à 12 chiffres, ni répétés ni à la
 * suite. Il se tape sur le pavé numérique du téléphone du partenaire, souvent dans l'urgence.
 */
object CodeAnnulation {
    const val LONGUEUR_MIN = 6
    const val LONGUEUR_MAX = 12

    enum class Refus { Longueur, PasQueDesChiffres, TropSimple }

    /** Nul si [code] est acceptable, sinon la raison du refus. */
    fun refus(code: String): Refus? {
        if (code.any { !it.isDigit() }) return Refus.PasQueDesChiffres
        if (code.length !in LONGUEUR_MIN..LONGUEUR_MAX) return Refus.Longueur
        if (code.toSet().size <= 2) return Refus.TropSimple
        val ecarts = code.zipWithNext { a, b -> b - a }.toSet()
        if (ecarts == setOf(1) || ecarts == setOf(-1)) return Refus.TropSimple
        // Une date de naissance (JJMMAAAA, AAAAMMJJ) se devine : refusée sous 8 chiffres utiles.
        if (code.length == 8 && (pareilQuUneDate(code) || pareilQuUneDate(code.substring(6) + code.substring(4, 6) + code.substring(0, 4)))) {
            return Refus.TropSimple
        }
        return null
    }

    private fun pareilQuUneDate(jjmmaaaa: String): Boolean {
        val jour = jjmmaaaa.substring(0, 2).toInt()
        val mois = jjmmaaaa.substring(2, 4).toInt()
        val annee = jjmmaaaa.substring(4).toInt()
        return jour in 1..31 && mois in 1..12 && annee in 1900..2099
    }
}
