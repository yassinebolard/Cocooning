package fr.agdc.cocooning.feature.notes

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.core.view.WindowCompat
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.luminance
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas as CanvasCompose
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import fr.agdc.cocooning.core.notes.domaine.Dessin
import fr.agdc.cocooning.core.notes.domaine.OutilDessin
import fr.agdc.cocooning.core.notes.domaine.Trait
import fr.agdc.cocooning.core.notes.domaine.gommer
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoIconButton
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/** Couleurs proposées pour dessiner (ARGB). */
private val ENCRES = listOf(0xFF261F3BL, 0xFF7A5AC8L, 0xFFD9467AL, 0xFF2E8B6AL, 0xFF2F6FD0L, 0xFFE8A33DL)
private val NOMS_ENCRES = listOf("Noir", "Lavande", "Framboise", "Sapin", "Bleu", "Ambre")
private val EPAISSEURS = listOf(0.006f, 0.012f, 0.024f)
private val NOMS_EPAISSEURS = listOf("Fin", "Moyen", "Épais")

private enum class Outil(val nom: String) { Stylo("Stylo"), Surligneur("Surligneur"), Gomme("Gomme") }

/** Les traits de [dessin] sur une feuille de [largeur] pixels de large, fond blanc compris si [fond]. */
internal fun DrawScope.dessiner(dessin: Dessin, enCours: Trait?, fond: Boolean = true) {
    if (fond) drawRect(Color.White)
    val l = size.width
    (dessin.traits + listOfNotNull(enCours)).forEach { t ->
        val surligneur = t.outil == OutilDessin.SURLIGNEUR
        val couleur = Color(t.couleur).copy(alpha = if (surligneur) 0.35f else 1f)
        val base = t.epaisseur * l * (if (surligneur) 3f else 1f)
        if (t.nombrePoints == 1) {
            drawCircle(couleur, radius = base / 2, center = Offset(t.points[0] * l, t.points[1] * l))
            return@forEach
        }
        for (i in 1 until t.nombrePoints) {
            val p = t.points[i * 3 + 2]
            drawLine(
                color = couleur,
                start = Offset(t.points[(i - 1) * 3] * l, t.points[(i - 1) * 3 + 1] * l),
                end = Offset(t.points[i * 3] * l, t.points[i * 3 + 1] * l),
                // Le stylet appuie plus fort : trait plus épais. Le doigt donne une pression fixe.
                strokeWidth = if (surligneur) base else base * (0.5f + p),
                cap = StrokeCap.Round,
                blendMode = if (surligneur) BlendMode.Multiply else BlendMode.SrcOver,
            )
        }
    }
}

/** Le dessin en PNG de [largeur] pixels de large, pour l'afficher dans la note et dans la liste. */
internal fun rendrePng(dessin: Dessin, largeur: Int = 1080): Triple<ByteArray, Int, Int> {
    val hauteur = (largeur * dessin.ratio).roundToInt()
    val image = ImageBitmap(largeur, hauteur)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, CanvasCompose(image), Size(largeur.toFloat(), hauteur.toFloat())) {
        dessiner(dessin, null)
    }
    val png = ByteArrayOutputStream().also { image.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    return Triple(png, largeur, hauteur)
}

/**
 * Feuille de dessin plein écran : stylo (sensible à la pression du stylet), surligneur, gomme
 * qui retire un trait entier, six encres, trois épaisseurs, annuler et rétablir.
 */
@Composable
internal fun EditeurDessin(initial: Dessin, onValider: (Dessin) -> Unit, onFermer: () -> Unit) {
    var dessin by remember { mutableStateOf(initial) }
    val defaits = remember { mutableStateListOf<Dessin>() }
    val refaits = remember { mutableStateListOf<Dessin>() }
    var outil by remember { mutableStateOf(Outil.Stylo) }
    var encre by remember { mutableStateOf(ENCRES.first()) }
    var epaisseur by remember { mutableStateOf(EPAISSEURS[1]) }
    var enCours by remember { mutableStateOf<Trait?>(null) }

    fun changer(nouveau: Dessin) {
        if (nouveau == dessin) return
        defaits += dessin
        refaits.clear()
        dessin = nouveau
    }

    Dialog(onDismissRequest = { onValider(dessin) }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        // Fenêtre à part : ses icônes de barre d'état suivent le fond clair ou sombre de la feuille.
        val fenetre = (LocalView.current.parent as? DialogWindowProvider)?.window
        val fondClair = MaterialTheme.colorScheme.surface.luminance() > 0.5f
        SideEffect {
            fenetre?.let {
                WindowCompat.getInsetsController(it, it.decorView).apply {
                    isAppearanceLightStatusBars = fondClair
                    isAppearanceLightNavigationBars = fondClair
                }
            }
        }
        Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
            // La fenêtre du dialogue va d'un bord à l'autre (decorFitsSystemWindows = false) : sans
            // ce retrait, l'en-tête passait sous la barre d'état, qui captait le tap sur Terminer.
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(Dimens.Space2)) {
                    CocoIconButton(icone = CocoIcons.Fermer, contentDescription = "Annuler le dessin", onClick = onFermer)
                    Text("Dessin", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    CocoIconButton(icone = CocoIcons.Annuler, contentDescription = "Annuler le dernier trait", enabled = defaits.isNotEmpty(), onClick = {
                        refaits += dessin
                        dessin = defaits.removeAt(defaits.lastIndex)
                    })
                    CocoIconButton(icone = CocoIcons.Retablir, contentDescription = "Rétablir", enabled = refaits.isNotEmpty(), onClick = {
                        defaits += dessin
                        dessin = refaits.removeAt(refaits.lastIndex)
                    })
                    CocoIconButton(icone = CocoIcons.Coche, contentDescription = "Terminer", tonal = true, onClick = { onValider(dessin) })
                }
                Box(Modifier.weight(1f).fillMaxWidth().padding(Dimens.Space3), contentAlignment = Alignment.Center) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f / dessin.ratio, matchHeightConstraintsFirst = true)
                            .border(Dimens.Filet, MaterialTheme.colorScheme.outlineVariant)
                            .semantics { contentDescription = "Feuille de dessin, ${dessin.traits.size} traits" }
                            .pointerInput(outil, encre, epaisseur) {
                                awaitEachGesture {
                                    val premier = awaitFirstDown()
                                    val l = size.width.toFloat()
                                    fun gommer(o: Offset) = changer(dessin.gommer(o.x / l, o.y / l, 0.03f))
                                    val points = mutableListOf<Float>()
                                    fun ajouter(o: Offset, pression: Float) {
                                        points += (o.x / l).coerceIn(0f, 1f)
                                        points += (o.y / l).coerceIn(0f, dessin.ratio)
                                        points += pression.coerceIn(0f, 1f)
                                    }
                                    val nomOutil = if (outil == Outil.Surligneur) OutilDessin.SURLIGNEUR else OutilDessin.STYLO
                                    if (outil == Outil.Gomme) gommer(premier.position) else {
                                        ajouter(premier.position, premier.pressure)
                                        enCours = Trait(nomOutil, encre, epaisseur, points.toList())
                                    }
                                    premier.consume()
                                    while (true) {
                                        val evenement = awaitPointerEvent()
                                        val doigt = evenement.changes.firstOrNull { it.id == premier.id } ?: break
                                        if (!doigt.pressed) break
                                        if (outil == Outil.Gomme) gommer(doigt.position) else {
                                            ajouter(doigt.position, doigt.pressure)
                                            enCours = Trait(nomOutil, encre, epaisseur, points.toList())
                                        }
                                        doigt.consume()
                                    }
                                    enCours?.let { changer(dessin.copy(traits = dessin.traits + it)) }
                                    enCours = null
                                }
                            },
                    ) { dessiner(dessin, enCours) }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.Space1),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.horizontalScroll(rememberScrollState()).padding(Dimens.Space2),
                ) {
                    Outil.entries.forEach { o ->
                        CocoIconButton(
                            icone = when (o) { Outil.Stylo -> CocoIcons.Crayon; Outil.Surligneur -> CocoIcons.Pinceau; Outil.Gomme -> CocoIcons.Gomme },
                            contentDescription = o.nom + if (o == outil) ", choisi" else "",
                            tonal = o == outil,
                            onClick = { outil = o },
                        )
                    }
                    ENCRES.forEachIndexed { i, c ->
                        val choisie = c == encre
                        Box(
                            Modifier
                                .size(Dimens.MinTouchTarget)
                                .padding(Dimens.Space2)
                                .clip(CircleShape)
                                .background(Color(c))
                                .border(if (choisie) Dimens.Space1 else Dimens.Filet, MaterialTheme.colorScheme.primary.takeIf { choisie } ?: MaterialTheme.colorScheme.outline, CircleShape)
                                .selectable(selected = choisie, role = Role.RadioButton, onClick = { encre = c })
                                .semantics { contentDescription = NOMS_ENCRES[i] },
                        )
                    }
                    EPAISSEURS.forEachIndexed { i, e ->
                        val choisie = e == epaisseur
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(Dimens.MinTouchTarget)
                                .clip(CircleShape)
                                .background(if (choisie) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                                .selectable(selected = choisie, role = Role.RadioButton, onClick = { epaisseur = e })
                                .semantics { contentDescription = NOMS_EPAISSEURS[i] },
                        ) {
                            Box(Modifier.size(Dimens.Space1 * (i + 1) * 2).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface))
                        }
                    }
                }
            }
        }
    }
}
