package fr.agdc.cocooning.feature.sos.domaine

import kotlinx.serialization.Serializable

/*
 * Journal des alertes S.O.S (EF-SOS-11) : heure, positions et accusés de chaque alerte, émise ou
 * reçue, gardés sur ce téléphone seulement, dans les préférences chiffrées. Chaque membre a le sien :
 * l'émetteur garde son alerte, le partenaire celle qu'il a reçue. Rien ne part au serveur.
 *
 * Une alerte émise n'entre au journal qu'une fois finie : une alerte cachée par « Arrêter » ne
 * doit se voir nulle part sur le téléphone de l'émetteur (cahier 6.8).
 */

/**
 * Une alerte au journal.
 *
 * @param emise déclenchée sur ce téléphone ; sinon reçue de [auteur].
 * @param recueLe émise : reçue chez le partenaire ; reçue : arrivée ici.
 * @param vueLe émise : vue par le partenaire ; reçue : « J'ai vu » touché ici.
 * @param closeLe reçue : close ici avec le code d'annulation.
 * @param finLe fin de l'alerte, quelle qu'en soit la raison.
 * @param positions trace de l'alerte, de la plus ancienne à la plus récente.
 */
@Serializable
data class EntreeJournalSos(
    val id: String,
    val emise: Boolean,
    val auteur: String? = null,
    val test: Boolean = false,
    val declencheeLe: Long,
    val recueLe: Long? = null,
    val vueLe: Long? = null,
    val closeLe: Long? = null,
    val finLe: Long? = null,
    val raisonFin: RaisonFin? = null,
    val positions: List<PointSos> = emptyList(),
    val sansRepli: Boolean = false,
) {
    /** Finie, close ici, ou sans nouvelles au-delà de la durée maximale. */
    fun terminee(maintenant: Long): Boolean =
        finLe != null || closeLe != null ||
            (!sansRepli && maintenant - declencheeLe > DureesSos.DUREE_MAX_MS + DureesSos.INTERVALLE_CRITIQUE_MS)

    /** Durée de l'alerte, si elle est finie. */
    val dureeMs: Long? get() = (finLe ?: closeLe)?.let { it - declencheeLe }?.coerceAtLeast(0)
}

/**
 * @param effaces alertes retirées par l'utilisateur : elles ne reviennent pas.
 * @param tracesEnCours trace de mon alerte encore en cours, jamais affichée : elle rejoint le
 *   journal quand l'alerte finit.
 */
@Serializable
data class JournalSos(
    val entrees: List<EntreeJournalSos> = emptyList(),
    val effaces: Set<String> = emptySet(),
    val tracesEnCours: Map<String, List<PointSos>> = emptyMap(),
)

object ReglesJournalSos {
    /** Alertes gardées au journal, les plus récentes. */
    const val ALERTES_MAX = 50

    /**
     * Points gardés par alerte. Au-delà, un point sur deux est retiré (le premier et le dernier
     * restent) : la trace garde sa forme sans grossir sans fin pendant 72 h.
     */
    const val POINTS_MAX = 500

    /** Range dans [journal] ce que [etat] sait de chaque alerte. Ne retire jamais rien. */
    fun noter(journal: JournalSos, etat: EtatSos): JournalSos {
        var entrees = journal.entrees
        var traces = journal.tracesEnCours
        etat.emise?.takeIf { it.id !in journal.effaces }?.let { e ->
            if (e.enCours) {
                val trace = traces[e.id].orEmpty()
                val avecDernier = e.derniere?.let { ajouterPoint(trace, it) } ?: trace
                traces = mapOf(e.id to avecDernier)
            } else {
                val trace = traces[e.id].orEmpty()
                traces = traces - e.id
                entrees = fusionner(
                    entrees,
                    EntreeJournalSos(
                        id = e.id, emise = true, test = e.test, declencheeLe = e.declencheeLe,
                        recueLe = e.recueLe, vueLe = e.vueLe, finLe = e.finLe, raisonFin = e.raisonFin,
                        positions = trace, sansRepli = e.sansRepli,
                    ),
                    e.derniere,
                )
            }
        }
        etat.recues.filter { it.id !in journal.effaces }.forEach { r ->
            entrees = fusionner(
                entrees,
                EntreeJournalSos(
                    id = r.id, emise = false, auteur = r.auteur, test = r.test, declencheeLe = r.declencheeLe,
                    recueLe = r.recueLe, vueLe = r.vueLe, closeLe = r.closeLe, finLe = r.termineeLe, sansRepli = r.sansRepli,
                ),
                r.derniere,
            )
        }
        val tri = entrees.sortedByDescending { it.declencheeLe }.take(ALERTES_MAX)
        return if (tri == journal.entrees && traces == journal.tracesEnCours) journal else journal.copy(entrees = tri, tracesEnCours = traces)
    }

    /** Retire une alerte terminée du journal ; une alerte en cours reste. */
    fun effacer(journal: JournalSos, id: String, maintenant: Long): JournalSos {
        val entree = journal.entrees.firstOrNull { it.id == id } ?: return journal
        if (!entree.terminee(maintenant)) return journal
        return journal.copy(entrees = journal.entrees - entree, effaces = journal.effaces + id)
    }

    /** Retire toutes les alertes terminées. */
    fun toutEffacer(journal: JournalSos, maintenant: Long): JournalSos {
        val (finies, enCours) = journal.entrees.partition { it.terminee(maintenant) }
        return journal.copy(entrees = enCours, effaces = journal.effaces + finies.map { it.id })
    }

    private fun fusionner(entrees: List<EntreeJournalSos>, vue: EntreeJournalSos, point: PointSos?): List<EntreeJournalSos> {
        val avant = entrees.firstOrNull { it.id == vue.id }
        val base = if (avant == null) {
            vue
        } else {
            avant.copy(
                test = avant.test || vue.test,
                recueLe = avant.recueLe ?: vue.recueLe,
                vueLe = avant.vueLe ?: vue.vueLe,
                closeLe = avant.closeLe ?: vue.closeLe,
                finLe = avant.finLe ?: vue.finLe,
                raisonFin = avant.raisonFin ?: vue.raisonFin,
                auteur = avant.auteur ?: vue.auteur,
            )
        }
        val positions = if (avant == null) base.positions else avant.positions + vue.positions.filter { p -> avant.positions.none { it.mesureeLe == p.mesureeLe } }
        val trace = alleger(positions.sortedBy { it.mesureeLe })
        val nouvelle = base.copy(positions = if (point != null) ajouterPoint(trace, point) else trace)
        return if (avant == null) entrees + nouvelle else entrees.map { if (it.id == vue.id) nouvelle else it }
    }

    private fun ajouterPoint(trace: List<PointSos>, point: PointSos): List<PointSos> {
        val dernier = trace.lastOrNull()
        if (dernier != null && dernier.mesureeLe >= point.mesureeLe) return trace
        return alleger(trace + point)
    }

    /** Garde au plus [POINTS_MAX] points, le premier et le dernier compris. */
    fun alleger(points: List<PointSos>): List<PointSos> {
        if (points.size <= POINTS_MAX) return points
        val milieu = points.subList(1, points.size - 1).filterIndexed { i, _ -> i % 2 == 1 }
        return listOf(points.first()) + milieu + points.last()
    }
}
