package fr.agdc.cocooning.core.notes.synchro

import fr.agdc.cocooning.core.notes.domaine.ChangementNote
import fr.agdc.cocooning.core.notes.domaine.ajouter
import fr.agdc.cocooning.core.notes.donnees.Flux
import fr.agdc.cocooning.core.notes.donnees.NotesRepositoryLocal

/** Une version chiffrée d'un document, telle que le serveur la garde. */
class NoteDistante(val id: String, val seq: Long, val contenu: ByteArray)

class LotNotes(val notes: List<NoteDistante>, val suite: Boolean)

sealed interface ResultatDepotNote {
    data class Deposee(val seq: Long) : ResultatDepotNote

    /** Une autre version est arrivée entre-temps : [actuelle] est à fusionner avant de réessayer. */
    class VersionDepassee(val actuelle: NoteDistante?) : ResultatDepotNote
}

/** Une table de documents chiffrés du serveur Cocooning (routes /v1/notes2, /v1/notes, /v1/agenda). */
interface ServeurNotes {
    suspend fun relever(depuis: Long): LotNotes
    suspend fun deposer(id: String, base: Long, contenu: ByteArray): ResultatDepotNote
}

/**
 * @param changements notes changées par un autre membre (EF-NTF-04), une par note. Toujours vide à
 *   la toute première relève (nouveau téléphone, restauration) : ce n'est pas une nouveauté.
 */
data class RapportNotes(
    val recues: Int = 0,
    val envoyees: Int = 0,
    val illisibles: Int = 0,
    val changements: List<ChangementNote> = emptyList(),
)

/** L'ancienne table des notes (format 1), relue tant qu'un téléphone pas encore à jour peut y écrire. */
class AncienneTable(val serveur: ServeurNotes, val chiffreur: ChiffreurNotes)

/**
 * Synchro du carnet (notes et dossiers) avec le serveur (option A de docs/notes-synchro.md,
 * format 2 de l'ADR 0006, EF-NOT-06) :
 *
 * 1. relève les versions déposées sur `/v1/notes2` depuis le dernier numéro vu, les déchiffre et
 *    les fusionne ; une version encore illisible (clé de couple pas encore reçue) arrête la
 *    relève sans avancer, pour la reprendre à la prochaine synchro ;
 * 2. relève l'[ancienne] table, où un téléphone pas encore à jour écrit encore : chaque note y
 *    est convertie au format 2 et fusionnée. Rien n'y est jamais écrit ;
 * 3. envoie chaque objet qui a des écritures nouvelles, sur la version du serveur qu'il connaît.
 *    Si une autre version est passée entre-temps, le serveur la renvoie : elle est fusionnée et
 *    l'envoi recommence. Ainsi aucune écriture ne se perd, et les deux téléphones convergent.
 *
 * Les erreurs réseau remontent : rien n'est perdu, la synchro suivante reprend où elle en était.
 */
class SynchroNotes(
    private val depot: NotesRepositoryLocal,
    private val serveur: ServeurNotes,
    private val chiffreur: ChiffreurCarnet,
    private val ancienne: AncienneTable? = null,
) {
    suspend fun synchroniser(): RapportNotes {
        val notifier = depot.curseur(Flux.Carnet) != 0L
        val changements = LinkedHashMap<String, ChangementNote>()
        val (recues, illisiblesReleve) = relever(changements)
        val (anciennes, illisiblesAnciennes) = releverAnciennes(changements)
        val (envoyees, illisiblesEnvoi) = envoyer(changements, notifier)
        return RapportNotes(recues + anciennes, envoyees, illisiblesReleve + illisiblesAnciennes + illisiblesEnvoi, changements.values.toList())
    }

    private suspend fun relever(changements: MutableMap<String, ChangementNote>): Pair<Int, Int> {
        var curseur = depot.curseur(Flux.Carnet)
        val notifier = curseur != 0L
        var recues = 0
        do {
            val lot = serveur.relever(curseur)
            for (distante in lot.notes) {
                val objet = chiffreur.dechiffrer(distante.id, distante.contenu) ?: return recues to 1
                depot.recevoirDuServeur(objet, distante.seq)?.takeIf { notifier }?.let(changements::ajouter)
                recues++
                curseur = distante.seq
                depot.ecrireCurseur(Flux.Carnet, curseur)
            }
        } while (lot.suite && lot.notes.isNotEmpty())
        return recues to 0
    }

    private suspend fun releverAnciennes(changements: MutableMap<String, ChangementNote>): Pair<Int, Int> {
        val table = ancienne ?: return 0 to 0
        var curseur = depot.curseur(Flux.Ancien)
        // Tout relire depuis le début (téléphone neuf ou restauré) n'apprend rien de nouveau.
        val notifier = curseur != 0L
        var recues = 0
        do {
            val lot = table.serveur.relever(curseur)
            for (distante in lot.notes) {
                val note = table.chiffreur.dechiffrer(distante.id, distante.contenu) ?: return recues to 1
                depot.recevoirAncienne(note)?.takeIf { notifier }?.let(changements::ajouter)
                recues++
                curseur = distante.seq
                depot.ecrireCurseur(Flux.Ancien, curseur)
            }
        } while (lot.suite && lot.notes.isNotEmpty())
        return recues to 0
    }

    private suspend fun envoyer(changements: MutableMap<String, ChangementNote>, notifier: Boolean): Pair<Int, Int> {
        if (!chiffreur.pretAChiffrer()) return 0 to 0
        var envoyees = 0
        var illisibles = 0
        for (aEnvoyer in depot.aEnvoyer()) {
            var rangee = aEnvoyer
            for (essai in 1..ESSAIS_MAX) {
                val resultat = serveur.deposer(rangee.objet.id, rangee.seqServeur, chiffreur.chiffrer(rangee.objet))
                when (resultat) {
                    is ResultatDepotNote.Deposee -> {
                        depot.marquerEnvoye(rangee.objet, resultat.seq)
                        envoyees++
                        break
                    }
                    is ResultatDepotNote.VersionDepassee -> {
                        val actuelle = resultat.actuelle
                        val objet = actuelle?.let { chiffreur.dechiffrer(it.id, it.contenu) }
                        if (actuelle == null || objet == null) {
                            illisibles++
                            break
                        }
                        depot.recevoirDuServeur(objet, actuelle.seq)?.takeIf { notifier }?.let(changements::ajouter)
                        rangee = depot.rangee(rangee.objet.id) ?: break
                        if (!rangee.aEnvoyer) break
                    }
                }
            }
        }
        return envoyees to illisibles
    }

    private companion object {
        /** Deux téléphones qui écrivent sans cesse la même note : on laisse la main à la synchro suivante. */
        const val ESSAIS_MAX = 5
    }
}
