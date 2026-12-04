package fr.agdc.cocooning.feature.notes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import android.net.Uri
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.agdc.cocooning.core.notes.domaine.BlocVue
import fr.agdc.cocooning.core.notes.domaine.BrouillonNote
import fr.agdc.cocooning.core.notes.domaine.CouleurNote
import fr.agdc.cocooning.core.notes.domaine.Dessin
import fr.agdc.cocooning.core.notes.domaine.Dossier
import fr.agdc.cocooning.core.notes.domaine.FormeParagraphe
import fr.agdc.cocooning.core.notes.domaine.GenreStyle
import fr.agdc.cocooning.core.notes.domaine.TexteRiche
import fr.agdc.cocooning.core.notes.domaine.TypeBloc
import fr.agdc.cocooning.core.notes.domaine.aLeStyle
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.CocoButtonStyle
import fr.agdc.cocooning.designsystem.components.CocoIconButton
import fr.agdc.cocooning.designsystem.components.EmptyState
import fr.agdc.cocooning.designsystem.components.LoadingState
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import java.time.LocalDate

/** Une note ouverte, branchée à son [EditionNoteViewModel]. */
@Composable
fun NoteRoute(
    viewModel: EditionNoteViewModel,
    onRetour: () -> Unit,
    onAnnoncer: (String) -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
    onFondEcran: (Color?) -> Unit = {},
) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    val fermer = { viewModel.fermer(onRetour) }
    BackHandler(onBack = fermer)
    EcranNote(
        etat = etat,
        actions = ActionsNote(
            onFermer = fermer,
            onTitre = viewModel::changerTitre,
            onTexte = viewModel::changerTexte,
            onFocus = viewModel::focaliser,
            onCocher = viewModel::cocher,
            onEntreeCase = viewModel::entreeDansCase,
            onRetirerBloc = viewModel::retirerBloc,
            onDeplacer = viewModel::deplacer,
            onStyle = viewModel::basculerStyle,
            onForme = viewModel::changerForme,
            onCase = viewModel::basculerCase,
            onCouleur = viewModel::changerCouleur,
            onDossier = viewModel::changerDossier,
            onEpingle = viewModel::basculerEpingle,
            onImage = viewModel.images?.let { { uri, apres -> viewModel.ajouterImage(uri, apres) } },
            onMessageVu = viewModel::messageVu,
            onDessin = viewModel.images?.let { { id, dessin, png, l, h -> viewModel.enregistrerDessin(id, dessin, png, l, h) } },
            onVocal = viewModel.vocaux?.let { viewModel::ajouterVocal },
            onVerrou = viewModel::basculerVerrou,
            onOuvrir = viewModel::ouvrir,
            onSupprimer = {
                viewModel.supprimer {
                    onAnnoncer("Note mise à la corbeille.")
                    onRetour()
                }
            },
        ),
        nomAuteur = viewModel.nomAuteur,
        modifier = modifier,
        margeBas = margeBas,
        images = viewModel.images,
        vocaux = viewModel.vocaux,
        onFondEcran = onFondEcran,
    )
}

data class ActionsNote(
    val onFermer: () -> Unit = {},
    val onTitre: (String) -> Unit = {},
    val onTexte: (String, String) -> Unit = { _, _ -> },
    val onFocus: (String, IntRange) -> Unit = { _, _ -> },
    val onCocher: (String, Boolean) -> Unit = { _, _ -> },
    val onEntreeCase: (String) -> Unit = {},
    val onRetirerBloc: (String) -> Unit = {},
    val onDeplacer: (String, Int) -> Unit = { _, _ -> },
    val onStyle: (String) -> Unit = {},
    val onForme: (String) -> Unit = {},
    val onCase: () -> Unit = {},
    val onCouleur: (CouleurNote) -> Unit = {},
    val onDossier: (String?) -> Unit = {},
    val onEpingle: () -> Unit = {},
    /** Null quand les images ne sont pas branchées : le bouton photo n'apparaît pas. */
    val onImage: ((Uri, () -> Unit) -> Unit)? = null,
    val onMessageVu: () -> Unit = {},
    /** Enregistre un dessin (bloc nul : nouveau) ; null sans images branchées. */
    val onDessin: ((String?, Dessin, ByteArray, Int, Int) -> Unit)? = null,
    /** Garde l'enregistrement en cours dans la note ; null sans vocaux branchés : pas de micro. */
    val onVocal: (() -> Unit)? = null,
    val onVerrou: () -> Unit = {},
    /** Ouvre une note verrouillée avec ce code. */
    val onOuvrir: (String) -> Unit = {},
    val onSupprimer: () -> Unit = {},
)

@Composable
fun EcranNote(
    etat: EditionNoteUiState,
    actions: ActionsNote,
    nomAuteur: (String) -> String,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
    aujourdhui: LocalDate = remember { LocalDate.now() },
    images: ImagesNotes? = null,
    vocaux: VocauxNotes? = null,
    /**
     * Couleur du fond de la note ouverte, ou null : la coquille en teinte le fondu de la barre de
     * navigation flottante, pour que le bas de l'écran reste de la couleur de la note.
     */
    onFondEcran: (Color?) -> Unit = {},
) {
    when (etat) {
        EditionNoteUiState.Chargement -> LoadingState(modifier = modifier.padding(Dimens.Space5), lignes = 5)
        EditionNoteUiState.Supprimee -> Column(modifier.padding(Dimens.Space5)) {
            EmptyState(titre = "Note supprimée", message = "Elle n'est plus dans le carnet.", icone = CocoIcons.Corbeille)
            CocoButton(texte = "Retour", onClick = actions.onFermer, style = CocoButtonStyle.Tonal)
        }
        is EditionNoteUiState.Pret -> if (!etat.ouverte) {
            Surface(modifier = modifier.fillMaxSize()) {
                NoteFermee(etat, actions, Modifier.fillMaxSize().imePadding().padding(bottom = margeBas.calculateBottomPadding()))
            }
        } else {
            val fond = fondNote(etat.brouillon.couleur)
            DisposableEffect(fond) {
                onFondEcran(fond)
                onDispose { onFondEcran(null) }
            }
            // Le fond de la note va jusqu'en bas de l'écran, derrière la barre système. Le texte
            // défile derrière la barre d'outils flottante et la barre de navigation ; il laisse
            // sous son dernier bloc la hauteur de la barre d'outils plus margeBas.
            val densite = LocalDensity.current
            var hauteurOutils by remember { mutableIntStateOf(0) }
            val reserve = margeBas.calculateBottomPadding() + with(densite) { hauteurOutils.toDp() } + Dimens.Space2
            // Clavier ouvert : la zone de texte s'arrête au-dessus de la barre d'outils, pour que le
            // curseur ramené à l'écran (bringIntoView) ne finisse jamais caché sous elle.
            val clavierOuvert = WindowInsets.ime.getBottom(densite) > 0
            val defilement = rememberScrollState()
            Surface(color = fond, contentColor = texteNote(), modifier = modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize().imePadding()) {
                    BarreHaut(etat, actions)
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(bottom = if (clavierOuvert) reserve else 0.dp)
                                .verticalScroll(defilement)
                                .padding(bottom = if (clavierOuvert) 0.dp else reserve)
                                .padding(horizontal = Dimens.Space5),
                            verticalArrangement = Arrangement.spacedBy(Dimens.Space1),
                        ) {
                            ChampTitre(etat.brouillon.titre, actions.onTitre)
                            Blocs(etat, actions, images, vocaux)
                            if (etat.ajoutImage) Text("Ajout de l'image…", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = ligneAuteur(etat.note, nomAuteur, aujourdhui),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(vertical = Dimens.Space4),
                            )
                        }
                        Column(
                            Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(margeBas)
                                .onSizeChanged { hauteurOutils = it.height },
                        ) {
                            etat.message?.let { message ->
                                LaunchedEffect(message) {
                                    delay(3000)
                                    actions.onMessageVu()
                                }
                                Text(
                                    message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier
                                        .padding(horizontal = Dimens.Space5, vertical = Dimens.Space2)
                                        .background(fond.copy(alpha = 0.9f), MaterialTheme.shapes.small)
                                        .padding(horizontal = Dimens.Space2)
                                        .semantics { liveRegion = LiveRegionMode.Polite },
                                )
                            }
                            BarreOutils(etat, actions, vocaux, Modifier.padding(horizontal = Dimens.Space4))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BarreHaut(etat: EditionNoteUiState.Pret, actions: ActionsNote) {
    var menu by remember { mutableStateOf(false) }
    var choixCouleur by rememberSaveable { mutableStateOf(false) }
    var choixDossier by rememberSaveable { mutableStateOf(false) }
    var confirmer by rememberSaveable { mutableStateOf(false) }
    val b = etat.brouillon
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.Space2)) {
        CocoIconButton(icone = CocoIcons.Chevron, contentDescription = "Retour aux notes", onClick = actions.onFermer)
        Text(
            text = etat.dossiers.firstOrNull { it.id == b.dossier }?.nom ?: "Sans dossier",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.weight(1f),
        )
        CocoIconButton(
            icone = CocoIcons.Epingle,
            contentDescription = if (b.epinglee) "Désépingler" else "Épingler",
            onClick = actions.onEpingle,
            tonal = b.epinglee,
        )
        Box {
            CocoIconButton(icone = CocoIcons.Reglages, contentDescription = "Plus d'options", onClick = { menu = true })
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Couleur") }, leadingIcon = { Icon(CocoIcons.Pinceau, null) }, onClick = { menu = false; choixCouleur = true })
                DropdownMenuItem(text = { Text("Dossier") }, leadingIcon = { Icon(CocoIcons.Dossier, null) }, onClick = { menu = false; choixDossier = true })
                DropdownMenuItem(
                    text = { Text(if (b.verrouillee) "Déverrouiller" else "Verrouiller") },
                    leadingIcon = { Icon(CocoIcons.Cadenas, null) },
                    onClick = { menu = false; actions.onVerrou() },
                )
                DropdownMenuItem(text = { Text("Corbeille") }, leadingIcon = { Icon(CocoIcons.Corbeille, null) }, onClick = { menu = false; confirmer = true })
            }
        }
    }
    if (choixCouleur) {
        AlertDialog(
            onDismissRequest = { choixCouleur = false },
            title = { Text("Couleur") },
            text = { Palette(choisie = b.couleur, onChoisir = { actions.onCouleur(it); choixCouleur = false }) },
            confirmButton = { CocoButton(texte = "Fermer", style = CocoButtonStyle.Texte, onClick = { choixCouleur = false }) },
        )
    }
    if (choixDossier) {
        ChoixDossier(etat.dossiers, b.dossier, onChoisir = { actions.onDossier(it); choixDossier = false }, onFermer = { choixDossier = false })
    }
    if (confirmer) {
        AlertDialog(
            onDismissRequest = { confirmer = false },
            title = { Text("Mettre à la corbeille ?") },
            confirmButton = {
                CocoButton(texte = "Corbeille", style = CocoButtonStyle.Destructif, onClick = { confirmer = false; actions.onSupprimer() })
            },
            dismissButton = { CocoButton(texte = "Garder", style = CocoButtonStyle.Texte, onClick = { confirmer = false }) },
        )
    }
}

@Composable
private fun ChoixDossier(dossiers: List<Dossier>, actuel: String?, onChoisir: (String?) -> Unit, onFermer: () -> Unit) {
    AlertDialog(
        onDismissRequest = onFermer,
        title = { Text("Dossier") },
        text = {
            Column {
                (listOf<Dossier?>(null) + dossiers).forEach { d ->
                    val choisi = d?.id == actuel
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .sizeIn(minHeight = Dimens.MinTouchTarget)
                            .selectable(selected = choisi, role = Role.RadioButton, onClick = { onChoisir(d?.id) }),
                    ) {
                        Icon(if (choisi) CocoIcons.Coche else CocoIcons.Dossier, contentDescription = null)
                        Text(d?.nom ?: "Sans dossier", modifier = Modifier.padding(start = Dimens.Space3))
                    }
                }
            }
        },
        confirmButton = { CocoButton(texte = "Fermer", style = CocoButtonStyle.Texte, onClick = onFermer) },
    )
}

@Composable
private fun ChampTitre(titre: String, onTitre: (String) -> Unit) {
    val style = MaterialTheme.typography.headlineSmall.copy(color = texteNote())
    BasicTextField(
        value = titre,
        onValueChange = { onTitre(it.replace("\n", " ")) },
        textStyle = style,
        cursorBrush = SolidColor(texteNote()),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
        singleLine = false,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Dimens.Space3)
            .semantics { contentDescription = "Titre" },
        decorationBox = { champ ->
            Box {
                if (titre.isEmpty()) Text("Titre", style = style, color = texteNote().copy(alpha = 0.5f))
                champ()
            }
        },
    )
}

@Composable
private fun Blocs(etat: EditionNoteUiState.Pret, actions: ActionsNote, images: ImagesNotes?, vocaux: VocauxNotes?) {
    val blocs = etat.brouillon.blocs
    val demandeurs = remember { mutableMapOf<String, FocusRequester>() }
    var numero = 0
    blocs.forEachIndexed { rang, bloc ->
        numero = if (bloc.type == TypeBloc.PARAGRAPHE && bloc.forme == FormeParagraphe.NUMERO) numero + 1 else 0
        val demandeur = demandeurs.getOrPut(bloc.id) { FocusRequester() }
        when (bloc.type) {
            TypeBloc.PARAGRAPHE, TypeBloc.CASE -> BlocTexte(
                bloc = bloc,
                numero = numero,
                demandeur = demandeur,
                dernier = rang == blocs.lastIndex,
                actions = actions,
            )
            TypeBloc.IMAGE, TypeBloc.DESSIN -> BlocImage(
                bloc,
                images,
                onRetirer = { actions.onRetirerBloc(bloc.id) },
                onDessin = actions.onDessin?.let { enregistrer -> { d, png, l, h -> enregistrer(bloc.id, d, png, l, h) } },
            )
            TypeBloc.VOCAL -> BlocVocal(bloc, vocaux, onRetirer = { actions.onRetirerBloc(bloc.id) })
            else -> Unit
        }
    }
    // Le curseur suit le bloc choisi par le modèle (nouvelle case, bloc retiré...).
    LaunchedEffect(etat.focus) {
        etat.focus?.let { demandeurs[it] }?.let { runCatching { it.requestFocus() } }
    }
}

/** Un paragraphe ou une case : champ de texte avec ses styles, Entrée et Effacer gérés comme dans un éditeur. */
@Composable
private fun BlocTexte(bloc: BlocVue, numero: Int, demandeur: FocusRequester, dernier: Boolean, actions: ActionsNote) {
    val encre = texteNote()
    val base = MaterialTheme.typography.bodyLarge
    val style = when (bloc.forme.takeIf { bloc.type == TypeBloc.PARAGRAPHE }) {
        FormeParagraphe.TITRE1 -> MaterialTheme.typography.headlineSmall
        FormeParagraphe.TITRE2 -> MaterialTheme.typography.titleLarge
        else -> base
    }.copy(
        color = encre,
        textDecoration = if (bloc.type == TypeBloc.CASE && bloc.cochee) TextDecoration.LineThrough else null,
    )
    var valeur by remember(bloc.id) { mutableStateOf(TextFieldValue(bloc.texte.texte)) }
    val affichee = if (valeur.text == bloc.texte.texte) valeur
    else TextFieldValue(bloc.texte.texte, TextRange(minOf(valeur.selection.end, bloc.texte.texte.length)))
    val surligne = MaterialTheme.colorScheme.tertiaryContainer
    val transformation = remember(bloc.texte.styles, surligne) { StylesVisuels(bloc.texte, surligne) }
    val estCase = bloc.type == TypeBloc.CASE
    // Au focus, le défilement montre le haut du champ : pour un long paragraphe, la ligne touchée
    // peut alors finir sous le clavier. Une fois le clavier ouvert, on ramène le curseur à l'écran.
    val demandeurVue = remember { BringIntoViewRequester() }
    var miseEnPage by remember { mutableStateOf<TextLayoutResult?>(null) }
    var focalise by remember { mutableStateOf(false) }
    val selection by rememberUpdatedState(affichee.selection)
    val densite = LocalDensity.current
    val clavier = WindowInsets.ime
    LaunchedEffect(focalise) {
        if (!focalise) return@LaunchedEffect
        withTimeoutOrNull(DELAI_CLAVIER_MS) {
            var precedente = -1
            while (true) {
                val hauteur = clavier.getBottom(densite)
                if (hauteur > 0 && hauteur == precedente) break
                precedente = hauteur
                delay(PAS_CLAVIER_MS)
            }
        }
        val mise = miseEnPage ?: return@LaunchedEffect
        val curseur = mise.getCursorRect(selection.end.coerceIn(0, mise.layoutInput.text.length))
        val marge = curseur.height / 2
        demandeurVue.bringIntoView(curseur.copy(top = curseur.top - marge, bottom = curseur.bottom + marge))
    }
    Row(verticalAlignment = if (estCase) Alignment.CenterVertically else Alignment.Top, modifier = Modifier.fillMaxWidth()) {
        when {
            estCase -> Checkbox(checked = bloc.cochee, onCheckedChange = { actions.onCocher(bloc.id, it) }, modifier = Modifier.semantics { contentDescription = "Case" })
            bloc.forme == FormeParagraphe.PUCE -> Text("•", style = style, modifier = Modifier.width(Dimens.Space6))
            bloc.forme == FormeParagraphe.NUMERO -> Text("$numero.", style = style, modifier = Modifier.width(Dimens.Space6))
        }
        BasicTextField(
            value = affichee,
            onValueChange = { nouvelle ->
                if (estCase && nouvelle.text.contains('\n')) {
                    // Entrée dans une case : une case de plus (ou fin de liste si la case est vide).
                    actions.onEntreeCase(bloc.id)
                    return@BasicTextField
                }
                valeur = nouvelle
                if (nouvelle.text != bloc.texte.texte) actions.onTexte(bloc.id, nouvelle.text)
                val sel = nouvelle.selection
                actions.onFocus(bloc.id, if (sel.collapsed) IntRange.EMPTY else sel.min until sel.max)
            },
            textStyle = style,
            cursorBrush = SolidColor(encre),
            visualTransformation = transformation,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            onTextLayout = { miseEnPage = it },
            modifier = Modifier
                .weight(1f)
                .padding(vertical = Dimens.Space1)
                .bringIntoViewRequester(demandeurVue)
                .focusRequester(demandeur)
                .onFocusChanged {
                    focalise = it.isFocused
                    if (it.isFocused) actions.onFocus(bloc.id, IntRange.EMPTY)
                }
                .onPreviewKeyEvent { e ->
                    // Effacer dans un bloc vide le retire (sauf le dernier paragraphe, qui reste pour écrire).
                    val retirer = e.type == KeyEventType.KeyDown && e.key == Key.Backspace && valeur.text.isEmpty() &&
                        !(dernier && !estCase)
                    if (retirer) actions.onRetirerBloc(bloc.id)
                    retirer
                }
                .semantics {
                    contentDescription = if (estCase) "Élément de liste" else "Texte"
                    if (estCase) stateDescription = if (bloc.cochee) "coché" else "à faire"
                    if (bloc.forme == FormeParagraphe.TITRE1 || bloc.forme == FormeParagraphe.TITRE2) heading()
                },
        )
    }
}

/** Affiche les styles du bloc (gras, italique, souligné, barré, surligné) sans toucher au texte. */
private class StylesVisuels(private val riche: TexteRiche, private val surligne: Color) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val annote = buildAnnotatedString {
            append(text.text)
            riche.styles.forEach { s ->
                val debut = s.debut.coerceIn(0, text.length)
                val fin = s.fin.coerceIn(debut, text.length)
                if (debut == fin) return@forEach
                val span = when (s.genre) {
                    GenreStyle.GRAS -> SpanStyle(fontWeight = FontWeight.Bold)
                    GenreStyle.ITALIQUE -> SpanStyle(fontStyle = FontStyle.Italic)
                    GenreStyle.SOULIGNE -> SpanStyle(textDecoration = TextDecoration.Underline)
                    GenreStyle.BARRE -> SpanStyle(textDecoration = TextDecoration.LineThrough)
                    GenreStyle.SURLIGNE -> SpanStyle(background = surligne)
                    else -> null
                }
                if (span != null) addStyle(span, debut, fin)
            }
        }
        return TransformedText(annote, OffsetMapping.Identity)
    }

    override fun equals(other: Any?) = other is StylesVisuels && other.riche.styles == riche.styles && other.surligne == surligne

    override fun hashCode() = riche.styles.hashCode() * 31 + surligne.hashCode()
}

/** Barre au-dessus du clavier : Aa ouvre la mise en forme ; case ; texte ; outils des lots suivants. */
@Composable
private fun BarreOutils(etat: EditionNoteUiState.Pret, actions: ActionsNote, vocaux: VocauxNotes?, modifier: Modifier) {
    var forme by rememberSaveable { mutableStateOf(false) }
    var enregistre by remember { mutableStateOf(false) }
    // Quitter l'écran en plein enregistrement l'abandonne.
    DisposableEffect(vocaux) { onDispose { if (enregistre) vocaux?.annuler() } }
    val bloc = etat.blocFocus
    val sel = etat.selection
    val cocoon = CocooningTheme.cocoon
    // Barre d'outils flottante, dans le style de la barre de navigation : pilule `surface` surélevée.
    Surface(
        color = cocoon.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(Dimens.Space6 + Dimens.Space1),
        shadowElevation = Dimens.Elevation2,
        border = if (cocoon.sombre) BorderStroke(Dimens.Filet, cocoon.filet) else null,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Dimens.Space2, vertical = Dimens.Space1)) {
            val onVocal = actions.onVocal
            if (enregistre && vocaux != null && onVocal != null) {
                BarreEnregistrement(
                    vocaux = vocaux,
                    onGarder = { enregistre = false; onVocal() },
                    onAnnuler = { enregistre = false; vocaux.annuler() },
                )
                return@Column
            }
            if (forme) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.Space1),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Dimens.Space2),
                ) {
                    fun actif(genre: String) = bloc != null && !sel.isEmpty() && bloc.texte.aLeStyle(genre, sel.first, sel.last + 1)
                    Bascule("G", "Gras", actif(GenreStyle.GRAS), TextStyle(fontWeight = FontWeight.Bold)) { actions.onStyle(GenreStyle.GRAS) }
                    Bascule("I", "Italique", actif(GenreStyle.ITALIQUE), TextStyle(fontStyle = FontStyle.Italic)) { actions.onStyle(GenreStyle.ITALIQUE) }
                    Bascule("S", "Souligné", actif(GenreStyle.SOULIGNE), TextStyle(textDecoration = TextDecoration.Underline)) { actions.onStyle(GenreStyle.SOULIGNE) }
                    Bascule("B", "Barré", actif(GenreStyle.BARRE), TextStyle(textDecoration = TextDecoration.LineThrough)) { actions.onStyle(GenreStyle.BARRE) }
                    Bascule("Su", "Surligné", actif(GenreStyle.SURLIGNE), TextStyle(background = MaterialTheme.colorScheme.tertiaryContainer)) { actions.onStyle(GenreStyle.SURLIGNE) }
                    val f = bloc?.forme.takeIf { bloc?.type == TypeBloc.PARAGRAPHE }
                    Bascule("T1", "Grand titre", f == FormeParagraphe.TITRE1, TextStyle(fontWeight = FontWeight.Bold)) { actions.onForme(FormeParagraphe.TITRE1) }
                    Bascule("T2", "Petit titre", f == FormeParagraphe.TITRE2, TextStyle(fontWeight = FontWeight.SemiBold)) { actions.onForme(FormeParagraphe.TITRE2) }
                    Bascule("•", "Liste à puces", f == FormeParagraphe.PUCE, TextStyle()) { actions.onForme(FormeParagraphe.PUCE) }
                    Bascule("1.", "Liste numérotée", f == FormeParagraphe.NUMERO, TextStyle()) { actions.onForme(FormeParagraphe.NUMERO) }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Dimens.Space2),
            ) {
                CocoIconButton(icone = CocoIcons.MiseEnForme, contentDescription = if (forme) "Masquer la mise en forme" else "Mise en forme", onClick = { forme = !forme }, tonal = forme)
                CocoIconButton(
                    icone = CocoIcons.CaseACocher,
                    contentDescription = if (bloc?.type == TypeBloc.CASE) "Revenir au texte" else "Case à cocher",
                    onClick = actions.onCase,
                    tonal = bloc?.type == TypeBloc.CASE,
                )
                actions.onImage?.let { BoutonImage(onChoisie = it) }
                if (vocaux != null && actions.onVocal != null) BoutonMicro(vocaux, onDemarre = { enregistre = true })
                actions.onDessin?.let { enregistrer ->
                    var dessin by rememberSaveable { mutableStateOf(false) }
                    CocoIconButton(icone = CocoIcons.Pinceau, contentDescription = "Dessiner", onClick = { dessin = true })
                    if (dessin) {
                        EditeurDessin(
                            initial = Dessin(),
                            onValider = { d ->
                                dessin = false
                                if (d.traits.isNotEmpty()) rendrePng(d).let { (png, l, h) -> enregistrer(null, d, png, l, h) }
                            },
                            onFermer = { dessin = false },
                        )
                    }
                }
            }
        }
    }
}

/** Un bouton de mise en forme à deux états, lu « Gras, activé » par TalkBack. */
@Composable
private fun Bascule(texte: String, nom: String, actif: Boolean, apercu: TextStyle, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .sizeIn(minWidth = Dimens.MinTouchTarget, minHeight = Dimens.MinTouchTarget)
            .clip(MaterialTheme.shapes.medium)
            .background(if (actif) scheme.secondaryContainer else Color.Transparent)
            .toggleable(value = actif, role = Role.Switch, onValueChange = { onClick() })
            .semantics { contentDescription = nom },
    ) {
        Text(texte, style = MaterialTheme.typography.titleMedium.merge(apercu), color = if (actif) scheme.onSecondaryContainer else scheme.onSurface)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Palette(choisie: CouleurNote, onChoisir: (CouleurNote) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.Space2), verticalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
        CouleurNote.entries.forEach { c -> Pastille(couleur = c, choisie = c == choisie, onChoisir = { onChoisir(c) }) }
    }
}

/** Une teinte de la palette : disque de 48 dp, coche quand elle est choisie, nom lu par TalkBack. */
@Composable
internal fun Pastille(couleur: CouleurNote, choisie: Boolean, onChoisir: () -> Unit) {
    val contour = if (choisie) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(Dimens.MinTouchTarget)
            .clip(CircleShape)
            .background(fondNote(couleur))
            .border(if (choisie) Dimens.Space1 else Dimens.Filet, contour, CircleShape)
            .selectable(selected = choisie, role = Role.RadioButton, onClick = onChoisir)
            .semantics { contentDescription = couleur.libelle },
    ) {
        if (choisie) Icon(imageVector = CocoIcons.Coche, contentDescription = null, tint = texteNote())
    }
}

@CocoPreviews
@Composable
private fun EcranNotePreview() {
    CocooningTheme {
        val note = notesExemple.first()
        val brouillon = BrouillonNote(
            titre = "Courses",
            couleur = CouleurNote.Menthe,
            dossier = null,
            epinglee = true,
            verrouillee = false,
            blocs = listOf(
                BlocVue("p", TypeBloc.PARAGRAPHE, TexteRiche("Pour samedi")),
                BlocVue("a", TypeBloc.CASE, TexteRiche("Lait"), cochee = true),
                BlocVue("b", TypeBloc.CASE, TexteRiche("Œufs")),
            ),
        )
        EcranNote(etat = EditionNoteUiState.Pret(brouillon, note), actions = ActionsNote(), nomAuteur = { "toi" })
    }
}

/** Attente de la fin d'ouverture du clavier avant de ramener le curseur à l'écran. */
private const val DELAI_CLAVIER_MS = 1500L
private const val PAS_CLAVIER_MS = 80L
