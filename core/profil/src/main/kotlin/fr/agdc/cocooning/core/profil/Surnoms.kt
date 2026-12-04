package fr.agdc.cocooning.core.profil

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Surnom donné à un autre membre, sur ce téléphone seulement : il reste dans les préférences
 * chiffrées (donc dans la sauvegarde) et ne part jamais, ni au serveur ni au partenaire, puisque
 * seul [EtatProfils.moi] est envoyé. Il remplace le prénom partout où ce membre est nommé.
 */
object Surnom {
    const val MAX = Prenom.MAX

    /** Mêmes règles que le prénom ; vide veut dire « pas de surnom ». */
    fun normaliser(saisie: String): String = Prenom.normaliser(saisie).take(MAX)
}

/** Le nom à afficher pour [membre] : son surnom s'il en a un, sinon son prénom, nul s'il est inconnu. */
fun EtatProfils.nomDe(membre: String): String? =
    surnoms[membre]?.takeIf { it.isNotBlank() } ?: autres[membre]?.prenom

/** Le nom à afficher pour l'autre membre (le premier : en V1 il n'y en a qu'un). */
fun EtatProfils.nomPartenaire(): String? = autres.keys.firstOrNull()?.let { nomDe(it) }

/**
 * Les profils tels que l'interface doit les nommer : le prénom des autres membres remplacé par
 * leur surnom. Pour l'affichage seulement, jamais pour écrire dans le magasin.
 */
fun EtatProfils.avecSurnoms(): EtatProfils {
    if (surnoms.isEmpty()) return this
    return copy(autres = autres.mapValues { (membre, profil) -> nomDe(membre)?.let { profil.copy(prenom = it) } ?: profil })
}

/** Donne un surnom à [membre], ou le retire si [saisie] est vide. */
suspend fun MagasinProfils.changerSurnom(membre: String, saisie: String) = modifier {
    val surnom = Surnom.normaliser(saisie)
    it.copy(surnoms = if (surnom.isEmpty()) it.surnoms - membre else it.surnoms + (membre to surnom))
}

/**
 * Le magasin vu par les écrans et les notifications : chaque autre membre y porte son surnom.
 * Les écritures passent au magasin d'origine, sur son état réel : un surnom ne remplace jamais un
 * prénom reçu.
 */
class MagasinProfilsSurnommes(private val source: MagasinProfils) : MagasinProfils {
    override val etat: Flow<EtatProfils> = source.etat.map { it.avecSurnoms() }.distinctUntilChanged()
    override suspend fun modifier(transformation: (EtatProfils) -> EtatProfils) = source.modifier(transformation)
}
