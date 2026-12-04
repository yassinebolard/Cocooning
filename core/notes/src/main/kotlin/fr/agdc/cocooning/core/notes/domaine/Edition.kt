package fr.agdc.cocooning.core.notes.domaine

/*
 * Édition d'une note en blocs (lot 2). L'éditeur travaille sur un [BrouillonNote] ; à
 * l'enregistrement, [appliquer] compare ce brouillon à celui de départ ([base]) et n'écrit que
 * ce que l'utilisateur a vraiment changé. Ce que l'autre téléphone a changé entre-temps sur les
 * autres champs n'est donc jamais écrasé.
 */

/** Un bloc tel que l'éditeur le manipule. */
data class BlocVue(
    val id: String,
    val type: String,
    val texte: TexteRiche = TexteRiche(),
    val forme: String = FormeParagraphe.NORMAL,
    val cochee: Boolean = false,
    val piece: PieceJointe? = null,
    val transcription: String = "",
) {
    val vide: Boolean get() = texte.texte.isBlank() && piece == null
}

data class BrouillonNote(
    val titre: String = "",
    val couleur: CouleurNote = CouleurNote.parDefaut,
    val dossier: String? = null,
    val epinglee: Boolean = false,
    val verrouillee: Boolean = false,
    val blocs: List<BlocVue> = emptyList(),
) {
    val vide: Boolean get() = titre.isBlank() && blocs.all { it.vide }
}

fun Bloc.versVue() = BlocVue(
    id = id,
    type = type,
    texte = texte?.valeur ?: TexteRiche(),
    forme = forme?.valeur ?: FormeParagraphe.NORMAL,
    cochee = cochee?.valeur == true,
    piece = piece?.valeur,
    transcription = transcription?.valeur.orEmpty(),
)

fun DocumentNote.versBrouillon() = BrouillonNote(
    titre = titre.valeur,
    couleur = CouleurNote.depuis(couleur.valeur),
    dossier = dossier.valeur,
    epinglee = epinglee.valeur,
    verrouillee = verrouillee.valeur,
    blocs = blocsActifs.map { it.versVue() },
)

/** Écrit [valeur] seulement si l'utilisateur l'a changée depuis [avant]. */
private fun <T> Registre<T>.si(avant: T, valeur: T, quand: Estampille): Registre<T> = if (valeur == avant) this else ecrire(valeur, quand)

private fun <T> Registre<T>?.siFacultatif(avant: T, valeur: T, quand: Estampille): Registre<T> =
    this?.si(avant, valeur, quand) ?: Registre(valeur, quand)

/**
 * Écrit dans la note ce qui distingue [brouillon] de [base] (le brouillon tel qu'il était au
 * chargement ou au dernier enregistrement) : en-tête, contenu des blocs, blocs ajoutés,
 * supprimés ou déplacés. Les positions ne changent que pour les blocs dont l'ordre a changé.
 */
fun DocumentNote.appliquer(brouillon: BrouillonNote, base: BrouillonNote, quand: Estampille): DocumentNote {
    val blocsAvant = base.blocs.associateBy { it.id }
    val visibles = brouillon.blocs.map { it.id }.toSet()
    val nouveaux = blocs.toMutableMap()

    // Retirés par l'utilisateur.
    base.blocs.filter { it.id !in visibles }.forEach { vue ->
        nouveaux[vue.id]?.let { nouveaux[vue.id] = it.copy(supprime = it.supprime.ecrire(true, quand)) }
    }

    // Ordre : chaque bloc garde sa position tant qu'elle reste croissante, sinon il prend une place entre ses voisins.
    val positions = positionsPour(brouillon.blocs.map { it.id })

    brouillon.blocs.forEach { vue ->
        val avant = blocsAvant[vue.id]
        val existant = nouveaux[vue.id]
        val position = positions.getValue(vue.id)
        nouveaux[vue.id] = if (existant == null || avant == null && existant.supprime.valeur) {
            Bloc(
                id = vue.id,
                type = vue.type,
                position = Registre(position, quand),
                supprime = Registre(false, quand),
                texte = Registre(vue.texte, quand).takeIf { vue.type == TypeBloc.PARAGRAPHE || vue.type == TypeBloc.CASE },
                forme = Registre(vue.forme, quand).takeIf { vue.type == TypeBloc.PARAGRAPHE },
                cochee = Registre(vue.cochee, quand).takeIf { vue.type == TypeBloc.CASE },
                piece = Registre(vue.piece, quand).takeIf { vue.piece != null },
                transcription = Registre(vue.transcription, quand).takeIf { vue.transcription.isNotEmpty() },
            )
        } else {
            val a = avant ?: existant.versVue()
            existant.copy(
                position = if (existant.position.valeur == position) existant.position else existant.position.ecrire(position, quand),
                supprime = existant.supprime.ecrire(false, quand),
                texte = if (vue.texte == a.texte) existant.texte else existant.texte.siFacultatif(a.texte, vue.texte, quand),
                forme = if (vue.forme == a.forme) existant.forme else existant.forme.siFacultatif(a.forme, vue.forme, quand),
                cochee = if (vue.cochee == a.cochee) existant.cochee else existant.cochee.siFacultatif(a.cochee, vue.cochee, quand),
                piece = if (vue.piece == a.piece) existant.piece else existant.piece.siFacultatif(a.piece, vue.piece, quand),
                transcription = if (vue.transcription == a.transcription) existant.transcription
                else existant.transcription.siFacultatif(a.transcription, vue.transcription, quand),
            )
        }
    }

    return copy(
        titre = titre.si(base.titre, brouillon.titre, quand),
        couleur = couleur.si(base.couleur.name, brouillon.couleur.name, quand),
        dossier = dossier.si(base.dossier, brouillon.dossier, quand),
        epinglee = epinglee.si(base.epinglee, brouillon.epinglee, quand),
        verrouillee = verrouillee.si(base.verrouillee, brouillon.verrouillee, quand),
        blocs = nouveaux,
    )
}

/**
 * Positions croissantes pour [ordre]. Les blocs de la plus longue suite déjà bien rangée gardent
 * leur position ; les autres prennent une place entre leurs voisins. Un déplacement n'écrit donc
 * que la position du bloc déplacé.
 */
private fun DocumentNote.positionsPour(ordre: List<String>): Map<String, Double> {
    val actuelles = ordre.map { blocs[it]?.takeUnless { b -> b.supprime.valeur }?.position?.valeur }
    val gardes = plusLongueSuiteCroissante(actuelles)
    val resultat = LinkedHashMap<String, Double>()
    var precedente: Double? = null
    var i = 0
    while (i < ordre.size) {
        if (i in gardes) {
            precedente = actuelles[i]!!
            resultat[ordre[i]] = precedente
            i++
            continue
        }
        // Une série de blocs à placer entre [precedente] et le prochain gardé.
        var j = i
        while (j < ordre.size && j !in gardes) j++
        val suivante = if (j < ordre.size) actuelles[j]!! else null
        val n = j - i
        for (k in 0 until n) {
            resultat[ordre[i + k]] = when {
                precedente == null && suivante == null -> k.toDouble()
                precedente == null -> suivante!! - (n - k)
                suivante == null -> precedente + (k + 1)
                else -> precedente + (suivante - precedente) * (k + 1) / (n + 1)
            }
        }
        i = j
    }
    return resultat
}

/** Indices de la plus longue suite strictement croissante parmi les valeurs connues. */
private fun plusLongueSuiteCroissante(valeurs: List<Double?>): Set<Int> {
    val indices = valeurs.indices.filter { valeurs[it] != null }
    val longueur = IntArray(valeurs.size)
    val avant = IntArray(valeurs.size) { -1 }
    var meilleur = -1
    for (i in indices) {
        longueur[i] = 1
        for (j in indices) {
            if (j >= i) break
            if (valeurs[j]!! < valeurs[i]!! && longueur[j] + 1 > longueur[i]) {
                longueur[i] = longueur[j] + 1
                avant[i] = j
            }
        }
        if (meilleur == -1 || longueur[i] > longueur[meilleur]) meilleur = i
    }
    val suite = mutableSetOf<Int>()
    var k = meilleur
    while (k != -1) {
        suite += k
        k = avant[k]
    }
    return suite
}

// Texte riche : styles qui suivent la frappe, et bascule d'un style sur une sélection

/**
 * Le texte remplacé par [nouveau] après une frappe : les styles avant la zone modifiée restent,
 * ceux d'après se décalent, ceux qui la chevauchent s'étirent ou se recoupent. Le texte tapé au
 * bout d'un style le prolonge, comme dans un traitement de texte.
 */
fun TexteRiche.apresFrappe(nouveau: String): TexteRiche {
    if (nouveau == texte) return this
    val ancien = texte
    var debut = 0
    while (debut < ancien.length && debut < nouveau.length && ancien[debut] == nouveau[debut]) debut++
    var finAncien = ancien.length
    var finNouveau = nouveau.length
    while (finAncien > debut && finNouveau > debut && ancien[finAncien - 1] == nouveau[finNouveau - 1]) {
        finAncien--
        finNouveau--
    }
    val delta = finNouveau - finAncien
    val styles = styles.mapNotNull { s ->
        val d = when {
            // Un texte inséré juste devant un style ne le prend pas : le style se décale.
            s.debut < debut || (s.debut == debut && finAncien > debut) -> s.debut
            s.debut >= finAncien -> s.debut + delta
            else -> finNouveau
        }
        val f = when {
            s.fin < debut -> s.fin
            s.fin >= finAncien -> s.fin + delta
            else -> finNouveau
        }
        s.copy(debut = d.coerceIn(0, nouveau.length), fin = f.coerceIn(0, nouveau.length)).takeIf { it.debut < it.fin }
    }
    return TexteRiche(nouveau, styles)
}

/** Vrai si tout [debut]..[fin] porte le style [genre]. */
fun TexteRiche.aLeStyle(genre: String, debut: Int, fin: Int): Boolean {
    if (debut >= fin) return false
    return (debut until fin).all { i -> styles.any { it.genre == genre && i >= it.debut && i < it.fin } }
}

/**
 * Pose [genre] sur [debut]..[fin], ou l'enlève si toute la zone le porte déjà. Les plages d'un
 * même genre qui se touchent sont réunies.
 */
fun TexteRiche.basculerStyle(genre: String, debut: Int, fin: Int, valeur: String? = null): TexteRiche {
    val d = debut.coerceIn(0, texte.length)
    val f = fin.coerceIn(0, texte.length)
    if (d >= f) return this
    val retirer = aLeStyle(genre, d, f)
    val autres = styles.filter { it.genre != genre }
    val memes = styles.filter { it.genre == genre }.flatMap { s ->
        if (s.fin <= d || s.debut >= f) listOf(s)
        else listOfNotNull(s.copy(fin = d).takeIf { it.debut < it.fin }, s.copy(debut = f).takeIf { it.debut < it.fin })
    } + if (retirer) emptyList() else listOf(Style(d, f, genre, valeur))
    val reunies = memes.sortedBy { it.debut }.fold(mutableListOf<Style>()) { acc, s ->
        val dernier = acc.lastOrNull()
        if (dernier != null && dernier.fin >= s.debut && dernier.valeur == s.valeur) acc[acc.lastIndex] = dernier.copy(fin = maxOf(dernier.fin, s.fin)) else acc += s
        acc
    }
    return copy(styles = autres + reunies)
}
