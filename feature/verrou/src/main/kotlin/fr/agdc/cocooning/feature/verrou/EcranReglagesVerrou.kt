package fr.agdc.cocooning.feature.verrou

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoAide
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.CocoButtonStyle
import fr.agdc.cocooning.designsystem.components.CocoFilterChip
import fr.agdc.cocooning.designsystem.components.CocoLigneInterrupteur
import fr.agdc.cocooning.feature.verrou.domaine.RefusCode
import fr.agdc.cocooning.feature.verrou.domaine.RegleVerrou
import fr.agdc.cocooning.feature.verrou.domaine.ResultatSaisie
import kotlinx.coroutines.launch

/** Ce qui attend la confirmation du code actuel. */
private enum class Confirmation { Couper, Changer }

/**
 * Réglages du verrou (EF-CPT-07), dans Réglages > Verrouillage et dans la configuration guidée.
 * Couper le verrou ou changer le code demande d'abord le code actuel (MASVS-AUTH).
 */
@Composable
fun ReglagesVerrouContenu(verrou: Verrou, modifier: Modifier = Modifier) {
    val etat by verrou.etat.collectAsStateWithLifecycle()
    val reglages = etat.reglages
    val context = LocalContext.current
    val portee = rememberCoroutineScope()
    var creer by remember { mutableStateOf(false) }
    var confirmer by remember { mutableStateOf<Confirmation?>(null) }
    var changer by remember { mutableStateOf(false) }
    var annonce by remember { mutableStateOf<String?>(null) }
    val biometrieDisponible = remember { InviteBiometrie.disponible(context) }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CocoLigneInterrupteur(
                libelle = TextesVerrou.VERROUILLER,
                actif = reglages.actif,
                onChange = { voulu -> if (voulu) creer = true else confirmer = Confirmation.Couper },
                modifier = Modifier.weight(1f),
            )
            CocoAide(titre = TextesVerrou.TITRE_REGLAGES, paragraphes = TextesVerrou.AIDE)
        }
        if (reglages.actif) {
            Text(TextesVerrou.DELAI, style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.Space2), verticalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
                RegleVerrou.DELAIS.forEach { secondes ->
                    CocoFilterChip(
                        libelle = TextesVerrou.delai(secondes),
                        choisi = reglages.delaiSecondes == secondes,
                        onClick = { portee.launch { verrou.changerDelai(secondes) } },
                    )
                }
            }
            if (biometrieDisponible) {
                CocoLigneInterrupteur(
                    libelle = TextesVerrou.EMPREINTE,
                    actif = reglages.biometrie,
                    onChange = { voulu ->
                        if (!voulu) {
                            portee.launch { verrou.couperBiometrie() }
                        } else {
                            val chiffreur = verrou.preparerBiometrie()
                            if (chiffreur == null) {
                                annonce = TextesVerrou.EMPREINTE_INDISPONIBLE
                            } else {
                                InviteBiometrie.afficher(
                                    context = context,
                                    titre = TextesVerrou.EMPREINTE,
                                    chiffreur = chiffreur,
                                    boutonRepli = "Annuler",
                                    surReussite = { prouve ->
                                        if (CleBiometrie.prouve(prouve)) portee.launch { verrou.activerBiometrie() }
                                        else annonce = TextesVerrou.EMPREINTE_REFUSEE
                                    },
                                    surEchec = { annonce = TextesVerrou.EMPREINTE_INDISPONIBLE },
                                )
                            }
                        }
                    },
                )
            }
            CocoButton(
                texte = TextesVerrou.CHANGER_CODE,
                onClick = { confirmer = Confirmation.Changer },
                style = CocoButtonStyle.Contour,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        annonce?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
    }

    if (creer) {
        DialogueNouveauCode(
            titre = TextesVerrou.NOUVEAU_CODE,
            onValider = { code, confirmation -> verrou.definirCode(code, confirmation) },
            onFini = { creer = false },
        )
    }
    confirmer?.let { quoi ->
        DialogueCodeActuel(
            verrou = verrou,
            onBon = {
                confirmer = null
                when (quoi) {
                    Confirmation.Couper -> portee.launch { verrou.desactiver() }
                    Confirmation.Changer -> changer = true
                }
            },
            onFermer = { confirmer = null },
        )
    }
    if (changer) {
        DialogueNouveauCode(
            titre = TextesVerrou.NOUVEAU_CODE,
            onValider = { code, confirmation -> verrou.definirCode(code, confirmation) },
            onFini = { changer = false },
        )
    }
}

/** Code saisi deux fois ; [onValider] rend la raison d'un refus, ou nul si le code est retenu. */
@Composable
internal fun DialogueNouveauCode(
    titre: String,
    onValider: suspend (code: String, confirmation: String) -> RefusCode?,
    onFini: () -> Unit,
    annulable: Boolean = true,
) {
    var code by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var erreur by remember { mutableStateOf<String?>(null) }
    var enCours by remember { mutableStateOf(false) }
    val portee = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!enCours && annulable) onFini() },
        properties = DialogProperties(dismissOnBackPress = annulable, dismissOnClickOutside = annulable),
        title = { Text(titre) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
                Text(TextesVerrou.refus(RefusCode.Longueur), style = MaterialTheme.typography.bodyMedium)
                ChampCode(TextesVerrou.CODE, code, enCours) { code = it; erreur = null }
                ChampCode("Encore", confirmation, enCours) { confirmation = it; erreur = null }
                LigneEtat(erreur, enCours)
            }
        },
        confirmButton = {
            TextButton(enabled = !enCours, onClick = {
                enCours = true
                portee.launch {
                    val refus = onValider(code, confirmation)
                    enCours = false
                    if (refus == null) onFini() else erreur = TextesVerrou.refus(refus)
                }
            }) { Text("Enregistrer") }
        },
        dismissButton = if (annulable) {
            { TextButton(enabled = !enCours, onClick = onFini) { Text("Annuler") } }
        } else null,
    )
}

/** Confirmation du code actuel avant de couper le verrou ou de changer le code. */
@Composable
private fun DialogueCodeActuel(verrou: Verrou, onBon: () -> Unit, onFermer: () -> Unit) {
    var code by remember { mutableStateOf("") }
    var erreur by remember { mutableStateOf<String?>(null) }
    var enCours by remember { mutableStateOf(false) }
    val portee = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!enCours) onFermer() },
        title = { Text(TextesVerrou.CODE_ACTUEL) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
                ChampCode(TextesVerrou.CODE, code, enCours) { code = it; erreur = null }
                LigneEtat(erreur, enCours)
            }
        },
        confirmButton = {
            TextButton(enabled = !enCours && code.length >= RegleVerrou.CODE_MIN, onClick = {
                enCours = true
                portee.launch {
                    when (val r = verrou.essayerCode(code)) {
                        ResultatSaisie.Bon -> onBon()
                        is ResultatSaisie.Faux -> erreur = TextesVerrou.faux(r.essaisLibres)
                        is ResultatSaisie.Attendre -> erreur = TextesVerrou.attendre(r.millisecondes)
                    }
                    code = ""
                    enCours = false
                }
            }) { Text("Valider") }
        },
        dismissButton = { TextButton(enabled = !enCours, onClick = onFermer) { Text("Annuler") } },
    )
}

/** Phrase de sauvegarde, pour un code oublié. */
@Composable
internal fun DialoguePhrase(onValider: suspend (String) -> ResultatSaisie, onReussite: () -> Unit, onFermer: () -> Unit) {
    var phrase by remember { mutableStateOf("") }
    var erreur by remember { mutableStateOf<String?>(null) }
    var enCours by remember { mutableStateOf(false) }
    val portee = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!enCours) onFermer() },
        title = { Text(TextesVerrou.PHRASE) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
                OutlinedTextField(
                    value = phrase,
                    onValueChange = { phrase = it; erreur = null },
                    label = { Text(TextesVerrou.PHRASE) },
                    enabled = !enCours,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth(),
                )
                LigneEtat(erreur, enCours)
            }
        },
        confirmButton = {
            TextButton(enabled = !enCours && phrase.isNotBlank(), onClick = {
                enCours = true
                portee.launch {
                    when (val r = onValider(phrase)) {
                        ResultatSaisie.Bon -> onReussite()
                        is ResultatSaisie.Faux -> erreur = "Phrase fausse"
                        is ResultatSaisie.Attendre -> erreur = TextesVerrou.attendre(r.millisecondes)
                    }
                    enCours = false
                }
            }) { Text("Valider") }
        },
        dismissButton = { TextButton(enabled = !enCours, onClick = onFermer) { Text("Annuler") } },
    )
}

@Composable
private fun LigneEtat(erreur: String?, enCours: Boolean) {
    Text(
        erreur ?: if (enCours) TextesVerrou.VERIFICATION else "",
        color = if (erreur != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun ChampCode(libelle: String, valeur: String, verrouille: Boolean, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = valeur,
        onValueChange = { onChange(it.filter(Char::isDigit).take(RegleVerrou.CODE_MAX)) },
        label = { Text(libelle) },
        singleLine = true,
        enabled = !verrouille,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = Modifier.fillMaxWidth(),
    )
}
