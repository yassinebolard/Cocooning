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
import fr.agdc.cocooning.designsystem.components.SosBoutonSecondaire
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import fr.agdc.cocooning.feature.sos.domaine.AlerteRecueSos
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Sous l'alerte reçue (cahier 6.8) : ce que l'émetteur a fait sur son téléphone (« Arrêter »
 * touché, phrase de sauvegarde saisie), « Maintenir l'alerte », et « Clore l'alerte » avec son code
 * d'annulation. C'est le seul endroit où une vraie alerte se clôt.
 *
 * @param onClore vérifie le code (Argon2id, quelques secondes) ; vrai s'il est juste.
 */
@Composable
internal fun ComplementsAlerteRecue(
    alerte: AlerteRecueSos,
    nom: String,
    maintenant: Long,
    onClore: suspend (String) -> Boolean,
    onCloreSansCode: () -> Unit,
    onMaintenir: () -> Unit,
) {
    if (alerte.terminee(maintenant)) return
    var saisie by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
        val fin = alerte.finProgrammeeActive
        when {
            fin != null -> {
                Avis(
                    "$nom a saisi sa phrase de sauvegarde : l'alerte se terminera à ${heure(fin)}. " +
                        "Si tu penses qu'on l'y a forcé, maintiens l'alerte : sa phrase ne pourra plus la clore.",
                )
                SosBoutonSecondaire(texte = "Maintenir l'alerte", onClick = onMaintenir, icone = CocoIcons.Alerte)
            }
            alerte.maintenueLe != null -> Avis("Tu as maintenu l'alerte : la phrase de $nom ne peut plus la clore.")
        }
        if (alerte.arretDemandeLe != null) {
            Avis(
                "$nom a touché « Arrêter » sur son téléphone. Son écran s'est fermé, mais l'alerte continue en secret. " +
                    "Si c'est une fausse alerte, $nom te donnera son code. Sinon, réfléchis avant d'appeler : un appel pourrait l'exposer.",
            )
        }
        // Contour et texte blancs sur le rouge (le violet du thème était illisible).
        SosBoutonSecondaire(texte = "Clore l'alerte", onClick = { saisie = true }, icone = CocoIcons.Cadenas)
    }
    if (saisie) {
        if (alerte.temoinCode != null) {
            SaisieCode(nom, onClore = onClore, onFini = { saisie = false })
        } else {
            AlertDialog(
                onDismissRequest = { saisie = false },
                title = { Text("Clore l'alerte de $nom ?") },
                text = {
                    Text(
                        "$nom n'a pas créé de code d'annulation. Ne clos l'alerte que si tu lui as parlé et que tu es sûr que tout va bien : sa position ne te parviendra plus.",
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        saisie = false
                        onCloreSansCode()
                    }) { Text("Clore l'alerte") }
                },
                dismissButton = { TextButton(onClick = { saisie = false }) { Text("Garder l'alerte") } },
            )
        }
    }
}

@Composable
private fun Avis(texte: String) {
    Text(
        text = texte,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** Saisie du code d'annulation de l'émetteur, au pavé numérique, masquée. */
@Composable
private fun SaisieCode(nom: String, onClore: suspend (String) -> Boolean, onFini: () -> Unit) {
    var code by remember { mutableStateOf("") }
    var erreur by remember { mutableStateOf<String?>(null) }
    var verification by remember { mutableStateOf(false) }
    val portee = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!verification) onFini() },
        title = { Text("Code d'annulation de $nom") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
                Text("Le code que $nom a créé pour ses alertes. S'il est juste, l'alerte se termine et $nom n'envoie plus sa position.")
                OutlinedTextField(
                    value = code,
                    onValueChange = { tape ->
                        code = tape.filter(Char::isDigit).take(CodeAnnulation.LONGUEUR_MAX)
                        erreur = null
                    },
                    label = { Text("Code") },
                    singleLine = true,
                    enabled = !verification,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    isError = erreur != null,
                    supportingText = {
                        Text(
                            erreur ?: if (verification) "Vérification…" else "",
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !verification && code.length >= CodeAnnulation.LONGUEUR_MIN,
                onClick = {
                    verification = true
                    portee.launch {
                        val juste = onClore(code)
                        verification = false
                        if (juste) onFini() else erreur = "Code incorrect. L'alerte continue."
                    }
                },
            ) { Text("Clore l'alerte") }
        },
        dismissButton = { TextButton(enabled = !verification, onClick = onFini) { Text("Annuler") } },
    )
}

private val formatHeure = DateTimeFormatter.ofPattern("HH'h'mm", Locale.FRANCE)

private fun heure(ms: Long): String = formatHeure.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))
