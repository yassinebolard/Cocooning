package fr.agdc.cocooning.designsystem.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme

/**
 * Avatar d'un membre (EF-CPT-05) : sa photo dans un cercle, sinon son initiale blanche sur sa
 * couleur. L'initiale suit la taille de l'avatar, pas la taille de police du téléphone : elle ne
 * déborde jamais du cercle à 200 %.
 *
 * @param description lu par TalkBack (« Photo de Alex ») ; nul si le prénom est déjà lu à côté.
 */
@Composable
fun CocoAvatar(
    initiale: String,
    couleur: Color,
    modifier: Modifier = Modifier,
    photo: ImageBitmap? = null,
    taille: Dp = 48.dp,
    description: String? = null,
) {
    val semantique = Modifier.clearAndSetSemantics { if (description != null) contentDescription = description }
    Box(
        modifier = modifier
            .size(taille)
            .clip(CircleShape)
            .background(couleur)
            .then(semantique),
        contentAlignment = Alignment.Center,
    ) {
        if (photo != null) {
            Image(bitmap = photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(taille))
        } else {
            Text(
                text = initiale,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                // En sp fixes calculés depuis la taille : jamais agrandi par la police du téléphone.
                fontSize = (taille.value * 0.42f / LocalEchelle.echelle).sp,
                style = MaterialTheme.typography.titleLarge,
            )
        }
    }
}

/** Échelle de police courante, pour annuler l'agrandissement dans un cercle de taille fixe. */
private object LocalEchelle {
    val echelle: Float
        @Composable get() = androidx.compose.ui.platform.LocalDensity.current.fontScale
}

@CocoPreviews
@Composable
private fun CocoAvatarPreview() {
    CocooningTheme {
        Row {
            CocoAvatar(initiale = "M", couleur = Color(0xFF6B4FBB), taille = 64.dp, description = "Alex")
            CocoAvatar(initiale = "Y", couleur = Color(0xFF2F6CA8))
        }
    }
}
