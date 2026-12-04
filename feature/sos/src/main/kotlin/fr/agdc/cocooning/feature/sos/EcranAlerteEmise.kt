package fr.agdc.cocooning.feature.sos

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocoShapes
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoAide
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.CocoCard
import fr.agdc.cocooning.designsystem.components.CocoIconButton
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import fr.agdc.cocooning.feature.sos.domaine.AlerteEmise
import fr.agdc.cocooning.feature.sos.domaine.PointSos
import fr.agdc.cocooning.feature.sos.domaine.RaisonFin
import kotlin.math.roundToInt

/**
 * Écran de l'alerte envoyée, allégé mais sérieux (aucun emoji) : titre, ce qui est arrivé (envoyée,
 * reçue, vue), la position partagée, SMS, 112 et appel du partenaire, puis « Arrêter l'alerte ».
 * Les explications sont derrière le « ? » ; les états critiques restent visibles en une ligne.
 *
 * @param emise nulle le temps que le service crée l'alerte.
 * @param economie batterie à 15 % ou moins (cahier 6.9) : fond noir, rien d'inutile. L'écran
 * prend alors les couleurs du thème sombre, faites pour un fond foncé : en thème clair, les
 * étapes (Envoyée, Reçue, Vue) et les boutons restaient foncés sur le noir.
 */
@Composable
internal fun EcranAlerteEmise(
    emise: AlerteEmise?,
    partenaire: String,
    numeroConnu: Boolean,
    maintenant: Long,
    annonce: String?,
    economie: Boolean = false,
    confirmerSansCode: Boolean,
    onSms: () -> Unit,
    onAppeler112: () -> Unit,
    onAppelerPartenaire: () -> Unit,
    onArreter: () -> Unit,
    onConfirmerSansCode: () -> Unit,
    onAnnulerSansCode: () -> Unit,
    onFermer: () -> Unit,
    onRetour: () -> Unit,
    onPartagerEnDirect: (() -> Unit)? = null,
) {
    val sombre = economie || isSystemInDarkTheme()
    // Icônes de la barre d'état claires sur le noir de l'économie (l'heure restait noire sur noir).
    val vue = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(sombre) {
        val fenetre = (vue.context as? android.app.Activity)?.window
        if (fenetre != null) {
            val clairs = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            fenetre.insetsController?.setSystemBarsAppearance(if (sombre) 0 else clairs, clairs)
        }
        onDispose { }
    }
    // Toujours le même thème imbriqué : passer en économie ne recrée pas l'écran (défilement gardé).
    CocooningTheme(sombre = sombre) {
        ContenuAlerteEmise(
            emise, partenaire, numeroConnu, maintenant, annonce, economie, confirmerSansCode, onSms, onAppeler112,
            onAppelerPartenaire, onArreter, onConfirmerSansCode, onAnnulerSansCode, onFermer, onRetour, onPartagerEnDirect,
        )
    }
}

@Composable
private fun ContenuAlerteEmise(
    emise: AlerteEmise?,
    partenaire: String,
    numeroConnu: Boolean,
    maintenant: Long,
    annonce: String?,
    economie: Boolean,
    confirmerSansCode: Boolean,
    onSms: () -> Unit,
    onAppeler112: () -> Unit,
    onAppelerPartenaire: () -> Unit,
    onArreter: () -> Unit,
    onConfirmerSansCode: () -> Unit,
    onAnnulerSansCode: () -> Unit,
    onFermer: () -> Unit,
    onRetour: () -> Unit,
    // « Partager en direct » n'est plus affiché : hors V1 (COULD). Le paramètre reste pour l'appelant.
    @Suppress("UNUSED_PARAMETER") onPartagerEnDirect: (() -> Unit)?,
) {
    val scheme = MaterialTheme.colorScheme
    // Couleur des textes et icônes sans couleur propre, y compris la croix du haut : sans elle,
    // la croix restait noire, invisible sur le noir de l'économie et sur le fond du thème sombre.
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.material3.LocalContentColor provides if (economie) Color.White else scheme.onBackground,
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (economie) Color.Black else scheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Dimens.Space5, vertical = Dimens.Space5),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space4),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.Space2),
        ) {
            CocoIconButton(icone = CocoIcons.Fermer, contentDescription = "Revenir à l'appli, l'alerte continue", onClick = onRetour)
            if (emise?.test == true) PastilleTest()
            Spacer(Modifier.weight(1f))
            CocoAide("Alerte S.O.S", aideAlerteEmise(emise, partenaire, numeroConnu, economie))
        }
        EnTete(emise, partenaire)
        if (emise != null) {
            Etapes(emise, partenaire, maintenant)
            // États critiques : toujours visibles, en une ligne.
            if (emise.enCours && emise.envoyeeLe == null && emise.echecEnvoi) {
                LigneCritique(CocoIcons.Alerte, "Pas de réseau · nouvel essai toutes les 10 s")
            }
            if (emise.enCours && economie) {
                LigneCritique(CocoIcons.Batterie, "Batterie faible · position moins souvent")
            }
            CartePosition(emise.derniere, maintenant)
            if (emise.enCours) {
                val secours = emise.secoursPropose(maintenant)
                if (secours) LigneCritique(CocoIcons.Alerte, titreSecours(emise, partenaire))
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.Space2),
                ) {
                    TuileAction(
                        icone = CocoIcons.Envoyer,
                        libelle = "SMS",
                        description = "Envoyer un SMS de secours avec ta position",
                        onClick = onSms,
                        miseEnAvant = secours,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                    TuileAction(
                        icone = CocoIcons.Telephone,
                        libelle = "112",
                        description = "Appeler le 112",
                        onClick = onAppeler112,
                        miseEnAvant = secours,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                    TuileAction(
                        icone = CocoIcons.Telephone,
                        libelle = partenaire,
                        description = "Appeler $partenaire",
                        onClick = onAppelerPartenaire,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
                Button(
                    onClick = onArreter,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CocooningTheme.cocoon.sos,
                        contentColor = CocooningTheme.cocoon.onSos,
                    ),
                    shape = CocoShapes.Pilule,
                    modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.ComfortTarget),
                ) {
                    Text("Arrêter l'alerte", style = MaterialTheme.typography.titleMedium)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.Space2),
                    modifier = Modifier.clearAndSetSemantics {
                        contentDescription = if (emise.test) TEXTE_ARRET_ESSAI else TEXTE_ARRET_CODE
                    },
                ) {
                    Icon(CocoIcons.Cadenas, contentDescription = null, modifier = Modifier.size(Dimens.IconSizeSmall))
                    Text(
                        text = if (emise.test) "essai, sans code" else "code ou empreinte demandé",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (economie) Color.White else scheme.onSurfaceVariant,
                    )
                }
            } else {
                CocoButton(texte = "Fermer", onClick = onFermer, modifier = Modifier.fillMaxWidth())
            }
        }
        if (annonce != null) {
            Text(
                text = annonce,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
    }
    if (confirmerSansCode) {
        AlertDialog(
            onDismissRequest = onAnnulerSansCode,
            title = { Text("Arrêter sans code ?") },
            text = {
                Text("Ton téléphone n'a ni code ni empreinte : n'importe qui pourrait arrêter ton alerte. Ajoute un verrouillage dans les réglages d'Android pour l'éviter.")
            },
            confirmButton = { TextButton(onClick = onConfirmerSansCode) { Text("Arrêter l'alerte") } },
            dismissButton = { TextButton(onClick = onAnnulerSansCode) { Text("Continuer l'alerte") } },
        )
    }
}

private const val TEXTE_ARRET_ESSAI = "Alerte d'essai : elle s'arrête sans code."
private const val TEXTE_ARRET_CODE = "Ton code ou ton empreinte sera demandé, pour qu'un autre ne puisse pas l'arrêter."

/** Ce qui est derrière le « ? » : les explications retirées de l'écran. */
internal fun aideAlerteEmise(emise: AlerteEmise?, partenaire: String, numeroConnu: Boolean, economie: Boolean): List<String> = buildList {
    if (emise?.test == true) {
        add("C'est un essai : $partenaire le voit marqué TEST.")
    } else {
        add("Reste à l'abri si tu peux. $partenaire voit ta position sur une carte.")
    }
    add(
        if (economie) {
            "Batterie faible : ta position part moins souvent pour tenir plus longtemps. L'alerte reste active."
        } else {
            "Ta position est partagée toutes les 10 secondes."
        },
    )
    add(
        if (numeroConnu) {
            "SMS : le message part avec un lien vers ta position."
        } else {
            "SMS : le message part avec un lien vers ta position. Choisis le contact de $partenaire dans Réglages > S.O.S pour qu'il soit déjà rempli."
        },
    )
    add(if (emise?.test == true) TEXTE_ARRET_ESSAI else TEXTE_ARRET_CODE)
    add("La croix te ramène à l'appli : l'alerte continue.")
}

/** Une ligne courte, visible, pour ce qui demande d'agir (pas de réseau, batterie, pas encore vue). */
@Composable
private fun LigneCritique(icone: ImageVector, texte: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(CocooningTheme.cocoon.sosDouce, CocoShapes.Pilule)
            .padding(horizontal = Dimens.Space4, vertical = Dimens.Space2)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.Space2),
    ) {
        Icon(icone, contentDescription = null, tint = CocooningTheme.cocoon.onSosDouce, modifier = Modifier.size(Dimens.IconSizeSmall))
        Text(texte, style = MaterialTheme.typography.bodyMedium, color = CocooningTheme.cocoon.onSosDouce)
    }
}

private fun titreSecours(emise: AlerteEmise, partenaire: String) = when {
    emise.envoyeeLe == null -> "Pas encore partie : SMS ou 112"
    emise.recueLe == null -> "Pas encore reçue par $partenaire : SMS ou 112"
    else -> "Pas encore vue par $partenaire : SMS ou 112"
}

@Composable
private fun EnTete(emise: AlerteEmise?, partenaire: String) {
    val titre = when {
        emise == null -> "Envoi de l'alerte…"
        !emise.enCours -> "Alerte arrêtée"
        else -> "Alerte envoyée"
    }
    val sousTitre = when {
        emise == null -> null
        !emise.enCours -> when (emise.raisonFin) {
            RaisonFin.Partenaire -> "close par $partenaire"
            RaisonFin.Phrase -> "close par ta phrase"
            RaisonFin.Repli -> "arrêtée après 72 h"
            RaisonFin.Essai, null -> "arrêt envoyé à $partenaire"
        }
        emise.test -> "à $partenaire · essai"
        else -> "à $partenaire · reste à l'abri"
    }
    // TalkBack lit les phrases complètes d'avant l'interface allégée.
    val lecture = when {
        emise == null -> titre
        !emise.enCours -> "Alerte arrêtée. " + when (emise.raisonFin) {
            RaisonFin.Partenaire -> "$partenaire l'a close avec ton code d'annulation."
            RaisonFin.Phrase -> "Close par ta phrase de sauvegarde."
            RaisonFin.Repli -> "Arrêtée seule au bout de 72 heures."
            RaisonFin.Essai, null -> "L'arrêt a été envoyé à $partenaire."
        }
        emise.test -> "Alerte d'essai envoyée à $partenaire. C'est un essai : $partenaire le voit marqué TEST."
        else -> "Alerte envoyée à $partenaire. Reste à l'abri si tu peux. $partenaire voit ta position sur une carte."
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dimens.Space1),
        modifier = Modifier.clearAndSetSemantics {
            heading()
            liveRegion = LiveRegionMode.Assertive
            contentDescription = lecture
        },
    ) {
        Icon(
            CocoIcons.Alerte,
            contentDescription = null,
            tint = CocooningTheme.cocoon.sos,
            modifier = Modifier.size(Dimens.Space12),
        )
        Text(text = titre, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        if (sousTitre != null) {
            Text(text = sousTitre, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        }
    }
}

/** Envoyée, reçue, vue (EF-SOS-07) : trois colonnes, icône, mot et état écrit avec l'heure. */
@Composable
private fun Etapes(emise: AlerteEmise, partenaire: String, maintenant: Long) {
    CocoCard(modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(Dimens.Space2),
        ) {
            Etape(
                mot = "Envoyée",
                heure = emise.envoyeeLe,
                attente = if (emise.echecEnvoi) "nouvel essai" else "en cours",
                lecture = when {
                    emise.envoyeeLe != null -> "Envoyée ${depuis(emise.envoyeeLe, maintenant)}"
                    emise.echecEnvoi -> "Pas encore partie : pas de réseau ? Nouvel essai toutes les 10 s."
                    else -> "Envoi en cours…"
                },
                maintenant = maintenant,
                modifier = Modifier.weight(1f),
            )
            Etape(
                mot = "Reçue",
                heure = emise.recueLe,
                attente = "en attente",
                lecture = emise.recueLe?.let { "Reçue par $partenaire ${depuis(it, maintenant)}" } ?: "Pas encore reçue par $partenaire",
                maintenant = maintenant,
                modifier = Modifier.weight(1f),
            )
            Etape(
                mot = "Vue",
                heure = emise.vueLe,
                attente = "en attente",
                lecture = emise.vueLe?.let { "Vue par $partenaire ${depuis(it, maintenant)}" } ?: "Pas encore vue",
                maintenant = maintenant,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun Etape(mot: String, heure: Long?, attente: String, lecture: String, maintenant: Long, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val fait = heure != null
    Column(
        modifier = modifier.clearAndSetSemantics { contentDescription = lecture },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dimens.Space1),
    ) {
        Icon(
            imageVector = if (fait) CocoIcons.Coche else CocoIcons.Cloche,
            contentDescription = null,
            tint = if (fait) scheme.primary else scheme.onSurfaceVariant,
            modifier = Modifier.size(Dimens.IconSize),
        )
        Text(
            text = mot,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = if (fait) FontWeight.SemiBold else FontWeight.Normal),
            textAlign = TextAlign.Center,
        )
        Text(
            text = if (heure != null) ecoule(heure, maintenant) else attente,
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** Position : « ± 12 m · il y a 8 s ». */
@Composable
private fun CartePosition(point: PointSos?, maintenant: Long) {
    val lecture = if (point == null) {
        "Recherche de ta position…"
    } else {
        "Position partagée à ${point.precision.roundToInt()} m près, mesurée ${depuis(point.mesureeLe, maintenant)}"
    }
    CocoCard(modifier = Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = lecture }) {
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.Space3), verticalAlignment = Alignment.CenterVertically) {
            Icon(CocoIcons.Repere, contentDescription = null, modifier = Modifier.size(Dimens.IconSize))
            Text(
                text = if (point == null) "Recherche de ta position…" else "± ${point.precision.roundToInt()} m · ${depuis(point.mesureeLe, maintenant)}",
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

/** Tuile d'action : icône et un mot. [miseEnAvant] quand le partenaire n'a pas encore vu l'alerte. */
@Composable
private fun TuileAction(
    icone: ImageVector,
    libelle: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    miseEnAvant: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = if (miseEnAvant) scheme.primaryContainer else scheme.surfaceContainerHigh,
        contentColor = if (miseEnAvant) scheme.onPrimaryContainer else scheme.onSurface,
        modifier = modifier
            .heightIn(min = Dimens.ComfortTarget)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                onClick { onClick(); true }
            },
    ) {
        Column(
            modifier = Modifier.padding(vertical = Dimens.Space3, horizontal = Dimens.Space2),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.Space1, Alignment.CenterVertically),
        ) {
            Icon(icone, contentDescription = null, modifier = Modifier.size(Dimens.IconSize))
            Text(libelle, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun PastilleTest() {
    Text(
        text = "TEST",
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        color = CocooningTheme.cocoon.onSos,
        modifier = Modifier
            .background(CocooningTheme.cocoon.sos, CocoShapes.Pilule)
            .padding(horizontal = Dimens.Space3, vertical = Dimens.Space1),
    )
}

/** « à l'instant », « 12 s », « 3 min » : l'état court d'une étape. */
internal fun ecoule(heure: Long, maintenant: Long): String {
    val secondes = ((maintenant - heure) / 1000).coerceAtLeast(0)
    return when {
        secondes < 5 -> "à l'instant"
        secondes < 60 -> "$secondes s"
        else -> "${secondes / 60} min"
    }
}

/** « à l'instant », « il y a 12 s », « il y a 3 min ». */
internal fun depuis(heure: Long, maintenant: Long): String {
    val secondes = ((maintenant - heure) / 1000).coerceAtLeast(0)
    return when {
        secondes < 5 -> "à l'instant"
        secondes < 60 -> "il y a $secondes s"
        else -> "il y a ${secondes / 60} min"
    }
}

private val ExempleEmise = AlerteEmise(
    id = "a",
    test = false,
    declencheeLe = 0,
    envoyeeLe = 600,
    recueLe = 1_400,
    derniere = PointSos(45.75, 4.83, 14f, 60_000),
)

@CocoPreviews
@Composable
private fun EcranAlerteEmisePreview() {
    CocooningTheme {
        EcranAlerteEmise(
            emise = ExempleEmise, partenaire = "Alex", numeroConnu = false, maintenant = 65_000, annonce = null,
            confirmerSansCode = false, onSms = {}, onAppeler112 = {}, onAppelerPartenaire = {}, onArreter = {},
            onConfirmerSansCode = {}, onAnnulerSansCode = {}, onFermer = {}, onRetour = {}, onPartagerEnDirect = {},
        )
    }
}

@Preview(name = "Économie extrême, thème clair", widthDp = 360, heightDp = 800)
@Preview(name = "Économie extrême, texte à 200 %", widthDp = 360, heightDp = 800, fontScale = 2f)
@Composable
private fun EcranAlerteEmiseEconomiePreview() {
    CocooningTheme(sombre = false) {
        EcranAlerteEmise(
            emise = ExempleEmise.copy(test = true), partenaire = "Alex", numeroConnu = true, maintenant = 65_000, annonce = null,
            economie = true, confirmerSansCode = false, onSms = {}, onAppeler112 = {}, onAppelerPartenaire = {}, onArreter = {},
            onConfirmerSansCode = {}, onAnnulerSansCode = {}, onFermer = {}, onRetour = {},
        )
    }
}

@Preview(name = "Vue, essai", widthDp = 360, heightDp = 800)
@Composable
private fun EcranAlerteEmiseVuePreview() {
    CocooningTheme {
        EcranAlerteEmise(
            emise = ExempleEmise.copy(test = true, vueLe = 5_000), partenaire = "Alex", numeroConnu = true, maintenant = 20_000,
            annonce = null, confirmerSansCode = false, onSms = {}, onAppeler112 = {}, onAppelerPartenaire = {}, onArreter = {},
            onConfirmerSansCode = {}, onAnnulerSansCode = {}, onFermer = {}, onRetour = {},
        )
    }
}
