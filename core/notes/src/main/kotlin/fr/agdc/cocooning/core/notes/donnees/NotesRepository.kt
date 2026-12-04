package fr.agdc.cocooning.core.notes.donnees

import fr.agdc.cocooning.core.notes.domaine.BlocVue
import fr.agdc.cocooning.core.notes.domaine.Brouillon
import fr.agdc.cocooning.core.notes.domaine.BrouillonNote
import fr.agdc.cocooning.core.notes.domaine.CouleurNote
import fr.agdc.cocooning.core.notes.domaine.Registre
import fr.agdc.cocooning.core.notes.domaine.TypeBloc
import fr.agdc.cocooning.core.notes.domaine.modifier
import fr.agdc.cocooning.core.notes.domaine.nouveauDossier
import fr.agdc.cocooning.core.notes.domaine.supprimer
import fr.agdc.cocooning.core.notes.domaine.versBrouillon
import fr.agdc.cocooning.core.notes.domaine.ChangementNote
import fr.agdc.cocooning.core.notes.domaine.DocumentDossier
import fr.agdc.cocooning.core.notes.domaine.DocumentNote
import fr.agdc.cocooning.core.notes.domaine.Dossier
import fr.agdc.cocooning.core.notes.domaine.Estampille
import fr.agdc.cocooning.core.notes.domaine.Note
import fr.agdc.cocooning.core.notes.domaine.ObjetCarnet
import fr.agdc.cocooning.core.notes.domaine.ancien.DocumentNoteV1
import fr.agdc.cocooning.core.notes.domaine.ancien.dossierNecessaire
import fr.agdc.cocooning.core.notes.domaine.ancien.versFormat2
import fr.agdc.cocooning.core.notes.domaine.appliquer
import fr.agdc.cocooning.core.notes.domaine.aPurger
import fr.agdc.cocooning.core.notes.domaine.changement
import fr.agdc.cocooning.core.notes.domaine.dossierDeCategorie
import fr.agdc.cocooning.core.notes.domaine.fusionner
import fr.agdc.cocooning.core.notes.domaine.mettreALaCorbeille
import fr.agdc.cocooning.core.notes.domaine.nouvelleNote
import fr.agdc.cocooning.core.notes.domaine.restaurer
import fr.agdc.cocooning.core.notes.domaine.supprimerDefinitivement
import fr.agdc.cocooning.core.notes.domaine.vide
import fr.agdc.cocooning.core.notes.domaine.versDossier
import fr.agdc.cocooning.core.notes.domaine.versNote
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

/** Les notes du couple, pour les écrans. */
interface NotesRepository {
    /** Notes visibles (ni à la corbeille, ni supprimées) : épinglées d'abord, puis les plus récentes. */
    fun notes(): Flow<List<Note>>

    /** Une note visible, ou null si elle n'existe pas, est à la corbeille ou supprimée (ici ou sur l'autre téléphone). */
    fun note(id: String): Flow<Note?>

    /** Notes à la corbeille, les plus récemment jetées d'abord. */
    fun corbeille(): Flow<List<Note>>

    /** Dossiers non supprimés, dans leur ordre. */
    fun dossiers(): Flow<List<Dossier>>

    /** La note complète (blocs compris) pour l'éditeur, ou null si elle n'est pas visible. */
    fun document(id: String): Flow<DocumentNote?>

    /** Crée une note vide et renvoie son identifiant. */
    suspend fun creer(): String

    /**
     * Crée une note rangée dans [dossier]. [liste] : elle commence par une case vide, prête à
     * remplir (création rapide « Liste »).
     */
    suspend fun creer(dossier: String?, liste: Boolean = false): String

    /** Écrit ce qui distingue [brouillon] de [base] (édition en blocs). */
    suspend fun enregistrer(id: String, brouillon: BrouillonNote, base: BrouillonNote)

    /** Crée un dossier et renvoie son identifiant. */
    suspend fun creerDossier(nom: String, couleur: CouleurNote): String

    suspend fun modifierDossier(id: String, nom: String, couleur: CouleurNote)

    /** Supprime le dossier ; ses notes restent, sans dossier. */
    suspend fun supprimerDossier(id: String)

    /** Vide la corbeille : tout y est supprimé pour de bon. */
    suspend fun viderCorbeille()

    /** Écrit les champs du brouillon qui ont changé. */
    suspend fun enregistrer(id: String, brouillon: Brouillon)

    /** Met la note à la corbeille ; une note vide est supprimée pour de bon. */
    suspend fun supprimer(id: String)

    suspend fun restaurer(id: String)

    suspend fun supprimerDefinitivement(id: String)
}

/** Les deux suites de numéros relevées sur le serveur. */
enum class Flux {
    /** Ancienne table `/v1/notes` (format 1), seulement relue pendant la transition. */
    Ancien,

    /** Table `/v1/notes2` (format 2) : notes et dossiers. */
    Carnet,
}

/**
 * Un objet du carnet rangé sur le téléphone, avec ce qu'en sait la synchro : la version du
 * serveur sur laquelle il repose ([seqServeur], 0 si le serveur ne l'a jamais vu) et s'il
 * contient des écritures que le serveur n'a pas encore ([aEnvoyer]).
 */
data class Rangee(val objet: ObjetCarnet, val seqServeur: Long, val aEnvoyer: Boolean)

/** Où le carnet est rangé : Room sur le téléphone, une table en mémoire dans les tests. */
interface SourceNotes {
    fun observerNotes(): Flow<List<DocumentNote>>
    fun observerNote(id: String): Flow<DocumentNote?>
    fun observerDossiers(): Flow<List<DocumentDossier>>
    suspend fun objet(id: String): Rangee?
    suspend fun enregistrer(rangee: Rangee)
    suspend fun aEnvoyer(): List<Rangee>
    suspend fun notes(): List<DocumentNote>

    /** Dernier numéro relevé sur le serveur pour ce flux. */
    suspend fun curseur(flux: Flux): Long
    suspend fun ecrireCurseur(flux: Flux, curseur: Long)
    suspend fun <R> enTransaction(bloc: suspend () -> R): R
}

/**
 * Dépôt local. Chaque écriture prend une estampille plus récente que la dernière vue, même si
 * l'horloge du téléphone recule, est marquée « à envoyer », puis [apresEcriture] demande une
 * synchro au plus tôt (WorkManager dans l'appli).
 *
 * @param auteur identifiant du membre qui écrit (membre du serveur, ou « moi » avant l'inscription).
 */
class NotesRepositoryLocal(
    private val source: SourceNotes,
    private val auteur: () -> String,
    private val apresEcriture: () -> Unit = {},
    private val maintenant: () -> Long = System::currentTimeMillis,
    private val nouvelId: () -> String = { UUID.randomUUID().toString() },
) : NotesRepository {
    @Volatile private var dernierTemps = 0L

    override fun notes(): Flow<List<Note>> = source.observerNotes().map { documents ->
        documents
            .filter { it.visible }
            .map { it.versNote() }
            .sortedWith(compareByDescending<Note> { it.epinglee }.thenByDescending { it.modifieeLe })
    }

    override fun note(id: String): Flow<Note?> =
        source.observerNote(id).map { document -> document?.takeIf { it.visible }?.versNote() }

    override fun corbeille(): Flow<List<Note>> = source.observerNotes().map { documents ->
        documents
            .filter { !it.supprimee.valeur && it.corbeilleLe.valeur != null }
            .sortedByDescending { it.corbeilleLe.valeur }
            .map { it.versNote() }
    }

    override fun dossiers(): Flow<List<Dossier>> = source.observerDossiers().map { dossiers ->
        dossiers.filterNot { it.supprime.valeur }.map { it.versDossier() }.sortedWith(compareBy({ it.position }, { it.id }))
    }

    override fun document(id: String): Flow<DocumentNote?> = source.observerNote(id).map { it?.takeIf { d -> d.visible } }

    /** Toutes les notes, pierres tombales comprises (ménage des médias). */
    suspend fun tousLesDocuments(): List<DocumentNote> = source.notes()

    override suspend fun creer(dossier: String?, liste: Boolean): String {
        val quand = estampille(null)
        var document = nouvelleNote(nouvelId(), quand).copy(dossier = Registre(dossier, quand))
        if (liste) {
            val base = document.versBrouillon()
            val case = BlocVue(nouvelId(), TypeBloc.CASE)
            document = document.appliquer(base.copy(blocs = base.blocs + case), base, quand)
        }
        source.enregistrer(Rangee(document, seqServeur = 0, aEnvoyer = true))
        apresEcriture()
        return document.id
    }

    override suspend fun enregistrer(id: String, brouillon: BrouillonNote, base: BrouillonNote) {
        modifierNote(id) { it.appliquer(brouillon, base, estampille(it)) }
    }

    override suspend fun creerDossier(nom: String, couleur: CouleurNote): String {
        val position = (source.observerDossiers().first().maxOfOrNull { it.position.valeur } ?: 0.0) + 1.0
        val dossier = nouveauDossier("dossier-${nouvelId()}", nom.trim(), couleur, position, estampille(null))
        source.enregistrer(Rangee(dossier, seqServeur = 0, aEnvoyer = true))
        apresEcriture()
        return dossier.id
    }

    override suspend fun modifierDossier(id: String, nom: String, couleur: CouleurNote) =
        modifierDossierDoc(id) { it.modifier(nom.trim(), couleur, estampille(it)) }

    override suspend fun supprimerDossier(id: String) = modifierDossierDoc(id) { it.supprimer(estampille(it)) }

    override suspend fun viderCorbeille() {
        source.notes().filter { !it.supprimee.valeur && it.corbeilleLe.valeur != null }.forEach { supprimerDefinitivement(it.id) }
    }

    private suspend fun modifierDossierDoc(id: String, modification: (DocumentDossier) -> DocumentDossier) {
        val modifie = source.enTransaction {
            val actuel = source.objet(id) ?: return@enTransaction false
            val dossier = actuel.objet as? DocumentDossier ?: return@enTransaction false
            val nouveau = modification(dossier)
            if (nouveau == dossier) return@enTransaction false
            source.enregistrer(actuel.copy(objet = nouveau, aEnvoyer = true))
            true
        }
        if (modifie) apresEcriture()
    }

    override suspend fun creer(): String {
        val document = nouvelleNote(nouvelId(), estampille(null))
        source.enregistrer(Rangee(document, seqServeur = 0, aEnvoyer = true))
        apresEcriture()
        return document.id
    }

    override suspend fun enregistrer(id: String, brouillon: Brouillon) {
        val modifie = source.enTransaction {
            val ecrite = ecrireNote(id) { it.appliquer(brouillon, estampille(it)) }
            // Le dossier d'une catégorie est créé à son premier usage, le même sur les deux téléphones.
            val dossier = brouillon.categorie.let(::dossierDeCategorie)
            val dossierCree = dossier != null && assurerDossier(dossier)
            ecrite || dossierCree
        }
        if (modifie) apresEcriture()
    }

    override suspend fun supprimer(id: String) {
        modifierNote(id) { note ->
            if (note.vide) note.supprimerDefinitivement(estampille(note)) else note.mettreALaCorbeille(estampille(note))
        }
    }

    override suspend fun restaurer(id: String) = modifierNote(id) { it.restaurer(estampille(it)) }

    override suspend fun supprimerDefinitivement(id: String) = modifierNote(id) { it.supprimerDefinitivement(estampille(it)) }

    /** Supprime pour de bon les notes restées 30 jours à la corbeille. Renvoie leur nombre. */
    suspend fun purgerCorbeille(): Int {
        val instant = maintenant()
        val aPurger = source.notes().filter { it.aPurger(instant) }
        aPurger.forEach { supprimerDefinitivement(it.id) }
        return aPurger.size
    }

    // Pour la synchro

    /**
     * Version d'un objet relevée sur le serveur (numéro [seq]) : fusionnée avec la nôtre. L'objet
     * reste à envoyer si la fusion contient quelque chose que le serveur n'a pas.
     *
     * @return ce qu'un autre membre a changé, pour la notification (EF-NTF-04) ; nul sinon.
     */
    suspend fun recevoirDuServeur(objet: ObjetCarnet, seq: Long): ChangementNote? {
        val change = source.enTransaction {
            val locale = source.objet(objet.id)
            val fusion = locale?.objet?.fusionner(objet) ?: objet
            source.enregistrer(Rangee(fusion, maxOf(seq, locale?.seqServeur ?: 0L), aEnvoyer = fusion != objet))
            changementDe(locale?.objet, fusion, objet)
        }
        avancerHorloge(objet)
        return change
    }

    /**
     * Note du format 1 relevée dans l'ancienne table, déposée par un téléphone pas encore à jour :
     * convertie, fusionnée avec la nôtre, puis renvoyée au format 2 si elle apporte du nouveau.
     */
    suspend fun recevoirAncienne(ancienne: DocumentNoteV1): ChangementNote? {
        val convertie = ancienne.versFormat2()
        val change = source.enTransaction {
            val locale = source.objet(convertie.id)
            val fusion = locale?.objet?.fusionner(convertie) ?: convertie
            if (locale == null || fusion != locale.objet) {
                source.enregistrer(Rangee(fusion, locale?.seqServeur ?: 0L, aEnvoyer = true))
            }
            ancienne.dossierNecessaire()?.let { assurerDossier(it) }
            changementDe(locale?.objet, fusion, convertie)
        }
        avancerHorloge(convertie)
        return change
    }

    suspend fun aEnvoyer(): List<Rangee> = source.aEnvoyer()

    suspend fun rangee(id: String): Rangee? = source.objet(id)

    /**
     * Le serveur a accepté [envoye] sous le numéro [seq]. Si l'objet a changé entre-temps sur ce
     * téléphone, il reste à envoyer, sur la base de ce nouveau numéro.
     */
    suspend fun marquerEnvoye(envoye: ObjetCarnet, seq: Long) {
        source.enTransaction {
            val locale = source.objet(envoye.id) ?: return@enTransaction
            source.enregistrer(locale.copy(seqServeur = seq, aEnvoyer = locale.objet != envoye))
        }
    }

    suspend fun curseur(flux: Flux): Long = source.curseur(flux)

    suspend fun ecrireCurseur(flux: Flux, curseur: Long) = source.ecrireCurseur(flux, curseur)

    private fun changementDe(avant: ObjetCarnet?, apres: ObjetCarnet, recu: ObjetCarnet): ChangementNote? =
        if (apres is DocumentNote && recu is DocumentNote) changement(avant as? DocumentNote, apres, recu, auteur()) else null

    /** L'horloge de l'autre téléphone peut avancer sur la nôtre : on écrit toujours après lui. */
    private fun avancerHorloge(objet: ObjetCarnet) {
        dernierTemps = maxOf(dernierTemps, objet.derniereModification.temps)
    }

    /** Range [dossier] s'il n'existe pas encore. Vrai s'il a fallu le créer. */
    private suspend fun assurerDossier(dossier: DocumentDossier): Boolean {
        if (source.objet(dossier.id) != null) return false
        source.enregistrer(Rangee(dossier, seqServeur = 0, aEnvoyer = true))
        return true
    }

    private suspend fun modifierNote(id: String, modification: (DocumentNote) -> DocumentNote) {
        if (source.enTransaction { ecrireNote(id, modification) }) apresEcriture()
    }

    /** À appeler dans une transaction. Vrai si la note a changé. */
    private suspend fun ecrireNote(id: String, modification: (DocumentNote) -> DocumentNote): Boolean {
        val actuelle = source.objet(id) ?: return false
        val note = actuelle.objet as? DocumentNote ?: return false
        val modifiee = modification(note)
        if (modifiee == note) return false
        source.enregistrer(actuelle.copy(objet = modifiee, aEnvoyer = true))
        return true
    }

    private fun estampille(document: ObjetCarnet?): Estampille {
        val plancher = maxOf(dernierTemps, document?.derniereModification?.temps ?: 0L)
        val temps = maxOf(maintenant(), plancher + 1)
        dernierTemps = temps
        return Estampille(temps, auteur())
    }
}
