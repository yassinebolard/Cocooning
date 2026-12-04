package fr.agdc.cocooning.feature.sos

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import fr.agdc.cocooning.core.securite.sauvegarde.CodeAnnulation
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.CocoButtonStyle
import fr.agdc.cocooning.designsystem.components.CocoLigneInterrupteur
import fr.agdc.cocooning.feature.sos.domaine.ReglagesSos
import kotlinx.coroutines.launch

/**
 * Réglages > S.O.S, « Fin de mes alertes » (cahier 6.8) : le code d'annulation, le repli de 72 h,
 * et la clôture d'une fausse alerte par la phrase de sauvegarde.
 *
 * La réponse à la phrase est la même qu'une alerte soit en cours ou non : un agresseur qui force
 * la victime à la saisir n'apprend rien.
 */
@Composable
internal fun FinDesAlertesSos(centrale: CentraleSos, reglages: ReglagesSos, partenaire: String) {
    var saisirPhrase by remember { mutableStateOf(false) }
    var annonce by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
        Text("Fin de mes alertes", style = MaterialTheme.typography.titleMedium)
        CodeAnnulationSos(centrale)
        CocoLigneInterrupteur(
            libelle = "Arrêt automatique au bout de 72 h",
            detail = if (reglages.sansRepli) {
                "Coupé : ton alerte continue tant que ta batterie tient, jusqu'à ce que $partenaire la close."
            } else {
                "Si personne ne la clôt, ton alerte s'arrête seule au bout de 72 heures."
            },
            actif = !reglages.sansRepli,
            onChange = { actif -> centrale.changerReglages { it.copy(sansRepli = !actif) } },
        )
        Text(
            "Fausse alerte et $partenaire injoignable ? Ta phrase de sauvegarde programme la fin de l'alerte une heure plus tard. " +
                "$partenaire reçoit un avis et peut la maintenir.",
            style = MaterialTheme.typography.bodyMedium,
        )
        CocoButton(
            texte = "Clore une fausse alerte avec ma phrase",
            onClick = { saisirPhrase = true },
            style = CocoButtonStyle.Contour,
            modifier = Modifier.fillMaxWidth(),
        )
        annonce?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
    }

    if (saisirPhrase) {
        SaisiePhrase(
            partenaire = partenaire,
            onValider = centrale::finParPhrase,
            onFini = { message ->
                saisirPhrase = false
                if (message != null) annonce = message
            },
        )
    }
}

/**
 * Le code d'annulation de mes alertes (cahier 6.8) : explication et bouton de création. Aussi
 * proposé à l'étape S.O.S de la configuration guidée.
 */
@Composable
fun CodeAnnulationSos(centrale: CentraleSos, modifier: Modifier = Modifier) {
    val etat by centrale.etat.collectAsStateWithLifecycle()
    val partenaire = centrale.prenoms.partenaire()
    val sansCode = etat.reglages.temoinCode == null
    var creerCode by remember { mutableStateOf(false) }
    var annonce by remember { mutableStateOf<String?>(null) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
        Text(
            "Une vraie alerte ne s'arrête jamais depuis ton téléphone : si on te force à l'arrêter, « Arrêter » ferme l'écran " +
                "mais l'alerte et ta position continuent en silence. Seul le téléphone de $partenaire peut la clore, avec ton code " +
                "d'annulation. Donne-le à $partenaire de vive voix, jamais par écrit.",
            style = MaterialTheme.typography.bodyMedium,
        )
        CocoButton(
            texte = if (sansCode) "Créer mon code d'annulation" else "Changer mon code d'annulation",
            onClick = { creerCode = true },
            style = CocoButtonStyle.Tonal,
            modifier = Modifier.fillMaxWidth(),
        )
        if (sansCode) {
            Text("Sans code, $partenaire peut clore ton alerte d'une simple confirmation.", style = MaterialTheme.typography.bodySmall)
        }
        annonce?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
    }
    if (creerCode) {
        CreationCode(
            onValider = { code ->
                centrale.definirCode(code)
                annonce = "Code d'annulation enregistré. Il servira pour tes prochaines alertes."
            },
            onFini = { creerCode = false },
        )
    }
}

/** Code à créer deux fois, au pavé numérique ; refus des codes trop simples. */
@Composable
private fun CreationCode(onValider: suspend (String) -> Unit, onFini: () -> Unit) {
    var code by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var erreur by remember { mutableStateOf<String?>(null) }
    var enCours by remember { mutableStateOf(false) }
    val portee = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!enCours) onFini() },
        title = { Text("Code d'annulation") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
                Text("De ${CodeAnnulation.LONGUEUR_MIN} à ${CodeAnnulation.LONGUEUR_MAX} chiffres, ni une date ni une suite. Il n'est gardé nulle part en clair.")
                ChampCode("Code", code, enCours) { code = it; erreur = null }
                ChampCode("Encore une fois", confirmation, enCours) { confirmation = it; erreur = null }
                Text(
                    erreur ?: if (enCours) "Enregistrement…" else "",
                    color = if (erreur != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        },
        confirmButton = {
            TextButton(enabled = !enCours, onClick = {
                erreur = when (CodeAnnulation.refus(code)) {
                    CodeAnnulation.Refus.Longueur -> "Il faut de ${CodeAnnulation.LONGUEUR_MIN} à ${CodeAnnulation.LONGUEUR_MAX} chiffres."
                    CodeAnnulation.Refus.PasQueDesChiffres -> "Seulement des chiffres."
                    CodeAnnulation.Refus.TropSimple -> "Trop facile à deviner : évite les répétitions, les suites et les dates."
                    null -> if (code != confirmation) "Les deux codes ne sont pas identiques." else null
                }
                if (erreur == null) {
                    enCours = true
                    portee.launch {
                        onValider(code)
                        onFini()
                    }
                }
            }) { Text("Enregistrer") }
        },
        dismissButton = { TextButton(enabled = !enCours, onClick = onFini) { Text("Annuler") } },
    )
}

@Composable
private fun ChampCode(libelle: String, valeur: String, verrouille: Boolean, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = valeur,
        onValueChange = { onChange(it.filter(Char::isDigit).take(CodeAnnulation.LONGUEUR_MAX)) },
        label = { Text(libelle) },
        singleLine = true,
        enabled = !verrouille,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * Phrase de sauvegarde pour une fausse alerte. [onFini] reçoit le message à afficher, ou nul si
 * l'utilisateur a annulé.
 */
@Composable
private fun SaisiePhrase(partenaire: String, onValider: suspend (String) -> CentraleSos.ResultatPhrase, onFini: (String?) -> Unit) {
    var phrase by remember { mutableStateOf("") }
    var erreur by remember { mutableStateOf<String?>(null) }
    var enCours by remember { mutableStateOf(false) }
    val portee = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!enCours) onFini(null) },
        title = { Text("Clore une fausse alerte") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
                Text("Ta phrase de sauvegarde, celle de ton dernier export.")
                OutlinedTextField(
                    value = phrase,
                    onValueChange = { phrase = it; erreur = null },
                    label = { Text("Phrase de sauvegarde") },
                    enabled = !enCours,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    erreur ?: if (enCours) "Vérification…" else "",
                    color = if (erreur != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        },
        confirmButton = {
            TextButton(enabled = !enCours && phrase.isNotBlank(), onClick = {
                enCours = true
                portee.launch {
                    when (onValider(phrase)) {
                        CentraleSos.ResultatPhrase.Acceptee -> onFini(
                            "C'est noté. Si une alerte est en cours, elle se terminera dans une heure ; $partenaire reçoit un avis et peut la maintenir.",
                        )
                        CentraleSos.ResultatPhrase.Incorrecte -> {
                            enCours = false
                            erreur = "Phrase incorrecte."
                        }
                        CentraleSos.ResultatPhrase.AucunePhrase -> onFini(
                            "Aucune phrase de sauvegarde sur ce téléphone : crée-la en exportant une sauvegarde.",
                        )
                    }
                }
            }) { Text("Valider") }
        },
        dismissButton = { TextButton(enabled = !enCours, onClick = { onFini(null) }) { Text("Annuler") } },
    )
}
