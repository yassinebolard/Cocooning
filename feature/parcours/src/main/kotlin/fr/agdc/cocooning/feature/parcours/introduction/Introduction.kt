package fr.agdc.cocooning.feature.parcours.introduction

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import fr.agdc.cocooning.designsystem.Baloo2
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Courbes
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin

// Couleurs de l'icône (res/drawable/ic_launcher_*.xml) : l'introduction prolonge l'icône, en clair
// comme en sombre. Blanc sur #6B4FC4 : contraste 6,1:1.
private val LavandeHaut = Color(0xFF6B4FC4)
private val LavandeBas = Color(0xFF4E35A3)
private val Rose = Color(0xFFF5A3C4)
private val Blanc = Color.White
private val FondIntroduction = Brush.verticalGradient(listOf(LavandeHaut, LavandeBas))

// Les deux moitiés du cœur de l'icône, dans sa grille de 108 (ic_launcher_foreground.xml). Elles
// partent du haut, au milieu, et descendent en miroir jusqu'à la pointe.
private const val MOITIE_GAUCHE = "M52,40 C46,31 31,32.5 31,47 C31,59 42,68 52.5,76"
private const val MOITIE_DROITE = "M56,40 C62,31 77,32.5 77,47 C77,59 66,68 55.5,76"
// Le cœur tient dans le carré 28..80 de la grille : c'est ce carré que l'on dessine.
private const val CADRE_ORIGINE = 28f
private const val CADRE_COTE = 52f
private const val EPAISSEUR = 8f
/** Pointe du cœur, en fraction du carré dessiné. */
private val PointeCoeur = Offset(26f / CADRE_COTE, 48f / CADRE_COTE)

/**
 * Introduction de Cocooning : au premier lancement, avant l'accueil, et depuis Réglages.
 *
 * L'icône se forme (les deux moitiés du cœur se tracent en miroir), une goutte tombe et son onde
 * fait apparaître le nom, puis six cartes à balayer présentent l'appli. Toucher l'ouverture la
 * passe ; « Passer » quitte la visite. Mouvement réduit : rien ne bouge, tout s'affiche d'emblée.
 *
 * @param onTerminee appelé par « Passer » ou par le bouton de la dernière carte.
 * @param libelleFin libellé du bouton de la dernière carte.
 */
@Composable
fun Introduction(onTerminee: () -> Unit, modifier: Modifier = Modifier, libelleFin: String = "C'est parti") {
    var visite by rememberSaveable { mutableStateOf(false) }
    IconesBarreClaires()
    Box(modifier.fillMaxSize().background(FondIntroduction)) {
        Crossfade(targetState = visite, animationSpec = CocooningTheme.motion.longue(), label = "introduction") { enVisite ->
            if (enVisite) {
                Visite(onTerminee = onTerminee, libelleFin = libelleFin)
            } else {
                Ouverture(onFin = { visite = true })
            }
        }
    }
}

/** Icônes de la barre d'état en blanc sur la lavande, rendues telles qu'elles étaient en sortant. */
@Composable
private fun IconesBarreClaires() {
    val vue = LocalView.current
    if (vue.isInEditMode) return
    DisposableEffect(vue) {
        val fenetre = (vue.context as? Activity)?.window
        val controle = fenetre?.let { WindowCompat.getInsetsController(it, vue) }
        val avant = controle?.isAppearanceLightStatusBars
        val avantNav = controle?.isAppearanceLightNavigationBars
        controle?.isAppearanceLightStatusBars = false
        controle?.isAppearanceLightNavigationBars = false
        onDispose {
            if (avant != null) controle.isAppearanceLightStatusBars = avant
            if (avantNav != null) controle.isAppearanceLightNavigationBars = avantNav
        }
    }
}

// Ouverture ---------------------------------------------------------------------------------------

@Composable
private fun Ouverture(onFin: () -> Unit) {
    val coupees = CocooningTheme.motion.animationsCoupees
    val depart = if (coupees) 1f else 0f
    val trace = remember { Animatable(depart) }
    val battement = remember { Animatable(1f) }
    val chute = remember { Animatable(depart) }
    val onde = remember { Animatable(depart) }
    val fin by rememberUpdatedState(onFin)
    LaunchedEffect(Unit) {
        if (coupees) {
            delay(ChronologieOuverture.PAUSE_REDUITE.toLong())
        } else {
            trace.animateTo(1f, tween(ChronologieOuverture.TRACE, easing = Courbes.Standard))
            battement.animateTo(1.12f, tween(ChronologieOuverture.BATTEMENT / 2, easing = Courbes.Sortie))
            battement.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium))
            chute.animateTo(1f, tween(ChronologieOuverture.CHUTE, easing = FastOutLinearInEasing))
            onde.animateTo(1f, tween(ChronologieOuverture.ONDE, easing = Courbes.Entree))
            delay(ChronologieOuverture.PAUSE.toLong())
        }
        fin()
    }

    var origine by remember { mutableStateOf(Offset.Zero) }
    var pointe by remember { mutableStateOf(Offset.Unspecified) }
    var centreNom by remember { mutableStateOf(Offset.Unspecified) }
    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { origine = it.positionInRoot() }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = "Passer",
                onClick = { fin() },
            )
            // La goutte et son onde, entre le cœur et le nom.
            .drawWithContent {
                drawContent()
                if (pointe.isSpecified() && centreNom.isSpecified()) {
                    val a = pointe - origine
                    val b = centreNom - origine
                    if (chute.value > 0f && onde.value == 0f) {
                        val p = chute.value
                        dessinerGoutte(Offset(a.x, a.y + (b.y - a.y) * p), 9.dp.toPx(), alpha = 1f - 0.3f * p)
                    }
                    val o = onde.value
                    if (o > 0f && o < 1f) {
                        val rayon = size.width * 0.55f * o
                        drawCircle(Blanc.copy(alpha = 0.55f * (1f - o)), rayon, b, style = Stroke(2.dp.toPx()))
                        drawCircle(Blanc.copy(alpha = 0.35f * (1f - o)), rayon * 0.62f, b, style = Stroke(1.5.dp.toPx()))
                    }
                }
            },
    ) {
        Column(
            Modifier.align(Alignment.Center).padding(horizontal = Dimens.Space6),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.Space12),
        ) {
            Coeur(
                trace = trace.value,
                modifier = Modifier
                    .size(168.dp)
                    .graphicsLayer {
                        scaleX = battement.value
                        scaleY = battement.value
                    }
                    .onGloballyPositioned {
                        val p = it.positionInRoot()
                        pointe = Offset(p.x + it.size.width * PointeCoeur.x, p.y + it.size.height * PointeCoeur.y)
                    },
            )
            NomRevele(
                onde = onde.value,
                modifier = Modifier.onGloballyPositioned {
                    val p = it.positionInRoot()
                    centreNom = Offset(p.x + it.size.width / 2f, p.y + it.size.height / 2f)
                },
            )
        }
    }
}

private fun Offset.isSpecified() = this != Offset.Unspecified

/** Une goutte d'eau, pointe en haut, centrée sur le bas de son rond. */
private fun DrawScope.dessinerGoutte(centre: Offset, rayon: Float, alpha: Float) {
    val goutte = Path().apply {
        moveTo(centre.x, centre.y - rayon * 2.4f)
        cubicTo(centre.x + rayon * 0.4f, centre.y - rayon * 1.4f, centre.x + rayon, centre.y - rayon * 0.6f, centre.x + rayon, centre.y)
        cubicTo(centre.x + rayon, centre.y + rayon * 1.33f, centre.x - rayon, centre.y + rayon * 1.33f, centre.x - rayon, centre.y)
        cubicTo(centre.x - rayon, centre.y - rayon * 0.6f, centre.x - rayon * 0.4f, centre.y - rayon * 1.4f, centre.x, centre.y - rayon * 2.4f)
        close()
    }
    drawPath(goutte, Blanc.copy(alpha = alpha))
}

/** Le nom, dévoilé par un cercle qui grandit depuis son centre, comme une onde. */
@Composable
private fun NomRevele(onde: Float, modifier: Modifier = Modifier) {
    val style = MaterialTheme.typography.displayLarge.copy(fontFamily = Baloo2, color = Blanc, textAlign = TextAlign.Center)
    BasicText(
        text = "Cocooning",
        style = style,
        maxLines = 1,
        // À 200 %, le nom réduit pour tenir sur une ligne plutôt que de se couper.
        autoSize = TextAutoSize.StepBased(minFontSize = 24.sp, maxFontSize = style.fontSize),
        modifier = modifier
            .semantics { heading() }
            .graphicsLayer {
                val e = 0.9f + 0.1f * onde
                scaleX = e
                scaleY = e
            }
            .drawWithContent {
                if (onde >= 1f) {
                    drawContent()
                } else if (onde > 0f) {
                    val rayon = hypot(size.width, size.height) / 2f * onde
                    val cercle = Path().apply { addOval(androidx.compose.ui.geometry.Rect(center, rayon)) }
                    clipPath(cercle) { this@drawWithContent.drawContent() }
                }
            },
    )
}

/**
 * Le cœur de l'icône : deux moitiés tracées en miroir. [trace] va de 0 (rien) à 1 (cœur complet).
 */
@Composable
private fun Coeur(trace: Float, modifier: Modifier = Modifier) {
    val gauche = remember { PathParser().parsePathString(MOITIE_GAUCHE).toPath() }
    val droite = remember { PathParser().parsePathString(MOITIE_DROITE).toPath() }
    val mesure = remember { PathMeasure() }
    Canvas(modifier.clearAndSetSemantics { contentDescription = "Cocooning" }) {
        if (trace <= 0f) return@Canvas
        val echelle = size.minDimension / CADRE_COTE
        scale(echelle, pivot = Offset.Zero) {
            translate(-CADRE_ORIGINE, -CADRE_ORIGINE) {
                for ((chemin, couleur) in listOf(gauche to Blanc, droite to Rose)) {
                    val morceau = if (trace >= 1f) {
                        chemin
                    } else {
                        Path().also { mesure.setPath(chemin, false); mesure.getSegment(0f, mesure.length * trace, it, true) }
                    }
                    drawPath(morceau, couleur, style = Stroke(EPAISSEUR, cap = StrokeCap.Round))
                }
            }
        }
    }
}

// Visite -----------------------------------------------------------------------------------------

@Composable
private fun Visite(onTerminee: () -> Unit, libelleFin: String) {
    val pages = PagesIntroduction.toutes
    val etat = rememberPagerState { pages.size }
    val portee = rememberCoroutineScope()
    val coupees = CocooningTheme.motion.animationsCoupees
    val derniere = etat.currentPage == pages.lastIndex
    val allerA: (Int) -> Unit = { page ->
        portee.launch { if (coupees) etat.scrollToPage(page) else etat.animateScrollToPage(page) }
    }
    BackHandler(enabled = etat.currentPage > 0) { allerA(etat.currentPage - 1) }

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        Box(
            Modifier.fillMaxWidth().heightIn(min = Dimens.MinTouchTarget).padding(horizontal = Dimens.Space2),
            contentAlignment = Alignment.CenterEnd,
        ) {
            if (!derniere) {
                TextButton(onClick = onTerminee) {
                    Text("Passer", style = MaterialTheme.typography.labelLarge, color = Blanc)
                }
            }
        }
        HorizontalPager(state = etat, modifier = Modifier.weight(1f).fillMaxWidth()) { index ->
            CartePage(pages[index], index, active = etat.settledPage == index)
        }
        Points(nombre = pages.size, courante = etat.currentPage, modifier = Modifier.align(Alignment.CenterHorizontally))
        Button(
            onClick = { if (derniere) onTerminee() else allerA(etat.currentPage + 1) },
            colors = ButtonDefaults.buttonColors(containerColor = Blanc, contentColor = LavandeBas),
            modifier = Modifier
                .fillMaxWidth()
                .padding(Dimens.Space6)
                .heightIn(min = Dimens.ComfortTarget),
        ) {
            Text(if (derniere) libelleFin else "Suivant", style = MaterialTheme.typography.labelLarge)
            if (!derniere) {
                Spacer(Modifier.width(Dimens.Space2))
                Icon(CocoIcons.Chevron, contentDescription = null, modifier = Modifier.size(Dimens.IconSizeSmall))
            }
        }
    }
}

@Composable
private fun CartePage(page: PageIntroduction, index: Int, active: Boolean) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = maxHeight)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimens.Space8, vertical = Dimens.Space4),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Pictogramme(page, active, Modifier.size(128.dp))
            Spacer(Modifier.height(Dimens.Space4))
            // L'exemple en image, carte arrondie et inclinée, pour expliquer sans phrase.
            IllustrationCarte(page.sujet, active, inclinaisonIllustration(index))
            Spacer(Modifier.height(Dimens.Space8))
            Text(
                page.titre,
                style = MaterialTheme.typography.headlineLarge,
                color = Blanc,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(Dimens.Space3))
            Text(page.ligne, style = MaterialTheme.typography.bodyLarge, color = Blanc, textAlign = TextAlign.Center)
        }
    }
}

/** Le temps d'une boucle de 0 à 1, ou [repos] quand la carte n'est pas à l'écran ou en mouvement réduit. */
@Composable
private fun tempsBoucle(anime: Boolean, duree: Int, repos: Float): Float {
    if (!anime) return repos
    val transition = rememberInfiniteTransition(label = "pictogramme")
    val t by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(duree, easing = LinearEasing)), label = "temps")
    return t
}

@Composable
private fun Pictogramme(page: PageIntroduction, active: Boolean, modifier: Modifier = Modifier) {
    val animation = page.animation
    val coupees = CocooningTheme.motion.animationsCoupees
    val anime = active && !coupees
    val entree = remember { Animatable(if (coupees) 1f else 0.6f) }
    LaunchedEffect(active, coupees) {
        when {
            coupees -> entree.snapTo(1f)
            active -> {
                entree.snapTo(0.6f)
                entree.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessLow))
            }
        }
    }
    val t = when (animation) {
        AnimationPictogramme.Ecriture -> tempsBoucle(anime, 1200, repos = 0f)
        AnimationPictogramme.Anneau -> tempsBoucle(anime, 2400, repos = 0.75f)
        AnimationPictogramme.Ondes -> tempsBoucle(anime, 1600, repos = -1f)
        AnimationPictogramme.Balancement -> tempsBoucle(anime, 2400, repos = 0f)
        AnimationPictogramme.Battement -> tempsBoucle(anime, 1400, repos = 0f)
    }
    Box(modifier.clipToBounds(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            when (animation) {
                AnimationPictogramme.Ondes -> if (t >= 0f) {
                    for (k in 0..1) {
                        val p = (t + k / 2f) % 1f
                        drawCircle(Blanc.copy(alpha = 0.45f * (1f - p)), r * (0.5f + 0.5f * p), style = Stroke(3.dp.toPx()))
                    }
                }
                AnimationPictogramme.Anneau -> {
                    val epaisseur = 6.dp.toPx()
                    val rayon = r * 0.88f
                    val coin = Offset(center.x - rayon, center.y - rayon)
                    val taille = androidx.compose.ui.geometry.Size(rayon * 2, rayon * 2)
                    drawArc(Blanc.copy(alpha = 0.2f), 0f, 360f, false, coin, taille, style = Stroke(epaisseur))
                    drawArc(Rose, -90f, 360f * t, false, coin, taille, style = Stroke(epaisseur, cap = StrokeCap.Round))
                }
                else -> Unit
            }
            drawCircle(Blanc.copy(alpha = 0.14f), r * 0.7f)
        }
        val echelle = entree.value
        val contenu = Modifier.graphicsLayer {
            scaleX = echelle
            scaleY = echelle
            if (animation == AnimationPictogramme.Balancement) rotationZ = 7f * sin(2f * PI.toFloat() * t)
        }
        when (animation) {
            AnimationPictogramme.Battement -> {
                // Double battement, comme un cœur : deux bosses dans la première moitié de la boucle.
                val bosse = (sin(PI.toFloat() * (t * 4f).coerceAtMost(2f))).let { if (it > 0f) it else -it }
                val b = 1f + 0.08f * bosse
                Coeur(1f, contenu.size(112.dp).graphicsLayer { scaleX = b; scaleY = b })
            }
            else -> Box(contenu, contentAlignment = Alignment.Center) {
                Icon(iconeDe(page.sujet), contentDescription = null, tint = Blanc, modifier = Modifier.size(72.dp))
                if (animation == AnimationPictogramme.Ecriture) PointsEcriture(t, Modifier.align(Alignment.Center))
            }
        }
    }
}

private fun iconeDe(sujet: Sujet): ImageVector = when (sujet) {
    Sujet.Messages -> CocoIcons.Bulle
    Sujet.Cycle -> CocoIcons.Cycle
    Sujet.Sos -> CocoIcons.Alerte
    Sujet.Notes -> CocoIcons.Note
    Sujet.Calendrier -> CocoIcons.Agenda
    Sujet.Couple -> CocoIcons.Maison
}

/** Trois points dans la bulle qui sautent l'un après l'autre. */
@Composable
private fun PointsEcriture(t: Float, modifier: Modifier = Modifier) {
    Canvas(modifier.size(72.dp)) {
        val ecart = 9.dp.toPx()
        for (i in 0..2) {
            val phase = ((t - i * 0.15f) % 1f + 1f) % 1f
            val saut = if (phase < 0.4f) sin(PI.toFloat() * phase / 0.4f) else 0f
            drawCircle(
                Blanc,
                radius = 2.5.dp.toPx(),
                center = Offset(center.x + (i - 1) * ecart, center.y - 1.dp.toPx() - saut * 4.dp.toPx()),
            )
        }
    }
}

/** Points de la visite : la carte courante en pilule. */
@Composable
private fun Points(nombre: Int, courante: Int, modifier: Modifier = Modifier) {
    Row(
        modifier.clearAndSetSemantics { contentDescription = "Carte ${courante + 1} sur $nombre" },
        horizontalArrangement = Arrangement.spacedBy(Dimens.Space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(nombre) { i ->
            val largeur by animateDpAsState(if (i == courante) 24.dp else 8.dp, CocooningTheme.motion.courte(), label = "point")
            Box(
                Modifier
                    .size(width = largeur, height = 8.dp)
                    .background(if (i == courante) Blanc else Blanc.copy(alpha = 0.4f), CircleShape),
            )
        }
    }
}

@CocoPreviews
@Composable
private fun IntroductionPreview() {
    CocooningTheme { Introduction(onTerminee = {}) }
}
