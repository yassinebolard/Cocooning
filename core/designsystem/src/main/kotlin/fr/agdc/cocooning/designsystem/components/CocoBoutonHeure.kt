package fr.agdc.cocooning.designsystem.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import java.util.Locale

/** « 07:00 », à partir de minutes depuis minuit. */
fun heureDuJour(minutes: Int): String = String.format(Locale.FRENCH, "%02d:%02d", minutes / 60, minutes % 60)

/**
 * Une heure à régler : le bouton la montre, une touche ouvre le cadran. TalkBack lit
 * « [nom] : 09:00. Changer ».
 *
 * @param nom ce que règle cette heure, pour TalkBack.
 * @param prefixe un ou deux mots devant l'heure sur le bouton (« De »), nul pour l'heure seule.
 */
@Composable
fun CocoBoutonHeure(
    nom: String,
    minutes: Int,
    onChoisie: (Int) -> Unit,
    modifier: Modifier = Modifier,
    prefixe: String? = null,
) {
    var ouvert by rememberSaveable { mutableStateOf(false) }
    val heure = heureDuJour(minutes)
    CocoButton(
        texte = if (prefixe == null) heure else "$prefixe $heure",
        onClick = { ouvert = true },
        style = CocoButtonStyle.Contour,
        icone = CocoIcons.Cloche,
        modifier = modifier.semantics { contentDescription = "$nom : $heure. Changer" },
    )
    if (ouvert) {
        DialogueHeure(minutes = minutes, onFermer = { ouvert = false }, onChoisie = onChoisie)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DialogueHeure(minutes: Int, onFermer: () -> Unit, onChoisie: (Int) -> Unit) {
    val etat = rememberTimePickerState(initialHour = minutes / 60, initialMinute = minutes % 60, is24Hour = true)
    AlertDialog(
        onDismissRequest = onFermer,
        confirmButton = {
            CocoButton(texte = "Choisir", style = CocoButtonStyle.Texte, onClick = {
                onChoisie(etat.hour * 60 + etat.minute)
                onFermer()
            })
        },
        dismissButton = { CocoButton(texte = "Annuler", style = CocoButtonStyle.Texte, onClick = onFermer) },
        text = { TimePicker(state = etat, modifier = Modifier.verticalScroll(rememberScrollState())) },
    )
}

@CocoPreviews
@Composable
private fun CocoBoutonHeurePreview() {
    CocooningTheme {
        CocoBoutonHeure("Début", 22 * 60, onChoisie = {}, prefixe = "De", modifier = Modifier.padding(Dimens.Space5))
    }
}
