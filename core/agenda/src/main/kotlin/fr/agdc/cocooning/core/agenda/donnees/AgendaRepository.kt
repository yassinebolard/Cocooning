package fr.agdc.cocooning.core.agenda.donnees

import fr.agdc.cocooning.core.agenda.domaine.BrouillonEvenement
import fr.agdc.cocooning.core.agenda.domaine.DocumentEvenement
import fr.agdc.cocooning.core.agenda.domaine.Evenement
import fr.agdc.cocooning.core.agenda.ics.IdentifiantsIcs
import fr.agdc.cocooning.core.notes.domaine.Estampille
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

/** Les évènements du calendrier commun, pour les écrans. */
interface AgendaRepository {
    /** Évènements non supprimés (ici ou sur l'autre téléphone). */
    fun evenements(): Flow<List<Evenement>>

    fun evenement(id: String): Flow<Evenement?>

    /** Crée un évènement et renvoie son identifiant. */
    suspend fun creer(brouillon: BrouillonEvenement): String

    /** Écrit les champs qui ont changé. Renvoie l'identifiant, qui change si l'évènement devient privé. */
    suspend fun modifier(id: String, brouillon: BrouillonEvenement): String

    suspend fun supprimer(id: String)

    /**
     * Import .ics (EF-CAL-07) : crée l'évènement sous l'identifiant [id], tiré de son UID. Faux
     * s'il existe déjà (doublon), auquel cas rien n'est écrit.
     */
    suspend fun importer(id: String, brouillon: BrouillonEvenement): Boolean
}

/**
 * Un évènement rangé sur le téléphone, avec ce qu'en sait la synchro (comme une note) et s'il est
 * [prive] : un évènement privé ne part jamais au serveur.
 */
data class EvenementRange(
    val document: DocumentEvenement,
    val seqServeur: Long,
    val aEnvoyer: Boolean,
    val prive: Boolean,
)

/** Où les évènements sont rangés : Room sur le téléphone, une table en mémoire dans les tests. */
interface SourceAgenda {
    fun observerDocuments(): Flow<List<EvenementRange>>
    fun observerDocument(id: String): Flow<EvenementRange?>
    suspend fun evenement(id: String): EvenementRange?
    suspend fun enregistrer(evenement: EvenementRange)

    /** Évènements partagés qui ont des écritures que le serveur n'a pas encore. */
    suspend fun aEnvoyer(): List<EvenementRange>
    suspend fun curseur(): Long
    suspend fun ecrireCurseur(curseur: Long)
    suspend fun <R> enTransaction(bloc: suspend () -> R): R
}

/**
 * Dépôt local, sur le modèle des notes : chaque écriture prend une estampille plus récente que la
 * dernière vue, est marquée « à envoyer » si l'évènement est partagé, puis [apresEcriture] demande
 * une synchro au plus tôt (et la recopie dans l'agenda du téléphone).
 *
 * Un évènement partagé qui devient privé ne peut pas être repris chez l'autre : il est supprimé
 * pour tous (pierre tombale envoyée) et recréé, privé, sous un nouvel identifiant.
 *
 * @param auteur identifiant du membre qui écrit (« moi » avant l'inscription).
 */
class AgendaRepositoryLocal(
    private val source: SourceAgenda,
    private val auteur: () -> String,
    private val apresEcriture: () -> Unit = {},
    private val maintenant: () -> Long = System::currentTimeMillis,
    private val nouvelId: () -> String = { UUID.randomUUID().toString() },
) : AgendaRepository {
    @Volatile private var dernierTemps = 0L

    override fun evenements(): Flow<List<Evenement>> = source.observerDocuments().map { liste ->
        liste.filterNot { it.document.supprime.valeur }.map { it.document.versEvenement(it.prive) }
    }

    override fun evenement(id: String): Flow<Evenement?> = source.observerDocument(id).map { rangee ->
        rangee?.takeUnless { it.document.supprime.valeur }?.let { it.document.versEvenement(it.prive) }
    }

    override suspend fun creer(brouillon: BrouillonEvenement): String {
        val document = DocumentEvenement.nouveau(nouvelId(), brouillon, estampille(null))
        source.enregistrer(EvenementRange(document, seqServeur = 0, aEnvoyer = !brouillon.prive, prive = brouillon.prive))
        apresEcriture()
        return document.id
    }

    override suspend fun modifier(id: String, brouillon: BrouillonEvenement): String {
        var resultat = id
        val modifie = source.enTransaction {
            val actuel = source.evenement(id) ?: return@enTransaction false
            when {
                // Déjà vu par l'autre téléphone : le retirer chez tous, et le garder ici sous un autre nom.
                brouillon.prive && !actuel.prive && (actuel.seqServeur > 0 || !actuel.aEnvoyer) -> {
                    source.enregistrer(actuel.copy(document = actuel.document.supprimer(estampille(actuel.document)), aEnvoyer = true))
                    val copie = DocumentEvenement.nouveau(nouvelId(), brouillon, estampille(null))
                    source.enregistrer(EvenementRange(copie, seqServeur = 0, aEnvoyer = false, prive = true))
                    resultat = copie.id
                }
                else -> {
                    val document = actuel.document.appliquer(brouillon, estampille(actuel.document))
                    if (document == actuel.document && brouillon.prive == actuel.prive) return@enTransaction false
                    source.enregistrer(
                        actuel.copy(
                            document = document,
                            prive = brouillon.prive,
                            aEnvoyer = !brouillon.prive && (actuel.aEnvoyer || actuel.prive || document != actuel.document),
                        ),
                    )
                }
            }
            true
        }
        if (modifie) apresEcriture()
        return resultat
    }

    override suspend fun supprimer(id: String) {
        val modifie = source.enTransaction {
            val actuel = source.evenement(id) ?: return@enTransaction false
            if (actuel.document.supprime.valeur) return@enTransaction false
            source.enregistrer(actuel.copy(document = actuel.document.supprimer(estampille(actuel.document)), aEnvoyer = !actuel.prive))
            true
        }
        if (modifie) apresEcriture()
    }

    override suspend fun importer(id: String, brouillon: BrouillonEvenement): Boolean {
        val cree = source.enTransaction {
            // Un évènement supprimé garde son identifiant (pierre tombale, peut-être déjà chez
            // l'autre) : l'import prend l'identifiant suivant, toujours le même pour ce fichier.
            var cible = id
            repeat(TENTATIVES_IMPORT) {
                val actuel = source.evenement(cible) ?: run {
                    val document = DocumentEvenement.nouveau(cible, brouillon, estampille(null))
                    source.enregistrer(EvenementRange(document, seqServeur = 0, aEnvoyer = !brouillon.prive, prive = brouillon.prive))
                    return@enTransaction true
                }
                if (!actuel.document.supprime.valeur) return@enTransaction false
                cible = IdentifiantsIcs.suivant(cible)
            }
            false
        }
        if (cree) apresEcriture()
        return cree
    }

    // Pour la synchro

    /** Version relevée sur le serveur (numéro [seq]) : fusionnée avec la nôtre, comme une note. */
    suspend fun recevoirDuServeur(document: DocumentEvenement, seq: Long) {
        source.enTransaction {
            val locale = source.evenement(document.id)
            val fusion = locale?.document?.fusionner(document) ?: document
            val aEnvoyer = (locale?.aEnvoyer == true) || fusion != document
            source.enregistrer(EvenementRange(fusion, maxOf(seq, locale?.seqServeur ?: 0L), aEnvoyer, prive = false))
        }
        dernierTemps = maxOf(dernierTemps, document.derniereModification.temps)
    }

    suspend fun aEnvoyer(): List<EvenementRange> = source.aEnvoyer()

    suspend fun evenementRange(id: String): EvenementRange? = source.evenement(id)

    suspend fun marquerEnvoye(envoye: DocumentEvenement, seq: Long) {
        source.enTransaction {
            val locale = source.evenement(envoye.id) ?: return@enTransaction
            source.enregistrer(locale.copy(seqServeur = seq, aEnvoyer = locale.document != envoye))
        }
    }

    suspend fun curseur(): Long = source.curseur()

    suspend fun ecrireCurseur(curseur: Long) = source.ecrireCurseur(curseur)

    private companion object {
        const val TENTATIVES_IMPORT = 8
    }

    private fun estampille(document: DocumentEvenement?): Estampille {
        val plancher = maxOf(dernierTemps, document?.derniereModification?.temps ?: 0L)
        val temps = maxOf(maintenant(), plancher + 1)
        dernierTemps = temps
        return Estampille(temps, auteur())
    }
}
