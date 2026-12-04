package fr.agdc.cocooning.feature.parcours.introduction

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import fr.agdc.cocooning.designsystem.CocoShapes
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.icons.CocoIcons

/** Inclinaison des cartes illustrées, en degrés : alternée d'une page à l'autre. */
internal fun inclinaisonIllustration(index: Int): Float = if (index % 2 == 0) -4f else 4f

/** Ce que TalkBack lit pour l'illustration de chaque carte. */
internal fun descriptionIllustration(sujet: Sujet): String = when (sujet) {
    Sujet.Messages -> "Exemple : deux messages échangés, chiffrés."
    Sujet.Cycle -> "Exemple : le cycle en quatre phases, seule la phase est partagée."
    Sujet.Sos -> "Exemple : bouton S.O.S, un appui de trois secondes envoie la position."
    Sujet.Notes -> "Exemple : une liste de courses partagée, un article coché."
    Sujet.Calendrier -> "Exemple : la semaine, avec un dîner à 20 heures."
    Sujet.Couple -> "Exemple : vous deux, et vos données sur votre serveur à la maison."
}

/**
 * Petite scène qui montre une fonction comme on l'expliquerait à voix haute : une carte aux angles
 * arrondis, légèrement inclinée, aux couleurs du thème clair ou sombre. Quand la carte arrive à
 * l'écran, elle se pose en pivotant ; mouvement réduit, elle est déjà posée.
 */
@Composable
internal fun IllustrationCarte(sujet: Sujet, active: Boolean, inclinaison: Float, modifier: Modifier = Modifier) {
    val coupees = CocooningTheme.motion.animationsCoupees
    val angle = remember { Animatable(if (coupees) inclinaison else 0f) }
    LaunchedEffect(active, coupees) {
        when {
            coupees -> angle.snapTo(inclinaison)
            active -> {
                angle.snapTo(0f)
                angle.animateTo(inclinaison, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow))
            }
        }
    }
    Surface(
        modifier = modifier
            .widthIn(max = 300.dp)
            .fillMaxWidth()
            .graphicsLayer { rotationZ = angle.value }
            .clearAndSetSemantics { contentDescription = descriptionIllustration(sujet) },
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 10.dp,
    ) {
        Column(Modifier.padding(Dimens.Space4), verticalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
            when (sujet) {
                Sujet.Messages -> SceneMessages()
                Sujet.Cycle -> SceneCycle()
                Sujet.Sos -> SceneSos()
                Sujet.Notes -> SceneNotes()
                Sujet.Calendrier -> SceneCalendrier()
                Sujet.Couple -> SceneCouple()
            }
        }
    }
}

@Composable
private fun ColumnScope.SceneMessages() {
    val c = CocooningTheme.cocoon
    Bulle("Tu rentres quand ?", c.bulleEntrante, c.onBulleEntrante, Modifier.align(Alignment.Start))
    Bulle("Vers 19 h ♥", c.bulleSortante, c.onBulleSortante, Modifier.align(Alignment.End), sortante = true)
    Legende(CocoIcons.Cadenas, "Chiffré")
}

@Composable
private fun Bulle(texte: String, fond: Color, encre: Color, modifier: Modifier, sortante: Boolean = false) {
    Text(
        texte,
        style = MaterialTheme.typography.bodyMedium,
        color = encre,
        modifier = modifier
            .background(fond, if (sortante) CocoShapes.BulleSortante else CocoShapes.BulleEntrante)
            .padding(horizontal = Dimens.Space3, vertical = Dimens.Space2),
    )
}

@Composable
private fun SceneCycle() {
    val c = CocooningTheme.cocoon
    Row(Modifier.fillMaxWidth().height(14.dp), horizontalArrangement = Arrangement.spacedBy(Dimens.Space1)) {
        listOf(c.phaseMenstruelle to 1f, c.phaseFolliculaire to 2f, c.phaseOvulatoire to 1f, c.phaseLuteale to 3f).forEach { (couleur, part) ->
            Box(Modifier.weight(part).height(14.dp).background(couleur, CircleShape))
        }
    }
    Text("Jour 22 · phase lutéale", style = MaterialTheme.typography.labelLarge)
    Legende(CocoIcons.Coche, "Partagé : la phase seulement")
}

@Composable
private fun SceneSos() {
    val c = CocooningTheme.cocoon
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
        Box(Modifier.size(56.dp).background(c.sos, CircleShape), contentAlignment = Alignment.Center) {
            Text("S.O.S", style = MaterialTheme.typography.labelMedium, color = c.onSos, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space1)) {
            Text("Appui 3 s", style = MaterialTheme.typography.labelLarge)
            Legende(CocoIcons.Repere, "Position envoyée")
        }
    }
}

@Composable
private fun SceneNotes() {
    Text("Courses", style = MaterialTheme.typography.titleMedium)
    Article("Pain", fait = true)
    Article("Lait", fait = false)
    Article("Dattes", fait = false)
}

@Composable
private fun Article(texte: String, fait: Boolean) {
    val couleurs = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
        if (fait) {
            Icon(CocoIcons.CaseACocher, contentDescription = null, tint = couleurs.primary, modifier = Modifier.size(Dimens.IconSizeSmall))
        } else {
            Box(Modifier.size(Dimens.IconSizeSmall).padding(2.dp).border(2.dp, couleurs.outline, RoundedCornerShape(4.dp)))
        }
        Text(
            texte,
            style = MaterialTheme.typography.bodyMedium,
            color = if (fait) CocooningTheme.cocoon.texteSecondaire else couleurs.onSurface,
            textDecoration = if (fait) TextDecoration.LineThrough else null,
        )
    }
}

@Composable
private fun SceneCalendrier() {
    val couleurs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        listOf("L", "M", "M", "J", "V", "S", "D").forEachIndexed { i, jour ->
            val choisi = i == 4
            Box(
                Modifier.size(28.dp).background(if (choisi) couleurs.primary else Color.Transparent, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    jour,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (choisi) couleurs.onPrimary else couleurs.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
        Box(Modifier.size(width = 4.dp, height = 20.dp).background(couleurs.secondary, CircleShape))
        Text("Dîner à deux · 20 h", style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun SceneCouple() {
    val couleurs = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
        Box(Modifier.size(36.dp).background(couleurs.primary, CircleShape))
        Text("♥", style = MaterialTheme.typography.titleMedium, color = couleurs.secondary)
        Box(Modifier.size(36.dp).background(couleurs.secondary, CircleShape))
    }
    Legende(CocoIcons.Maison, "Serveur à la maison")
    Legende(CocoIcons.Cadenas, "Chiffré de bout en bout")
}

@Composable
private fun Legende(icone: ImageVector, texte: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.Space1)) {
        Icon(icone, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(Dimens.IconSizeSmall))
        Text(texte, style = MaterialTheme.typography.labelMedium, color = CocooningTheme.cocoon.texteSecondaire)
    }
}
