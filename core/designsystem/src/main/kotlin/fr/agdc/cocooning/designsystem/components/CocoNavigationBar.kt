package fr.agdc.cocooning.designsystem.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocoShapes
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.icons.CocoIcons

/**
 * Une destination de premier niveau.
 * @param badge nombre de non lus ; 0 n'affiche rien.
 */
data class DestinationNav(
    val libelle: String,
    val icone: ImageVector,
    val badge: Int = 0,
)

/** Les cinq destinations de premier niveau, dans l'ordre du cahier des charges : Accueil, Messages, Cycle, Notes, Calendrier. */
fun destinationsPrincipales(nonLus: Int = 0) = listOf(
    DestinationNav("Accueil", CocoIcons.Maison),
    DestinationNav("Messages", CocoIcons.Bulle, badge = nonLus),
    DestinationNav("Cycle", CocoIcons.Cycle),
    DestinationNav("Notes", CocoIcons.Note),
    DestinationNav("Calendrier", CocoIcons.Agenda),
)

/** Opacité du `fond` tout en bas du fondu, sous la barre. */
private const val OPACITE_FONDU = 0.75f

/**
 * Barre de navigation du bas, flottante : une pilule `surface` légèrement surélevée, à 16 dp des
 * bords et 8 dp au-dessus de la barre système (gestes ou trois boutons). L'onglet actif porte une
 * grande pastille `carte` qui englobe son icône et son libellé, presque toute la hauteur de la
 * pilule ; elle apparaît en 300 ms (rien si les animations sont coupées).
 *
 * Le composant occupe toute la largeur : sous la pilule, un fondu va du transparent au `fond` du
 * thème, jusque sous la barre système. Le contenu de l'écran défile derrière ; il doit laisser en
 * bas la hauteur de ce composant (le `contentPadding` du `Scaffold` la donne quand il est dans
 * `bottomBar`). Hors de la pilule, le fondu ne capte aucun toucher.
 *
 * Dérogation validée au design système (« libellé toujours affiché ») : quand un libellé ne tient
 * plus dans sa part de largeur (texte agrandi, et toujours à 200 %), il serait coupé au milieu d'un
 * mot. Seul l'onglet actif garde alors son libellé, sur une ligne, et prend la place dont il a
 * besoin ; les autres n'affichent que leur icône. TalkBack lit toujours le libellé de chaque onglet.
 *
 * Écrite à la main (plutôt que `NavigationBar`) parce que celle de Material 3 a une hauteur
 * fixe de 80 dp, contraire à la règle « aucune hauteur fixe autour d'un texte ».
 *
 * @param fondu dégradé sous la barre ; à couper seulement pour un aperçu isolé.
 * @param couleurFondu couleur vers laquelle va le dégradé : le `fond` du thème, ou le fond de
 * l'écran quand il en a un autre (une note colorée).
 */
@Composable
fun CocoNavigationBar(
    destinations: List<DestinationNav>,
    selection: Int,
    onSelection: (Int) -> Unit,
    modifier: Modifier = Modifier,
    fondu: Boolean = true,
    couleurFondu: Color = MaterialTheme.colorScheme.background,
) {
    val fond = couleurFondu
    val cocoon = CocooningTheme.cocoon
    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (fondu) {
                    Modifier.background(Brush.verticalGradient(listOf(fond.copy(alpha = 0f), fond.copy(alpha = OPACITE_FONDU))))
                } else {
                    Modifier
                },
            )
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = Dimens.Space4, end = Dimens.Space4, top = Dimens.Space4, bottom = Dimens.Space2),
    ) {
        Surface(
            color = cocoon.surface,
            shape = CocoShapes.Pilule,
            shadowElevation = Dimens.Elevation2,
            // En sombre, l'ombre ne se voit plus : un filet détache la pilule du contenu.
            border = if (cocoon.sombre) BorderStroke(Dimens.Filet, cocoon.filet) else null,
            modifier = Modifier.fillMaxWidth(),
        ) {
            BoxWithConstraints {
                val styleLibelle = MaterialTheme.typography.labelSmall
                val mesureur = rememberTextMeasurer()
                val densite = LocalDensity.current
                // Place d'un libellé quand les onglets se partagent la largeur de la pilule, moins
                // la marge intérieure de la pastille.
                val nombre = destinations.size.coerceAtLeast(1)
                val largeurLibelle =
                    (maxWidth - MARGE_PILULE * 2 - Dimens.Space1 * (nombre - 1)) / nombre - MARGE_PASTILLE_X * 2
                val compacte = with(densite) {
                    destinations.any { mesureur.measure(it.libelle, styleLibelle).size.width > largeurLibelle.toPx() }
                }
                Row(
                    modifier = Modifier
                        .heightIn(min = Dimens.NavBarHeight)
                        // Chaque onglet prend toute la hauteur : la pastille aussi, et toute la colonne est touchable.
                        .height(IntrinsicSize.Min)
                        // Petite marge entre la pastille et le bord de la pilule, comme chez Instagram.
                        .padding(MARGE_PILULE)
                        .selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.Space1),
                ) {
                    destinations.forEachIndexed { index, destination ->
                        val selectionne = index == selection
                        ItemNavigation(
                            destination = destination,
                            selectionne = selectionne,
                            libelleVisible = !compacte || selectionne,
                            onClick = { onSelection(index) },
                            // En mode compact, l'onglet actif est mesuré d'abord à la taille de son libellé,
                            // les autres se partagent le reste.
                            modifier = if (compacte && selectionne) Modifier else Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ItemNavigation(
    destination: DestinationNav,
    selectionne: Boolean,
    libelleVisible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = CocooningTheme.motion
    // Grande pastille `carte` (lavande pâle) derrière l'icône et le libellé de l'onglet actif,
    // presque toute la hauteur de la pilule ; elle apparaît en fondu.
    val fondPastille by animateColorAsState(
        targetValue = if (selectionne) scheme.surfaceVariant else Color.Transparent,
        animationSpec = motion.moyenne(),
        label = "pastille",
    )
    val couleurIcone = if (selectionne) scheme.primary else scheme.onSurfaceVariant
    val couleurTexte = if (selectionne) scheme.primary else scheme.onSurfaceVariant

    Column(
        modifier = modifier
            .fillMaxHeight()
            .heightIn(min = Dimens.MinTouchTarget)
            .widthIn(min = Dimens.MinTouchTarget)
            // L'onde du toucher suit aussi la forme de la pastille.
            .clip(CocoShapes.Pilule)
            .background(fondPastille)
            .selectable(selected = selectionne, onClick = onClick, role = Role.Tab)
            .semantics(mergeDescendants = true) {
                if (!libelleVisible) contentDescription = destination.libelle
                if (destination.badge > 0) stateDescription = "${destination.badge} non lus"
            }
            .padding(horizontal = MARGE_PASTILLE_X, vertical = Dimens.Space1),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        BadgedBox(
            badge = {
                if (destination.badge > 0) {
                    // Le nombre grandit avec le texte jusqu'à 150 % seulement : au-delà, le badge
                    // couvrirait l'icône voisine. TalkBack l'annonce en entier (« 3 non lus »).
                    val densite = LocalDensity.current
                    CompositionLocalProvider(
                        LocalDensity provides Density(densite.density, densite.fontScale.coerceAtMost(1.5f)),
                    ) {
                        Badge(containerColor = scheme.secondary, contentColor = scheme.onSecondary) {
                            Text(if (destination.badge > 99) "99+" else destination.badge.toString())
                        }
                    }
                }
            },
        ) {
            Icon(
                destination.icone,
                contentDescription = null,
                tint = couleurIcone,
                modifier = Modifier.size(Dimens.IconSize),
            )
        }
        if (libelleVisible) {
            Text(
                text = destination.libelle,
                style = MaterialTheme.typography.labelSmall,
                color = couleurTexte,
                textAlign = TextAlign.Center,
                // Jamais coupé au milieu d'un mot : un mot par ligne au plus.
                softWrap = false,
                modifier = Modifier.padding(top = Dimens.Space1),
            )
        }
    }
}

/** Marge entre le bord de la pilule et la pastille de l'onglet actif. */
private val MARGE_PILULE = 5.dp
/** Marge intérieure de la pastille, de chaque côté du libellé. */
private val MARGE_PASTILLE_X = Dimens.Space3

@CocoPreviews
@Composable
private fun CocoNavigationBarPreview() {
    CocooningTheme {
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
            CocoNavigationBar(destinations = destinationsPrincipales(nonLus = 3), selection = 1, onSelection = {})
            CocoNavigationBar(destinations = destinationsPrincipales(nonLus = 128), selection = 3, onSelection = {})
        }
    }
}

/** La barre posée sur un contenu qui défile derrière elle, comme dans l'application. */
@CocoPreviews
@Composable
private fun CocoNavigationBarSurContenuPreview() {
    CocooningTheme {
        Box(Modifier.fillMaxWidth().height(260.dp).background(MaterialTheme.colorScheme.background)) {
            Column(Modifier.fillMaxSize().padding(Dimens.Space5), verticalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
                repeat(4) { CocoCard(titre = "Carte ${it + 1}", modifier = Modifier.fillMaxWidth()) { Text("Contenu qui passe sous la barre.") } }
            }
            CocoNavigationBar(
                destinations = destinationsPrincipales(nonLus = 2),
                selection = 0,
                onSelection = {},
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}
