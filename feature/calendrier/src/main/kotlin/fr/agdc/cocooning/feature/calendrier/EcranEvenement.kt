package fr.agdc.cocooning.feature.calendrier

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.agdc.cocooning.core.agenda.domaine.CouleurEvenement
import fr.agdc.cocooning.core.agenda.domaine.FormatsAgenda
import fr.agdc.cocooning.core.agenda.domaine.Frequence
import fr.agdc.cocooning.core.agenda.domaine.Participants
import fr.agdc.cocooning.core.agenda.domaine.Rappel
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoAide
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.CocoButtonStyle
import fr.agdc.cocooning.designsystem.components.CocoFilterChip
import fr.agdc.cocooning.designsystem.components.CocoIconButton
import fr.agdc.cocooning.designsystem.components.CocoLigneInterrupteur
import fr.agdc.cocooning.designsystem.components.CocoTextField
import fr.agdc.cocooning.designsystem.components.EmptyState
import fr.agdc.cocooning.designsystem.components.LoadingState
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/** Création ou modification d'un évènement, branchée à son [EvenementViewModel]. */
@Composable
fun EvenementRoute(
    viewModel: EvenementViewModel,
    onRetour: () -> Unit,
    onAnnoncer: (String) -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    val supprime by viewModel.supprime.collectAsStateWithLifecycle()
    val enCours by viewModel.enCours.collectAsStateWithLifecycle()
    EcranEvenement(
        etat = if (supprime) EvenementUiState.Supprime else etat,
        enCours = enCours,
        onModifier = viewModel::modifier,
        onEnregistrer = {
            viewModel.enregistrer { message ->
                onAnnoncer(message)
                onRetour()
            }
        },
        onSupprimer = {
            viewModel.supprimer {
                onAnnoncer("Évènement supprimé.")
                onRetour()
            }
        },
        onFermer = onRetour,
        modifier = modifier,
        margeBas = margeBas,
    )
}

private enum class Choix { DateDebut, HeureDebut, DateFin, HeureFin }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EcranEvenement(
    etat: EvenementUiState,
    enCours: Boolean,
    onModifier: ((SaisieEvenement) -> SaisieEvenement) -> Unit,
    onEnregistrer: () -> Unit,
    onSupprimer: () -> Unit,
    onFermer: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    var confirmer by rememberSaveable { mutableStateOf(false) }
    var choix by rememberSaveable { mutableStateOf<Choix?>(null) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(margeBas)
            .padding(horizontal = Dimens.Space5, vertical = Dimens.Space6),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space4),
    ) {
        val nouveau = (etat as? EvenementUiState.Pret)?.nouveau ?: false
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
            CocoIconButton(icone = CocoIcons.Fermer, contentDescription = "Fermer sans enregistrer", onClick = onFermer)
            Text(
                text = if (nouveau) "Nouvel évènement" else "Évènement",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            CocoAide(titre = "Évènement", paragraphes = AIDE_EVENEMENT)
        }
        when (etat) {
            EvenementUiState.Chargement -> LoadingState(lignes = 6)
            EvenementUiState.Supprime -> EmptyState(
                titre = "Évènement supprimé",
                message = "Supprimé sur l'autre téléphone, peut-être.",
                icone = CocoIcons.Agenda,
                action = { CocoButton(texte = "Revenir", onClick = onFermer) },
            )
            is EvenementUiState.Pret -> Formulaire(
                etat = etat,
                enCours = enCours,
                onModifier = onModifier,
                onChoisir = { choix = it },
                onEnregistrer = onEnregistrer,
                onSupprimer = { confirmer = true },
            )
        }
    }

    val saisie = (etat as? EvenementUiState.Pret)?.saisie
    if (saisie != null) {
        when (choix) {
            Choix.DateDebut -> ChoixDate(saisie.premierJour, onFermer = { choix = null }) { jour -> onModifier { it.avecDebut(jour, it.heureDebut) } }
            Choix.DateFin -> ChoixDate(saisie.dernierJour, onFermer = { choix = null }) { jour -> onModifier { it.copy(dernierJour = jour) } }
            Choix.HeureDebut -> ChoixHeure(saisie.heureDebut, onFermer = { choix = null }) { h -> onModifier { it.avecDebut(it.premierJour, h) } }
            Choix.HeureFin -> ChoixHeure(saisie.heureFin, onFermer = { choix = null }) { h -> onModifier { it.copy(heureFin = h) } }
            null -> Unit
        }
    }

    if (confirmer) {
        AlertDialog(
            onDismissRequest = { confirmer = false },
            // Le titre dit à lui seul que l'autre téléphone est touché aussi.
            title = { Text(if (saisie?.prive == true) "Supprimer cet évènement ?" else "Supprimer pour vous deux ?") },
            confirmButton = {
                CocoButton(
                    texte = "Supprimer",
                    onClick = {
                        confirmer = false
                        onSupprimer()
                    },
                    style = CocoButtonStyle.Destructif,
                )
            },
            dismissButton = { CocoButton(texte = "Garder", onClick = { confirmer = false }, style = CocoButtonStyle.Texte) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Formulaire(
    etat: EvenementUiState.Pret,
    enCours: Boolean,
    onModifier: ((SaisieEvenement) -> SaisieEvenement) -> Unit,
    onChoisir: (Choix) -> Unit,
    onEnregistrer: () -> Unit,
    onSupprimer: () -> Unit,
) {
    val s = etat.saisie
    CocoTextField(
        valeur = s.titre,
        onValeurChange = { t -> onModifier { it.copy(titre = t) } },
        libelle = "Titre",
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth(),
    )
    CocoTextField(
        valeur = s.lieu,
        onValeurChange = { t -> onModifier { it.copy(lieu = t) } },
        libelle = "Lieu",
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        modifier = Modifier.fillMaxWidth(),
    )

    CocoLigneInterrupteur(libelle = "Journée entière", actif = s.journee, onChange = { j -> onModifier { it.copy(journee = j) } })
    LigneQuand(
        libelle = "Début",
        jour = s.premierJour,
        heure = s.heureDebut.takeUnless { s.journee },
        onJour = { onChoisir(Choix.DateDebut) },
        onHeure = { onChoisir(Choix.HeureDebut) },
    )
    LigneQuand(
        libelle = "Fin",
        jour = s.dernierJour,
        heure = s.heureFin.takeUnless { s.journee },
        onJour = { onChoisir(Choix.DateFin) },
        onHeure = { onChoisir(Choix.HeureFin) },
    )

    Groupe("Pour qui", "👥") {
        val moi = etat.moi
        CocoFilterChip(libelle = "Moi", choisi = s.participants == listOf(moi), onClick = { onModifier { it.copy(participants = listOf(moi)) } })
        etat.partenaire?.let { p ->
            CocoFilterChip(libelle = p.prenom, choisi = s.participants == listOf(p.id), onClick = { onModifier { it.copy(participants = listOf(p.id)) } })
        }
        CocoFilterChip(
            libelle = "Nous deux",
            choisi = Participants.TOUS in s.participants,
            onClick = { onModifier { it.copy(participants = listOf(Participants.TOUS)) } },
        )
    }
    Groupe("Répétition", "🔁") {
        Frequence.entries.forEach { f ->
            CocoFilterChip(libelle = f.libelle, choisi = s.frequence == f, onClick = { onModifier { it.copy(frequence = f) } })
        }
    }
    Groupe("Rappel", "⏰") {
        Rappel.entries.forEach { r ->
            CocoFilterChip(libelle = r.libelle, choisi = Rappel.depuis(s.rappelMinutes) == r, onClick = { onModifier { it.copy(rappelMinutes = r.minutes) } })
        }
    }
    Groupe("Couleur", "🎨") {
        CouleurEvenement.entries.forEach { c -> PastilleCouleur(c, choisie = s.couleur == c) { onModifier { it.copy(couleur = c) } } }
    }
    CocoLigneInterrupteur(
        libelle = "🔒 Privé",
        actif = s.prive,
        onChange = { p -> onModifier { it.copy(prive = p) } },
        detail = "Ce téléphone seulement",
    )

    s.probleme?.let {
        Text(
            "⚠️ $it",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.clearAndSetSemantics { contentDescription = it },
        )
    }
    CocoButton(
        texte = "Enregistrer",
        onClick = onEnregistrer,
        enabled = s.probleme == null,
        chargement = enCours,
        texteChargement = "Enregistrement…",
        icone = CocoIcons.Coche,
        modifier = Modifier.fillMaxWidth(),
    )
    if (!etat.nouveau) {
        CocoButton(texte = "Supprimer", onClick = onSupprimer, style = CocoButtonStyle.Texte, modifier = Modifier.fillMaxWidth())
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Groupe(titre: String, emoji: String, contenu: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
        Text(
            "$emoji $titre",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.clearAndSetSemantics {
                contentDescription = titre
                heading()
            },
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.Space2), verticalArrangement = Arrangement.spacedBy(Dimens.Space1)) { contenu() }
    }
}

/** « Début : jeudi 3 décembre · 14 h » : chaque partie ouvre son sélecteur. */
@Composable
private fun LigneQuand(libelle: String, jour: LocalDate, heure: LocalTime?, onJour: () -> Unit, onHeure: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
        Text(libelle, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(0.6f))
        Box(Modifier.weight(1.4f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.Space1)) {
                CocoButton(
                    texte = TextesCalendrier.jourCourt(jour) + " " + jour.format(java.time.format.DateTimeFormatter.ofPattern("MMM", java.util.Locale.FRENCH)),
                    onClick = onJour,
                    style = CocoButtonStyle.Contour,
                    compact = true,
                    modifier = Modifier.semantics { contentDescription = "$libelle : ${TextesCalendrier.jourLong(jour)}, changer la date" },
                )
                if (heure != null) {
                    CocoButton(
                        texte = FormatsAgenda.heure(heure),
                        onClick = onHeure,
                        style = CocoButtonStyle.Contour,
                        compact = true,
                        modifier = Modifier.semantics { contentDescription = "$libelle : ${FormatsAgenda.heure(heure)}, changer l'heure" },
                    )
                }
            }
        }
    }
}

@Composable
private fun PastilleCouleur(couleur: CouleurEvenement, choisie: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .selectable(selected = choisie, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = couleur.libelle },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(36.dp)
                .then(if (choisie) Modifier.border(2.dp, scheme.onBackground, CircleShape) else Modifier)
                .padding(4.dp)
                .background(Color(couleur.argb), CircleShape),
        ) {
            if (choisie) Icon(CocoIcons.Coche, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChoixDate(initial: LocalDate, onFermer: () -> Unit, onChoisi: (LocalDate) -> Unit) {
    val etat = rememberDatePickerState(initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onFermer,
        confirmButton = {
            TextButton(onClick = {
                etat.selectedDateMillis?.let { onChoisi(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                onFermer()
            }) { Text("Choisir") }
        },
        dismissButton = { TextButton(onClick = onFermer) { Text("Annuler") } },
    ) {
        DatePicker(state = etat)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChoixHeure(initiale: LocalTime, onFermer: () -> Unit, onChoisie: (LocalTime) -> Unit) {
    val etat = rememberTimePickerState(initialHour = initiale.hour, initialMinute = initiale.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onFermer,
        confirmButton = {
            TextButton(onClick = {
                onChoisie(LocalTime.of(etat.hour, etat.minute))
                onFermer()
            }) { Text("Choisir") }
        },
        dismissButton = { TextButton(onClick = onFermer) { Text("Annuler") } },
        text = { TimePicker(state = etat) },
    )
}

internal val AIDE_EVENEMENT = listOf(
    "« Pour qui » dit qui est concerné. Le rappel ne sonne que chez ces personnes.",
    "Un évènement « Privé » reste sur ce téléphone : ta moitié ne le voit pas.",
    "Un évènement partagé qui devient privé disparaît du téléphone de ta moitié.",
    "Tout ce que tu enregistres est chiffré : le serveur Cocooning ne peut pas le lire.",
)

@CocoPreviews
@Composable
private fun EcranEvenementPreview() {
    CocooningTheme {
        EcranEvenement(
            etat = EvenementUiState.Pret(
                SaisieEvenement(titre = "Dentiste", premierJour = LocalDate.of(2026, 12, 3), heureDebut = LocalTime.of(14, 30), heureFin = LocalTime.of(15, 0)),
                nouveau = true,
                partenaire = Membre("m", "Myla"),
                moi = "y",
            ),
            enCours = false,
            onModifier = {},
            onEnregistrer = {},
            onSupprimer = {},
            onFermer = {},
        )
    }
}
