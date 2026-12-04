package fr.agdc.cocooning.feature.notes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import fr.agdc.cocooning.core.notes.domaine.CouleurNote
import fr.agdc.cocooning.designsystem.CocooningTheme

/**
 * Teintes des notes, claires et sombres, dans la famille « Lavande poudrée ». Le texte reste
 * celui du thème (encre `#261F3B` en clair, `#F2EDFB` en sombre) : contraste supérieur à 7:1
 * sur chaque fond. À reporter dans le design système quand la palette sera validée.
 */
private data class Teinte(val claire: Color, val sombre: Color)

private val teintes = mapOf(
    CouleurNote.Nuage to Teinte(Color(0xFFFFFFFF), Color(0xFF2C2440)),
    CouleurNote.Lavande to Teinte(Color(0xFFE3DAFB), Color(0xFF3D2F72)),
    CouleurNote.RosePoudre to Teinte(Color(0xFFFBE0EB), Color(0xFF5A2340)),
    CouleurNote.Peche to Teinte(Color(0xFFFDE1CF), Color(0xFF5C3220)),
    CouleurNote.Miel to Teinte(Color(0xFFFCEBC4), Color(0xFF4A3600)),
    CouleurNote.Sauge to Teinte(Color(0xFFE4EDD3), Color(0xFF37442A)),
    CouleurNote.Menthe to Teinte(Color(0xFFD8F2E3), Color(0xFF1F4A35)),
    CouleurNote.Ciel to Teinte(Color(0xFFD6E8FA), Color(0xFF1E3B5C)),
    CouleurNote.Lilas to Teinte(Color(0xFFEDE4F2), Color(0xFF45304F)),
)

/** Fond d'une note dans le thème courant. */
@Composable
@ReadOnlyComposable
fun fondNote(couleur: CouleurNote): Color {
    val teinte = teintes.getValue(couleur)
    return if (CocooningTheme.cocoon.sombre) teinte.sombre else teinte.claire
}

/** Couleur du texte sur une note : l'encre du thème. */
@Composable
@ReadOnlyComposable
fun texteNote(): Color = if (CocooningTheme.cocoon.sombre) Color(0xFFF2EDFB) else Color(0xFF261F3B)
