package fr.agdc.cocooning.feature.notes

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import fr.agdc.cocooning.core.notes.domaine.BlocVue
import fr.agdc.cocooning.core.notes.domaine.BrouillonNote
import fr.agdc.cocooning.core.notes.domaine.CouleurNote
import fr.agdc.cocooning.core.notes.domaine.Dessin
import fr.agdc.cocooning.core.notes.domaine.Dossier
import fr.agdc.cocooning.core.notes.domaine.FormeParagraphe
import fr.agdc.cocooning.core.notes.domaine.Note
import fr.agdc.cocooning.core.notes.domaine.PieceJointe
import fr.agdc.cocooning.core.notes.domaine.TypeBloc
import fr.agdc.cocooning.core.notes.domaine.apresFrappe
import fr.agdc.cocooning.core.notes.domaine.basculerStyle
import fr.agdc.cocooning.core.notes.domaine.versBrouillon
import fr.agdc.cocooning.core.notes.domaine.versNote
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface ListeNotesUiState {
    data object Chargement : ListeNotesUiState

    /**
     * @param total nombre de notes avant les filtres, pour distinguer « aucune note » de « aucun résultat ».
     * @param corbeille vrai quand la liste montre la corbeille.
     */
    data class Pret(
        val notes: List<Note>,
        val filtres: FiltresNotes,
        val total: Int,
        val dossiers: List<Dossier> = emptyList(),
        val grille: Boolean = true,
        val corbeille: Boolean = false,
        val nombreCorbeille: Int = 0,
    ) : ListeNotesUiState {
        val epinglees: List<Note> get() = if (corbeille) emptyList() else notes.filter { it.epinglee }
        val autres: List<Note> get() = if (corbeille) notes else notes.filterNot { it.epinglee }
    }

    data object Erreur : ListeNotesUiState
}

/** Liste des notes : grille ou liste, dossiers, recherche, tri, corbeille (EF-NOT-01, 05). */
class ListeNotesViewModel(private val dependances: DependancesNotes) : ViewModel() {
    private val filtres = MutableStateFlow(FiltresNotes())
    private val corbeille = MutableStateFlow(false)
    private val depot = dependances.depot

    private val affichage = combine(dependances.reglages.grille, dependances.reglages.tri, corbeille) { g, t, c -> Triple(g, t, c) }

    val etat: StateFlow<ListeNotesUiState> =
        combine(depot.notes(), depot.corbeille(), depot.dossiers(), filtres, affichage) { notes, jetees, dossiers, f, (grille, tri, voirCorbeille) ->
            val filtresTries = f.copy(tri = tri)
            val source = if (voirCorbeille) jetees else notes
            ListeNotesUiState.Pret(
                notes = filtrer(source, filtresTries.copy(dossier = if (voirCorbeille) null else f.dossier)),
                filtres = filtresTries,
                total = source.size,
                dossiers = dossiers,
                grille = grille,
                corbeille = voirCorbeille,
                nombreCorbeille = jetees.size,
            ) as ListeNotesUiState
        }
            .catch { emit(ListeNotesUiState.Erreur) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ListeNotesUiState.Chargement)

    val nomAuteur: (String) -> String = dependances.nomAuteur
    val images: ImagesNotes? = dependances.images

    fun rechercher(texte: String) = filtres.update { it.copy(recherche = texte) }

    fun choisirDossier(dossier: String?) {
        corbeille.value = false
        filtres.update { it.copy(dossier = dossier, categorie = null) }
    }

    fun voirCorbeille() {
        corbeille.value = true
    }

    fun basculerGrille() {
        val pret = etat.value as? ListeNotesUiState.Pret ?: return
        viewModelScope.launch { dependances.reglages.changerGrille(!pret.grille) }
    }

    fun trier(tri: TriNotes) {
        viewModelScope.launch { dependances.reglages.changerTri(tri) }
    }

    /** Crée une note (ou une liste) rangée dans le dossier montré, puis l'ouvre. */
    fun creer(ouvrir: (String) -> Unit, genre: CreationRapide = CreationRapide.Note) {
        viewModelScope.launch {
            ouvrir(depot.creer(dossier = filtres.value.dossier, liste = genre == CreationRapide.Liste))
        }
    }

    fun creerDossier(nom: String, couleur: CouleurNote) {
        if (nom.isBlank()) return
        viewModelScope.launch { choisirDossier(depot.creerDossier(nom, couleur)) }
    }

    fun modifierDossier(id: String, nom: String, couleur: CouleurNote) {
        if (nom.isBlank()) return
        viewModelScope.launch { depot.modifierDossier(id, nom, couleur) }
    }

    fun supprimerDossier(id: String) {
        viewModelScope.launch {
            depot.supprimerDossier(id)
            if (filtres.value.dossier == id) choisirDossier(null)
        }
    }

    fun restaurer(id: String) {
        viewModelScope.launch { depot.restaurer(id) }
    }

    fun supprimerDefinitivement(id: String) {
        viewModelScope.launch { depot.supprimerDefinitivement(id) }
    }

    fun viderCorbeille() {
        viewModelScope.launch { depot.viderCorbeille() }
    }

    companion object {
        fun fabrique(dependances: DependancesNotes): ViewModelProvider.Factory = viewModelFactory {
            initializer { ListeNotesViewModel(dependances) }
        }
    }
}

sealed interface EditionNoteUiState {
    data object Chargement : EditionNoteUiState

    /**
     * @param note dernière version rangée, pour la ligne « modifiée par ».
     * @param focus bloc où se trouve le curseur, et la sélection dedans (pour la mise en forme).
     */
    data class Pret(
        val brouillon: BrouillonNote,
        val note: Note,
        val dossiers: List<Dossier> = emptyList(),
        val focus: String? = null,
        val selection: IntRange = IntRange.EMPTY,
        /** Une image est en cours de compression et de chiffrement. */
        val ajoutImage: Boolean = false,
        /** Message court à montrer une fois (image illisible...). */
        val message: String? = null,
        /**
         * Faux tant qu'une note verrouillée n'a pas été ouverte par le code dans cet écran : seul
         * son titre se montre, et rien ne s'écrit.
         */
        val ouverte: Boolean = true,
        /** Un code d'appli existe sur ce téléphone : il peut verrouiller et ouvrir les notes. */
        val codeDisponible: Boolean = false,
    ) : EditionNoteUiState {
        val blocFocus: BlocVue? get() = brouillon.blocs.firstOrNull { it.id == focus }
    }

    /** Supprimée ici ou sur l'autre téléphone pendant qu'elle était ouverte. */
    data object Supprimee : EditionNoteUiState
}

/**
 * Une note ouverte, en blocs. Chaque changement est enregistré tout seul après une courte pause
 * et au départ de l'écran ; seul ce que l'utilisateur a changé s'écrit. Tant que rien n'attend
 * d'être enregistré, ce qui arrive de l'autre téléphone s'affiche aussitôt. Une note laissée vide
 * est supprimée en sortant.
 */
class EditionNoteViewModel(
    private val dependances: DependancesNotes,
    private val id: String,
    private val pause: Long = PAUSE_ENREGISTREMENT,
) : ViewModel() {
    private val _etat = MutableStateFlow<EditionNoteUiState>(EditionNoteUiState.Chargement)
    val etat: StateFlow<EditionNoteUiState> = _etat.asStateFlow()
    val nomAuteur: (String) -> String = dependances.nomAuteur
    val images: ImagesNotes? = dependances.images
    val vocaux: VocauxNotes? = dependances.vocaux
    private val depot = dependances.depot

    /** Le brouillon tel qu'il était au chargement ou au dernier enregistrement. */
    private var base: BrouillonNote? = null
    private var enregistrement: Job? = null

    /** Le bon code a été donné dans cet écran (ou la note y a été verrouillée) : elle reste ouverte. */
    private var deverrouillee = false

    private fun ouverte(b: BrouillonNote) = !b.verrouillee || deverrouillee

    private fun codeDisponible() = dependances.garde?.disponible == true

    init {
        viewModelScope.launch {
            combine(depot.document(id), depot.dossiers()) { d, ds -> d to ds }.collect { (document, dossiers) ->
                _etat.update { actuel ->
                    when {
                        document == null -> EditionNoteUiState.Supprimee
                        actuel is EditionNoteUiState.Pret && enregistrement?.isActive == true ->
                            actuel.copy(note = document.versNote(), dossiers = dossiers)
                        else -> {
                            val recu = document.versBrouillon()
                            val enCours = (actuel as? EditionNoteUiState.Pret)?.brouillon
                            // Garder l'écran tel quel si rien n'a changé en face, ou s'il reste des
                            // changements pas encore rangés : rien n'est écrasé.
                            val garder = enCours != null && (normaliser(enCours) != base || recu == base)
                            val brouillon = if (garder) enCours!! else avecZoneDEcriture(recu)
                            if (!garder) base = recu
                            (actuel as? EditionNoteUiState.Pret)?.copy(
                                brouillon = brouillon,
                                note = document.versNote(),
                                dossiers = dossiers,
                                ouverte = ouverte(brouillon),
                                codeDisponible = codeDisponible(),
                            ) ?: EditionNoteUiState.Pret(
                                brouillon,
                                document.versNote(),
                                dossiers,
                                ouverte = ouverte(brouillon),
                                codeDisponible = codeDisponible(),
                            )
                        }
                    }
                }
            }
        }
    }

    private fun pret() = _etat.value as? EditionNoteUiState.Pret

    private fun modifier(transformation: (BrouillonNote) -> BrouillonNote) {
        val actuel = pret() ?: return
        // Une note verrouillée pas encore ouverte ne s'écrit pas.
        if (!actuel.ouverte) return
        val nouveau = avecZoneDEcriture(transformation(actuel.brouillon))
        if (nouveau == actuel.brouillon) return
        _etat.value = actuel.copy(brouillon = nouveau, ouverte = ouverte(nouveau))
        enregistrement?.cancel()
        enregistrement = viewModelScope.launch {
            delay(pause)
            enregistrer()
        }
    }

    private fun modifierBloc(idBloc: String, transformation: (BlocVue) -> BlocVue) =
        modifier { b -> b.copy(blocs = b.blocs.map { if (it.id == idBloc) transformation(it) else it }) }

    fun changerTitre(titre: String) = modifier { it.copy(titre = titre) }
    fun changerCouleur(couleur: CouleurNote) = modifier { it.copy(couleur = couleur) }
    fun changerDossier(dossier: String?) = modifier { it.copy(dossier = dossier) }
    fun basculerEpingle() = modifier { it.copy(epinglee = !it.epinglee) }
    /**
     * Verrouille ou déverrouille la note. Verrouiller demande un code d'appli sur ce téléphone ;
     * la note reste ouverte dans cet écran jusqu'à ce qu'on le quitte.
     */
    fun basculerVerrou() {
        val actuel = pret() ?: return
        if (!actuel.ouverte) return
        if (!actuel.brouillon.verrouillee && !codeDisponible()) {
            _etat.value = actuel.copy(message = "Choisis d'abord un code dans Réglages", codeDisponible = false)
            return
        }
        deverrouillee = true
        modifier { it.copy(verrouillee = !it.verrouillee) }
    }

    /** Ouvre la note verrouillée si [code] est celui de l'appli. */
    fun ouvrir(code: String) {
        val garde = dependances.garde
        viewModelScope.launch {
            val bon = garde != null && garde.disponible && garde.essayer(code)
            if (bon) deverrouillee = true
            _etat.update { actuel ->
                (actuel as? EditionNoteUiState.Pret)?.copy(
                    ouverte = actuel.ouverte || bon,
                    message = if (bon) null else "Code faux",
                ) ?: actuel
            }
        }
    }

    /** Le texte d'un bloc a changé : ses mises en forme suivent. */
    fun changerTexte(idBloc: String, texte: String) = modifierBloc(idBloc) { it.copy(texte = it.texte.apresFrappe(texte)) }

    fun cocher(idBloc: String, cochee: Boolean) = modifierBloc(idBloc) { it.copy(cochee = cochee) }

    fun focaliser(idBloc: String, selection: IntRange) {
        val actuel = pret() ?: return
        if (actuel.focus != idBloc || actuel.selection != selection) _etat.value = actuel.copy(focus = idBloc, selection = selection)
    }

    /** Gras, italique... sur la sélection du bloc où se trouve le curseur. */
    fun basculerStyle(genre: String) {
        val actuel = pret() ?: return
        val bloc = actuel.blocFocus ?: return
        if (actuel.selection.isEmpty()) return
        modifierBloc(bloc.id) { it.copy(texte = it.texte.basculerStyle(genre, actuel.selection.first, actuel.selection.last + 1)) }
    }

    /** Titre, puce, numéro : sur le paragraphe du curseur ; la même forme une seconde fois revient à normal. */
    fun changerForme(forme: String) {
        val bloc = pret()?.blocFocus ?: return
        if (bloc.type != TypeBloc.PARAGRAPHE) return
        modifierBloc(bloc.id) { it.copy(forme = if (it.forme == forme) FormeParagraphe.NORMAL else forme) }
    }

    /**
     * Ajoute un bloc après celui du curseur (ou à la fin) et y met le curseur. Une case ajoutée
     * depuis une case vide la transforme plutôt que d'en ajouter une seconde.
     */
    fun ajouterBloc(type: String, apres: String? = pret()?.focus, piece: PieceJointe? = null): String? {
        pret() ?: return null
        val nouveau = BlocVue(UUID.randomUUID().toString(), type, piece = piece)
        modifier { b ->
            val rang = b.blocs.indexOfFirst { it.id == apres }
            val blocs = b.blocs.toMutableList()
            if (rang == -1) blocs.add(nouveau) else blocs.add(rang + 1, nouveau)
            b.copy(blocs = blocs)
        }
        _etat.update { (it as? EditionNoteUiState.Pret)?.copy(focus = nouveau.id, selection = IntRange.EMPTY) ?: it }
        return nouveau.id
    }

    /** Ajoute l'image choisie après le bloc du curseur, une fois compressée et chiffrée. */
    fun ajouterImage(uri: Uri, apres: () -> Unit = {}) {
        val images = images ?: return
        val ou = pret()?.focus
        _etat.update { (it as? EditionNoteUiState.Pret)?.copy(ajoutImage = true) ?: it }
        viewModelScope.launch {
            val piece = try {
                images.preparer(uri)
            } finally {
                apres()
            }
            _etat.update { (it as? EditionNoteUiState.Pret)?.copy(ajoutImage = false, message = if (piece == null) "Image illisible" else null) ?: it }
            if (piece != null) ajouterBloc(TypeBloc.IMAGE, apres = ou, piece = piece)
        }
    }

    /**
     * Enregistre un dessin : nouveau bloc après le curseur si [idBloc] est nul, sinon il remplace
     * le dessin de ce bloc (l'ancien sera supprimé du serveur).
     */
    fun enregistrerDessin(idBloc: String?, dessin: Dessin, png: ByteArray, largeur: Int, hauteur: Int) {
        val images = images ?: return
        val ou = pret()?.focus
        viewModelScope.launch {
            val piece = images.enregistrerDessin(dessin, png, largeur, hauteur)
            if (idBloc == null) {
                ajouterBloc(TypeBloc.DESSIN, apres = ou, piece = piece)
            } else {
                val ancienne = pret()?.brouillon?.blocs?.firstOrNull { it.id == idBloc }?.piece
                modifierBloc(idBloc) { it.copy(piece = piece) }
                ancienne?.let { images.oublier(it) }
            }
        }
    }

    /**
     * Termine l'enregistrement en cours et l'ajoute après le bloc du curseur. Le texte du vocal,
     * quand ce téléphone sait le tirer, s'ajoute ensuite au bloc.
     */
    fun ajouterVocal() {
        val vocaux = vocaux ?: return
        val actuel = pret() ?: return
        if (!actuel.ouverte) return vocaux.annuler()
        val ou = actuel.focus
        viewModelScope.launch {
            val piece = vocaux.terminer()
            if (piece == null) {
                _etat.update { (it as? EditionNoteUiState.Pret)?.copy(message = "Vocal trop court") ?: it }
                return@launch
            }
            val idBloc = ajouterBloc(TypeBloc.VOCAL, apres = ou, piece = piece) ?: return@launch
            val texte = vocaux.transcrire(piece)?.trim()
            if (!texte.isNullOrEmpty()) modifierBloc(idBloc) { it.copy(transcription = texte) }
        }
    }

    override fun onCleared() {
        vocaux?.arreter()
    }

    fun messageVu() =_etat.update { (it as? EditionNoteUiState.Pret)?.copy(message = null) ?: it }

    /** Passe le paragraphe du curseur en case, ou la case en paragraphe. */
    fun basculerCase() {
        val actuel = pret() ?: return
        val bloc = actuel.blocFocus
        when (bloc?.type) {
            TypeBloc.PARAGRAPHE, TypeBloc.CASE -> {
                // Un bloc ne change pas de type : un nouveau prend sa place, avec le même texte.
                val remplacant = BlocVue(
                    UUID.randomUUID().toString(),
                    if (bloc.type == TypeBloc.CASE) TypeBloc.PARAGRAPHE else TypeBloc.CASE,
                    texte = bloc.texte,
                )
                modifier { b -> b.copy(blocs = b.blocs.map { if (it.id == bloc.id) remplacant else it }) }
                _etat.update { (it as? EditionNoteUiState.Pret)?.copy(focus = remplacant.id) ?: it }
            }
            else -> ajouterBloc(TypeBloc.CASE)
        }
    }

    /** Entrée dans une case : une nouvelle case dessous ; dans une case vide : elle redevient paragraphe. */
    fun entreeDansCase(idBloc: String) {
        val bloc = pret()?.brouillon?.blocs?.firstOrNull { it.id == idBloc } ?: return
        if (bloc.texte.texte.isEmpty()) {
            focaliser(idBloc, IntRange.EMPTY)
            basculerCase()
        } else {
            ajouterBloc(TypeBloc.CASE, apres = idBloc)
        }
    }

    fun retirerBloc(idBloc: String) {
        val actuel = pret() ?: return
        val rang = actuel.brouillon.blocs.indexOfFirst { it.id == idBloc }
        modifier { b -> b.copy(blocs = b.blocs.filterNot { it.id == idBloc }) }
        val precedent = actuel.brouillon.blocs.getOrNull(rang - 1)?.id
        _etat.update { (it as? EditionNoteUiState.Pret)?.copy(focus = precedent) ?: it }
    }

    fun deplacer(idBloc: String, decalage: Int) = modifier { b ->
        val rang = b.blocs.indexOfFirst { it.id == idBloc }
        val cible = (rang + decalage).coerceIn(0, b.blocs.lastIndex)
        if (rang == -1 || cible == rang) b
        else b.copy(blocs = b.blocs.toMutableList().apply { add(cible, removeAt(rang)) })
    }

    /** Enregistre tout de suite, supprime la note si elle est restée vide, puis [ensuite]. */
    fun fermer(ensuite: () -> Unit) {
        enregistrement?.cancel()
        viewModelScope.launch {
            val pret = pret()
            if (pret != null && pret.ouverte) {
                if (pret.brouillon.vide) depot.supprimer(id) else enregistrer()
            }
            ensuite()
        }
    }

    fun supprimer(ensuite: () -> Unit) {
        if (pret()?.ouverte == false) return
        enregistrement?.cancel()
        viewModelScope.launch {
            depot.supprimer(id)
            ensuite()
        }
    }

    private suspend fun enregistrer() {
        val pret = pret() ?: return
        if (!pret.ouverte) return
        val depart = base ?: return
        val aGarder = normaliser(pret.brouillon)
        if (depot.document(id).first() != null) {
            depot.enregistrer(id, aGarder, depart)
            base = aGarder
        }
    }

    companion object {
        const val PAUSE_ENREGISTREMENT = 600L

        /**
         * Ce qui part vraiment : les cases vides restent seulement à l'écran le temps d'être
         * remplies, et le paragraphe vide du bas n'est qu'une zone où écrire.
         */
        internal fun normaliser(b: BrouillonNote): BrouillonNote {
            val blocs = b.blocs.filterNot { it.type == TypeBloc.CASE && it.vide && !it.cochee }
            val dernier = blocs.lastOrNull()
            return b.copy(blocs = if (dernier != null && dernier.type == TypeBloc.PARAGRAPHE && dernier.vide) blocs.dropLast(1) else blocs)
        }

        /** Comme dans Samsung Notes, on écrit directement sous le dernier bloc : un paragraphe vide l'attend. */
        internal fun avecZoneDEcriture(b: BrouillonNote): BrouillonNote {
            val dernier = b.blocs.lastOrNull()
            return if (dernier != null && dernier.type == TypeBloc.PARAGRAPHE && dernier.vide) b
            else b.copy(blocs = b.blocs + BlocVue(UUID.randomUUID().toString(), TypeBloc.PARAGRAPHE))
        }

        fun fabrique(dependances: DependancesNotes, id: String): ViewModelProvider.Factory = viewModelFactory {
            initializer { EditionNoteViewModel(dependances, id) }
        }
    }
}
