package fr.agdc.cocooning.designsystem.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens

/**
 * Un réglage oui ou non : toute la ligne est la cible (48 dp au moins), lue comme un interrupteur
 * par TalkBack avec son libellé et son état. Le texte passe à la ligne au lieu d'être tronqué.
 *
 * @param detail une phrase sous le libellé, qui dit à quoi sert le réglage.
 */
@Composable
fun CocoLigneInterrupteur(
    libelle: String,
    actif: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    detail: String? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = actif, enabled = enabled, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.Space3),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                libelle,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (detail != null) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        // La ligne porte l'action : l'interrupteur n'est qu'un dessin.
        Switch(checked = actif, onCheckedChange = null, enabled = enabled)
    }
}

@CocoPreviews
@Composable
private fun CocoLigneInterrupteurPreview() {
    CocooningTheme {
        Column(Modifier.padding(Dimens.Space5)) {
            CocoLigneInterrupteur("Messages", actif = true, onChange = {}, detail = "Quand ton partenaire t'écrit.")
            CocoLigneInterrupteur("Ma période d'ovulation", actif = false, onChange = {}, enabled = false)
        }
    }
}
