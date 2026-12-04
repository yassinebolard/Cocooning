package fr.agdc.cocooning.feature.notes

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.agdc.cocooning.core.notes.domaine.BlocVue
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.CocoIconButton
import fr.agdc.cocooning.designsystem.components.CocoTextField
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** « 01:05 » pour une minute cinq. */
internal fun dureeCourte(ms: Long): String {
    val secondes = (ms / 1000).coerceAtLeast(0)
    return "%02d:%02d".format(secondes / 60, secondes % 60)
}

/** « 1 minute 5 secondes », lu par TalkBack. */
internal fun dureeParlee(ms: Long): String {
    val secondes = (ms / 1000).coerceAtLeast(0)
    val m = secondes / 60
    val s = secondes % 60
    val minutes = if (m > 0) "$m minute${if (m > 1) "s" else ""} " else ""
    return "$minutes$s seconde${if (s > 1) "s" else ""}"
}

/**
 * Le micro de la barre d'outils : un toucher demande la permission au besoin puis démarre.
 * Pendant l'enregistrement, [BarreEnregistrement] remplace la barre.
 */
@Composable
internal fun BoutonMicro(vocaux: VocauxNotes, onDemarre: () -> Unit) {
    val context = LocalContext.current
    val demarrer = { if (vocaux.demarrer()) onDemarre() }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { accordee -> if (accordee) demarrer() }
    CocoIconButton(
        icone = CocoIcons.Micro,
        contentDescription = "Enregistrer un vocal",
        onClick = {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                demarrer()
            } else {
                permission.launch(Manifest.permission.RECORD_AUDIO)
            }
        },
    )
}

/** Pendant l'enregistrement : durée, niveau du micro, Annuler et Garder. */
@Composable
internal fun BarreEnregistrement(vocaux: VocauxNotes, onGarder: () -> Unit, onAnnuler: () -> Unit) {
    var duree by remember { mutableLongStateOf(0L) }
    var niveau by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(vocaux) {
        while (true) {
            duree = vocaux.duree
            niveau = vocaux.niveau().coerceIn(0f, 1f)
            delay(100)
        }
    }
    val scheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.Space2),
        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.Space2),
    ) {
        CocoIconButton(icone = CocoIcons.Fermer, contentDescription = "Annuler le vocal", onClick = onAnnuler)
        Icon(CocoIcons.Micro, contentDescription = null, tint = scheme.error)
        Text(
            dureeCourte(duree),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.clearAndSetSemantics { contentDescription = "Enregistrement en cours" },
        )
        // Le niveau du micro : une barre qui s'allonge avec la voix.
        Box(
            Modifier
                .weight(1f)
                .height(Dimens.Space2)
                .clip(CircleShape)
                .background(scheme.surfaceVariant)
                .clearAndSetSemantics { },
        ) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(0.05f + 0.95f * niveau).clip(CircleShape).background(scheme.primary))
        }
        CocoIconButton(icone = CocoIcons.Coche, contentDescription = "Garder le vocal", onClick = onGarder, tonal = true)
    }
}

/**
 * Un vocal dans la note : Lecture ou Pause, durée, et son texte dessous quand ce téléphone a pu
 * le tirer. Appui long (ou action TalkBack) pour le retirer.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BlocVocal(bloc: BlocVue, vocaux: VocauxNotes?, onRetirer: () -> Unit) {
    val piece = bloc.piece
    val rien = remember { MutableStateFlow<String?>(null) }
    val enLecture by (vocaux?.lecture ?: rien).collectAsStateWithLifecycle()
    val joue = piece != null && enLecture == piece.media
    val portee = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    val duree = piece?.dureeMs ?: 0L
    Box(Modifier.fillMaxWidth().padding(vertical = Dimens.Space2)) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .combinedClickable(onClick = {}, onLongClick = { menu = true })
                .semantics {
                    customActions = listOf(CustomAccessibilityAction("Retirer") { onRetirer(); true })
                },
        ) {
            Column(Modifier.padding(Dimens.Space2)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CocoIconButton(
                        icone = if (joue) CocoIcons.Pause else CocoIcons.Lecture,
                        contentDescription = if (joue) "Pause" else "Écouter le vocal",
                        onClick = {
                            when {
                                joue -> vocaux?.arreter()
                                vocaux != null && piece != null -> portee.launch { vocaux.lire(piece) }
                            }
                        },
                        enabled = vocaux != null && piece != null,
                        tonal = true,
                        modifier = Modifier.semantics { stateDescription = if (joue) "en lecture" else "à l'arrêt" },
                    )
                    Text(
                        "Vocal",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f).padding(horizontal = Dimens.Space3),
                    )
                    Text(
                        dureeCourte(duree),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .padding(end = Dimens.Space2)
                            .clearAndSetSemantics { contentDescription = dureeParlee(duree) },
                    )
                }
                if (bloc.transcription.isNotBlank()) {
                    Text(
                        bloc.transcription,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(start = Dimens.Space2, end = Dimens.Space2, bottom = Dimens.Space2),
                    )
                }
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text("Retirer") },
                leadingIcon = { Icon(CocoIcons.Corbeille, contentDescription = null) },
                onClick = { menu = false; onRetirer() },
            )
        }
    }
}

/**
 * Une note verrouillée pas encore ouverte : son titre, un cadenas et le code de l'appli. Sans
 * code sur ce téléphone, elle dit où en choisir un.
 */
@Composable
internal fun NoteFermee(etat: EditionNoteUiState.Pret, actions: ActionsNote, modifier: Modifier = Modifier) {
    var code by rememberSaveable { mutableStateOf("") }
    val ouvrir = {
        if (code.isNotEmpty()) actions.onOuvrir(code)
        code = ""
    }
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.Space2)) {
            CocoIconButton(icone = CocoIcons.Chevron, contentDescription = "Retour aux notes", onClick = actions.onFermer)
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.Space4),
            modifier = Modifier.fillMaxWidth().padding(Dimens.Space5),
        ) {
            Text(
                etat.brouillon.titre.ifBlank { "Note verrouillée" },
                style = MaterialTheme.typography.headlineSmall,
            )
            Icon(
                CocoIcons.Cadenas,
                contentDescription = "Verrouillée",
                modifier = Modifier.size(Dimens.MinTouchTarget),
            )
            if (etat.codeDisponible) {
                CocoTextField(
                    valeur = code,
                    onValeurChange = { saisi -> code = saisi.filter(Char::isDigit) },
                    libelle = "Code",
                    masque = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { ouvrir() }),
                    modifier = Modifier.fillMaxWidth(),
                )
                CocoButton(
                    texte = "Ouvrir",
                    icone = CocoIcons.Cadenas,
                    onClick = ouvrir,
                    enabled = code.isNotEmpty(),
                )
            } else {
                Text(
                    "Choisis un code dans Réglages pour ouvrir cette note",
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            etat.message?.let { message ->
                LaunchedEffect(message) {
                    delay(3000)
                    actions.onMessageVu()
                }
                Text(
                    message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
    }
}
