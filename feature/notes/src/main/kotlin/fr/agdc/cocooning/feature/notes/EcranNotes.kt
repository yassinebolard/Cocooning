package fr.agdc.cocooning.feature.notes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.agdc.cocooning.core.notes.domaine.Case
import fr.agdc.cocooning.core.notes.domaine.CategorieNote
import fr.agdc.cocooning.core.notes.domaine.CouleurNote
import fr.agdc.cocooning.core.notes.domaine.Dossier
import fr.agdc.cocooning.core.notes.domaine.Note
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoAide
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.CocoButtonStyle
import fr.agdc.cocooning.designsystem.components.CocoFilterChip
import fr.agdc.cocooning.designsystem.components.CocoIconButton
import fr.agdc.cocooning.designsystem.components.CocoTextField
import fr.agdc.cocooning.designsystem.components.EmptyState
import fr.agdc.cocooning.designsystem.components.ErrorState
import fr.agdc.cocooning.designsystem.components.LoadingState
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import java.time.LocalDate

/** Onglet Notes, branché à son [ListeNotesViewModel]. */
@Composable
fun NotesRoute(
    viewModel: ListeNotesViewModel,
    onOuvrir: (String) -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    EcranNotes(
        etat = etat,
        actions = ActionsNotes(
            onCreer = { genre -> viewModel.creer(onOuvrir, genre) },
            onOuvrir = onOuvrir,
            onRechercher = viewModel::rechercher,
            onDossier = viewModel::choisirDossier,
            onCorbeille = viewModel::voirCorbeille,
            onGrille = viewModel::basculerGrille,
            onTrier = viewModel::trier,
            onCreerDossier = viewModel::creerDossier,
            onModifierDossier = viewModel::modifierDossier,
            onSupprimerDossier = viewModel::supprimerDossier,
            onRestaurer = viewModel::restaurer,
            onSupprimerDefinitivement = viewModel::supprimerDefinitivement,
            onViderCorbeille = viewModel::viderCorbeille,
        ),
        nomAuteur = viewModel.nomAuteur,
        modifier = modifier,
        margeBas = margeBas,
        vignette = { note -> VignetteNote(viewModel.images, note) },
    )
}

/** La première image de la note, en haut de sa carte. */
@Composable
private fun VignetteNote(images: ImagesNotes?, note: Note) {
    val image = rememberImage(images, note.vignette, COTE_VIGNETTE) ?: return
    Image(
        bitmap = image,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio((image.width.toFloat() / image.height).coerceIn(0.75f, 2f))
            .clip(MaterialTheme.shapes.medium),
    )
}

data class ActionsNotes(
    val onCreer: (CreationRapide) -> Unit = {},
    val onOuvrir: (String) -> Unit = {},
    val onRechercher: (String) -> Unit = {},
    val onDossier: (String?) -> Unit = {},
    val onCorbeille: () -> Unit = {},
    val onGrille: () -> Unit = {},
    val onTrier: (TriNotes) -> Unit = {},
    val onCreerDossier: (String, CouleurNote) -> Unit = { _, _ -> },
    val onModifierDossier: (String, String, CouleurNote) -> Unit = { _, _, _ -> },
    val onSupprimerDossier: (String) -> Unit = {},
    val onRestaurer: (String) -> Unit = {},
    val onSupprimerDefinitivement: (String) -> Unit = {},
    val onViderCorbeille: () -> Unit = {},
)

/** Dossier en cours de création (id nul) ou de modification. */
private data class DossierEdite(val id: String?, val nom: String, val couleur: CouleurNote)

@Composable
fun EcranNotes(
    etat: ListeNotesUiState,
    actions: ActionsNotes,
    nomAuteur: (String) -> String,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
    aujourdhui: LocalDate = remember { LocalDate.now() },
    vignette: @Composable (Note) -> Unit = {},
) {
    var dossierEdite by remember { mutableStateOf<DossierEdite?>(null) }
    var noteJetee by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmerVider by rememberSaveable { mutableStateOf(false) }
    // À 200 % de texte, une seule colonne : les cartes restent lisibles.
    val grandTexte = LocalDensity.current.fontScale >= 1.5f
    val colonnes = if ((etat as? ListeNotesUiState.Pret)?.grille != false && !grandTexte) 2 else 1
    val marges = PaddingValues(
        start = Dimens.Space5,
        end = Dimens.Space5,
        top = Dimens.Space6,
        // Comme le Cycle : la grille défile derrière la barre flottante et s'arrête juste au-dessus.
        // Pas de réserve pour le bouton « Nouvelle note » : elle laissait un grand vide sous la
        // dernière note, si bien que rien ne passait jamais sous la barre en bas de liste.
        bottom = Dimens.Space6 + margeBas.calculateBottomPadding(),
    )
    Box(modifier.fillMaxSize()) {
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(colonnes),
            contentPadding = marges,
            verticalItemSpacing = Dimens.Space3,
            horizontalArrangement = Arrangement.spacedBy(Dimens.Space3),
            modifier = Modifier.fillMaxSize(),
        ) {
            plein("entete") { Entete(etat, actions) }
            when (etat) {
                ListeNotesUiState.Chargement -> plein("chargement") { LoadingState(lignes = 4) }
                ListeNotesUiState.Erreur -> plein("erreur") { ErrorState(message = "Les notes n'ont pas pu être lues.") }
                is ListeNotesUiState.Pret -> contenu(
                    etat,
                    actions,
                    nomAuteur,
                    aujourdhui,
                    vignette,
                    onEditerDossier = { d -> dossierEdite = DossierEdite(d?.id, d?.nom.orEmpty(), d?.couleur ?: CouleurNote.Lavande) },
                    onJetee = { noteJetee = it },
                    onVider = { confirmerVider = true },
                )
            }
        }
        if ((etat as? ListeNotesUiState.Pret)?.corbeille != true) {
            BoutonCreer(
                onCreer = actions.onCreer,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = Dimens.Space5, bottom = Dimens.Space5 + margeBas.calculateBottomPadding()),
            )
        }
    }

    dossierEdite?.let { edite ->
        DialogueDossier(
            edite = edite,
            onChanger = { dossierEdite = it },
            onFermer = { dossierEdite = null },
            onValider = {
                if (edite.id == null) actions.onCreerDossier(edite.nom, edite.couleur) else actions.onModifierDossier(edite.id, edite.nom, edite.couleur)
                dossierEdite = null
            },
            onSupprimer = edite.id?.let { id -> { actions.onSupprimerDossier(id); dossierEdite = null } },
        )
    }
    noteJetee?.let { id ->
        AlertDialog(
            onDismissRequest = { noteJetee = null },
            title = { Text("Restaurer ou supprimer ?") },
            confirmButton = {
                CocoButton(texte = "Restaurer", icone = CocoIcons.Restaurer, onClick = { actions.onRestaurer(id); noteJetee = null })
            },
            dismissButton = {
                CocoButton(
                    texte = "Supprimer",
                    style = CocoButtonStyle.Destructif,
                    onClick = { actions.onSupprimerDefinitivement(id); noteJetee = null },
                    modifier = Modifier.semantics { contentDescription = "Supprimer pour de bon" },
                )
            },
        )
    }
    if (confirmerVider) {
        AlertDialog(
            onDismissRequest = { confirmerVider = false },
            title = { Text("Vider la corbeille ?") },
            // Irréversible et partagé : une ligne courte le dit.
            text = { Text("Pour de bon, sur les deux téléphones.") },
            confirmButton = {
                CocoButton(texte = "Vider", style = CocoButtonStyle.Destructif, onClick = { actions.onViderCorbeille(); confirmerVider = false })
            },
            dismissButton = { CocoButton(texte = "Garder", style = CocoButtonStyle.Texte, onClick = { confirmerVider = false }) },
        )
    }
}

private fun LazyStaggeredGridScope.plein(cle: String, contenu: @Composable () -> Unit) =
    item(key = cle, span = StaggeredGridItemSpan.FullLine) { contenu() }

@Composable
private fun Entete(etat: ListeNotesUiState, actions: ActionsNotes) {
    val pret = etat as? ListeNotesUiState.Pret
    var menuTri by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        val titre = if (pret?.corbeille == true) "Corbeille" else "Notes"
        Text(
            text = titre,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
        CocoAide(titre, if (pret?.corbeille == true) AIDE_CORBEILLE else AIDE_NOTES)
        if (pret != null) {
            Box {
                CocoIconButton(icone = CocoIcons.Tri, contentDescription = "Trier : ${pret.filtres.tri.libelle}", onClick = { menuTri = true })
                DropdownMenu(expanded = menuTri, onDismissRequest = { menuTri = false }) {
                    TriNotes.entries.forEach { tri ->
                        DropdownMenuItem(
                            text = { Text(tri.libelle) },
                            leadingIcon = if (tri == pret.filtres.tri) ({ Icon(CocoIcons.Coche, contentDescription = null) }) else null,
                            onClick = { actions.onTrier(tri); menuTri = false },
                        )
                    }
                }
            }
            CocoIconButton(
                icone = if (pret.grille) CocoIcons.Liste else CocoIcons.Grille,
                contentDescription = if (pret.grille) "Afficher en liste" else "Afficher en grille",
                onClick = actions.onGrille,
            )
        }
    }
}

private fun LazyStaggeredGridScope.contenu(
    etat: ListeNotesUiState.Pret,
    actions: ActionsNotes,
    nomAuteur: (String) -> String,
    aujourdhui: LocalDate,
    vignette: @Composable (Note) -> Unit,
    onEditerDossier: (Dossier?) -> Unit,
    onJetee: (String) -> Unit,
    onVider: () -> Unit,
) {
    if (!etat.corbeille) {
        plein("recherche") {
            CocoTextField(
                valeur = etat.filtres.recherche,
                onValeurChange = actions.onRechercher,
                libelle = "Rechercher",
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    plein("dossiers") { BarreDossiers(etat, actions, onEditerDossier) }
    if (etat.corbeille) {
        plein("corbeille-info") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "🕒 Gardées 30 jours",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .clearAndSetSemantics { contentDescription = "Gardées 30 jours. Touche une note pour la restaurer." },
                )
                if (etat.notes.isNotEmpty()) CocoButton(texte = "Vider", style = CocoButtonStyle.Texte, onClick = onVider)
            }
        }
    }
    if (etat.notes.isEmpty()) {
        plein("vide") {
            when {
                etat.corbeille -> EmptyState(titre = "Corbeille vide", message = "Rien à restaurer.", icone = CocoIcons.Corbeille)
                etat.total == 0 -> EmptyState(titre = "Aucune note", message = "Touche + pour commencer.", icone = CocoIcons.Note)
                else -> EmptyState(titre = "Rien ici", message = "Essaie un autre mot.", icone = CocoIcons.Recherche)
            }
        }
        return
    }
    val dossiers = etat.dossiers.associateBy { it.id }
    section("📌 Épinglées", etat.epinglees, dossiers, nomAuteur, aujourdhui, vignette, actions.onOuvrir)
    section(
        if (etat.epinglees.isEmpty()) null else "Autres",
        etat.autres,
        dossiers,
        nomAuteur,
        aujourdhui,
        vignette,
        if (etat.corbeille) onJetee else actions.onOuvrir,
    )
}

private fun LazyStaggeredGridScope.section(
    titre: String?,
    notes: List<Note>,
    dossiers: Map<String, Dossier>,
    nomAuteur: (String) -> String,
    aujourdhui: LocalDate,
    vignette: @Composable (Note) -> Unit,
    onOuvrir: (String) -> Unit,
) {
    if (notes.isEmpty()) return
    if (titre != null) {
        plein("titre-$titre") {
            Text(
                text = titre,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier
                    .padding(top = Dimens.Space2)
                    .clearAndSetSemantics {
                        contentDescription = titre.removePrefix("📌 ")
                        heading()
                    },
            )
        }
    }
    items(notes, key = { it.id }) { note ->
        CarteNote(
            note = note,
            nomDossier = note.dossier?.let { dossiers[it]?.nom },
            ligneAuteur = ligneAuteur(note, nomAuteur, aujourdhui),
            ligneCourte = ligneAuteurCourte(note, nomAuteur, aujourdhui),
            onOuvrir = { onOuvrir(note.id) },
            vignette = { vignette(note) },
        )
    }
}

/** Dossiers en pastilles : Toutes, chaque dossier (crayon : modifier le dossier choisi), nouveau dossier, corbeille. */
@Composable
private fun BarreDossiers(etat: ListeNotesUiState.Pret, actions: ActionsNotes, onEditer: (Dossier?) -> Unit) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(Dimens.Space2),
        modifier = Modifier.semantics { contentDescription = "Dossiers" },
    ) {
        item { CocoFilterChip(libelle = "Toutes", choisi = !etat.corbeille && etat.filtres.dossier == null, onClick = { actions.onDossier(null) }) }
        items(etat.dossiers, key = { it.id }) { dossier ->
            CocoFilterChip(
                libelle = dossier.nom,
                choisi = !etat.corbeille && etat.filtres.dossier == dossier.id,
                onClick = { actions.onDossier(dossier.id) },
            )
        }
        val choisi = etat.dossiers.firstOrNull { it.id == etat.filtres.dossier }.takeUnless { etat.corbeille }
        if (choisi != null) {
            item { CocoIconButton(icone = CocoIcons.Crayon, contentDescription = "Modifier le dossier ${choisi.nom}", onClick = { onEditer(choisi) }) }
        }
        item {
            CocoIconButton(icone = CocoIcons.Plus, contentDescription = "Nouveau dossier", onClick = { onEditer(null) })
        }
        item {
            CocoFilterChip(
                libelle = if (etat.nombreCorbeille > 0) "Corbeille (${etat.nombreCorbeille})" else "Corbeille",
                choisi = etat.corbeille,
                onClick = actions.onCorbeille,
            )
        }
    }
}

/** Bouton + : une note ; appui long : choisir note ou liste (aussi proposé à TalkBack). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BoutonCreer(onCreer: (CreationRapide) -> Unit, modifier: Modifier = Modifier) {
    var menu by remember { mutableStateOf(false) }
    Box(modifier) {
        Surface(
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = MaterialTheme.shapes.large,
            shadowElevation = Dimens.Space1,
            modifier = Modifier
                .combinedClickable(onClick = { onCreer(CreationRapide.Note) }, onLongClick = { menu = true })
                .clearAndSetSemantics {
                    contentDescription = "Nouvelle note"
                    role = Role.Button
                    onClick { onCreer(CreationRapide.Note); true }
                    onLongClick(label = "choisir note ou liste") { menu = true; true }
                    customActions = listOf(CustomAccessibilityAction("Nouvelle liste") { onCreer(CreationRapide.Liste); true })
                },
        ) {
            Icon(CocoIcons.Plus, contentDescription = null, modifier = Modifier.padding(Dimens.Space4))
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text("Note") },
                leadingIcon = { Icon(CocoIcons.Note, contentDescription = null) },
                onClick = { menu = false; onCreer(CreationRapide.Note) },
            )
            DropdownMenuItem(
                text = { Text("Liste") },
                leadingIcon = { Icon(CocoIcons.CaseACocher, contentDescription = null) },
                onClick = { menu = false; onCreer(CreationRapide.Liste) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DialogueDossier(
    edite: DossierEdite,
    onChanger: (DossierEdite) -> Unit,
    onFermer: () -> Unit,
    onValider: () -> Unit,
    onSupprimer: (() -> Unit)?,
) {
    AlertDialog(
        onDismissRequest = onFermer,
        title = { Text(if (edite.id == null) "Nouveau dossier" else "Dossier") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
                CocoTextField(
                    valeur = edite.nom,
                    onValeurChange = { onChanger(edite.copy(nom = it)) },
                    libelle = "Nom",
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.Space2), verticalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
                    CouleurNote.entries.forEach { couleur ->
                        Pastille(couleur = couleur, choisie = couleur == edite.couleur, onChoisir = { onChanger(edite.copy(couleur = couleur)) })
                    }
                }
                if (onSupprimer != null) {
                    CocoButton(texte = "Supprimer le dossier", style = CocoButtonStyle.Texte, icone = CocoIcons.Corbeille, onClick = onSupprimer)
                }
            }
        },
        confirmButton = { CocoButton(texte = "OK", onClick = onValider, enabled = edite.nom.isNotBlank()) },
        dismissButton = { CocoButton(texte = "Annuler", style = CocoButtonStyle.Texte, onClick = onFermer) },
    )
}

/**
 * Une note dans la liste : sa couleur en fond, et tout ce qu'elle dit lu d'un bloc par TalkBack.
 * Une note verrouillée ne montre que son titre.
 */
@Composable
fun CarteNote(
    note: Note,
    ligneAuteur: String,
    onOuvrir: () -> Unit,
    modifier: Modifier = Modifier,
    nomDossier: String? = null,
    vignette: @Composable () -> Unit = {},
    /** Ce qui s'affiche sous la note, « ✏️ toi · 10:42 » ; [ligneAuteur] reste pour TalkBack. */
    ligneCourte: String = ligneAuteur,
) {
    val encre = texteNote()
    val titre = note.titre.ifBlank { "Sans titre" }
    val cases = if (note.verrouillee) null else resumeCases(note)
    val extras = listOfNotNull(
        "${note.nombreDessins} dessin${if (note.nombreDessins > 1) "s" else ""}".takeIf { note.nombreDessins > 0 },
        "${note.nombreVocaux} vocal${if (note.nombreVocaux > 1) "s" else ""}".takeIf { note.nombreVocaux > 0 },
    ).takeUnless { note.verrouillee }.orEmpty()
    // À l'écran, en emoji et chiffre ; TalkBack lit [extras] en mots.
    val extrasCourts = listOfNotNull(
        "🎨 ${note.nombreDessins}".takeIf { note.nombreDessins > 0 },
        "🎤 ${note.nombreVocaux}".takeIf { note.nombreVocaux > 0 },
    ).takeUnless { note.verrouillee }.orEmpty()
    val description = listOfNotNull(
        "Note $titre",
        nomDossier?.let { "dossier $it" },
        "couleur ${note.couleur.libelle}",
        "épinglée".takeIf { note.epinglee },
        "verrouillée".takeIf { note.verrouillee },
        "avec image".takeIf { note.vignette != null && !note.verrouillee },
        note.apercu.takeIf { it.isNotBlank() && !note.verrouillee }?.take(140),
        cases,
        extras.joinToString(", ").takeIf { it.isNotEmpty() },
        ligneAuteur,
    ).joinToString(", ")
    Surface(
        color = fondNote(note.couleur),
        contentColor = encre,
        shape = MaterialTheme.shapes.large,
        border = if (note.couleur == CouleurNote.Nuage) BorderStroke(Dimens.Filet, MaterialTheme.colorScheme.outlineVariant) else null,
        onClick = onOuvrir,
        modifier = modifier
            .fillMaxWidth()
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                onClick(label = "ouvrir") { onOuvrir(); true }
            },
    ) {
        Column(modifier = Modifier.padding(Dimens.Space4), verticalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.Space1)) {
                if (note.epinglee) Icon(CocoIcons.Epingle, contentDescription = null, tint = encre)
                if (note.verrouillee) Icon(CocoIcons.Cadenas, contentDescription = null, tint = encre)
                Text(text = titre, style = MaterialTheme.typography.titleMedium, color = encre, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (!note.verrouillee) {
                vignette()
                if (note.apercu.isNotBlank()) {
                    Text(text = note.apercu, style = MaterialTheme.typography.bodyMedium, color = encre, maxLines = 6, overflow = TextOverflow.Ellipsis)
                }
                note.cases.filter { it.texte.isNotBlank() }.take(4).forEach { case ->
                    Text(
                        text = (if (case.cochee) "☑ " else "☐ ") + case.texte,
                        style = MaterialTheme.typography.bodyMedium,
                        color = encre,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (extrasCourts.isNotEmpty()) Text(text = extrasCourts.joinToString("  "), style = MaterialTheme.typography.bodySmall, color = encre)
            }
            nomDossier?.let { Text(text = "📁 $it", style = MaterialTheme.typography.labelLarge, color = encre) }
            Text(text = ligneCourte, style = MaterialTheme.typography.bodySmall, color = encre)
        }
    }
}

internal val AIDE_NOTES = listOf(
    "Les notes sont partagées : vous les voyez et les modifiez tous les deux.",
    "Touche + pour une note, appui long pour choisir une liste à cocher.",
    "Les pastilles du haut filtrent par dossier ; le crayon modifie le dossier choisi.",
    "Une note verrouillée ne montre que son titre, et s'ouvre avec ton code.",
)

internal val AIDE_CORBEILLE = listOf(
    "Les notes jetées restent 30 jours dans la corbeille, pour vous deux.",
    "Touche une note pour la restaurer ou la supprimer pour de bon.",
    "« Vider » les supprime toutes, sur les deux téléphones.",
)

internal val notesExemple = listOf(
    Note(
        id = "1",
        titre = "Courses",
        texte = "",
        couleur = CouleurNote.Menthe,
        categorie = CategorieNote.Courses,
        epinglee = true,
        cases = listOf(Case("a", "Lait", true), Case("b", "Œufs", false), Case("c", "Café", false)),
        modifieePar = "moi",
        modifieeLe = System.currentTimeMillis(),
    ),
    Note(
        id = "2",
        titre = "Idées de week-end",
        texte = "Annecy, marché de Noël, rando au Salève",
        couleur = CouleurNote.Lavande,
        categorie = CategorieNote.Sorties,
        epinglee = false,
        cases = emptyList(),
        modifieePar = "partenaire",
        modifieeLe = System.currentTimeMillis() - 86_400_000,
    ),
)

@CocoPreviews
@Composable
private fun EcranNotesPreview() {
    CocooningTheme {
        EcranNotes(
            etat = ListeNotesUiState.Pret(notesExemple, FiltresNotes(), notesExemple.size, listOf(Dossier("d", "Courses", CouleurNote.Sauge, 0.0))),
            actions = ActionsNotes(),
            nomAuteur = { if (it == "moi") "toi" else "Myla" },
        )
    }
}
