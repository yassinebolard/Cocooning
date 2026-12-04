package fr.agdc.cocooning.core.reseau

import fr.agdc.cocooning.core.messagerie.domaine.IdMembre

/**
 * Code de sécurité entre ce téléphone et celui du partenaire (EF-CPT-04, EF-CPT-09 ; ADR 0003,
 * section 2). Les deux téléphones calculent les mêmes 60 chiffres à partir des deux clés
 * d'identité : s'ils diffèrent, quelqu'un s'est glissé entre eux.
 *
 * @param chiffres 12 groupes de 5 chiffres séparés par une espace ; nul tant que ce téléphone
 *   n'a jamais vu la clé du téléphone du partenaire (aucun échange, et serveur injoignable).
 * @param horsLigne le serveur n'a pas répondu : le code vient de ce que le téléphone connaît déjà.
 */
data class CodeSecuritePartenaire(
    val membre: IdMembre,
    val chiffres: String?,
    val verification: VerificationCode,
    val horsLigne: Boolean = false,
) {
    /** Les 12 groupes de 5 chiffres, dans l'ordre de lecture. */
    val groupes: List<String> get() = chiffres?.split(' ').orEmpty()
}
