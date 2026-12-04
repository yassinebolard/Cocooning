package fr.agdc.cocooning.feature.verrou

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.agdc.cocooning.feature.verrou.domaine.RegleVerrou
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import fr.agdc.cocooning.feature.verrou.domaine.ResultatSaisie
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Écran du verrou (EF-CPT-01 et 07) : pavé de l'appli (pas le clavier du téléphone, qui pourrait
 * retenir la frappe), empreinte si elle est active, « Code oublié ? » si une phrase de sauvegarde
 * existe. L'empreinte est proposée d'elle-même une fois par verrouillage ; si elle échoue ou
 * n'existe plus, le pavé reste là (repli par le code).
 *
 * L'écran est le même qu'une alerte S.O.S soit en cours ou non (arrêt discret, cahier 6.8).
 *
 * @param sos le bouton S.O.S, fourni par l'appli : jamais derrière le code.
 */
@Composable
fun EcranVerrouRoute(verrou: Verrou, sos: @Composable () -> Unit) {
    val context = LocalContext.current
    val portee = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var attenteJusqua by remember { mutableLongStateOf(0L) }
    var maintenant by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var enCours by remember { mutableStateOf(false) }
    var empreinteProposee by remember { mutableStateOf(false) }
    var oubli by remember { mutableStateOf(EtapeOubli.Aucune) }
    var phraseDisponible by remember { mutableStateOf(false) }
    val etat by verrou.etat.collectAsStateWithLifecycle()
    val reglages = etat.reglages

    LaunchedEffect(Unit) {
        phraseDisponible = verrou.phraseDisponible()
        verrou.attenteRestante().takeIf { it > 0 }?.let { attenteJusqua = System.currentTimeMillis() + it }
    }
    LaunchedEffect(attenteJusqua) {
        while (System.currentTimeMillis() < attenteJusqua) {
            maintenant = System.currentTimeMillis()
            delay(1_000)
        }
        maintenant = System.currentTimeMillis()
    }
    val attente = (attenteJusqua - maintenant).coerceAtLeast(0)

    val empreinte: () -> Unit = empreinte@{
        if (!reglages.biometrie || !InviteBiometrie.disponible(context)) return@empreinte
        val chiffreur = verrou.chiffreurBiometrie()
        if (chiffreur == null) {
            portee.launch { verrou.biometrieInvalidee() }
            message = TextesVerrou.EMPREINTE_COUPEE
            return@empreinte
        }
        InviteBiometrie.afficher(
            context = context,
            titre = TextesVerrou.TITRE_INVITE,
            chiffreur = chiffreur,
            boutonRepli = TextesVerrou.CODE,
            surReussite = { prouve -> portee.launch { if (!verrou.ouvrirParBiometrie(prouve)) message = TextesVerrou.EMPREINTE_REFUSEE } },
            surEchec = { message = TextesVerrou.EMPREINTE_INDISPONIBLE },
        )
    }
    // Une seule invite automatique par verrouillage : certaines invites mettent l'activité en pause.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (!empreinteProposee) {
            empreinteProposee = true
            empreinte()
        }
    }

    val valider: () -> Unit = valider@{
        if (enCours || attente > 0 || code.length < RegleVerrou.CODE_MIN) return@valider
        enCours = true
        val saisi = code
        portee.launch {
            when (val r = verrou.essayerCode(saisi)) {
                ResultatSaisie.Bon -> Unit
                is ResultatSaisie.Faux -> message = TextesVerrou.faux(r.essaisLibres)
                is ResultatSaisie.Attendre -> {
                    message = TextesVerrou.TROP_D_ESSAIS
                    attenteJusqua = System.currentTimeMillis() + r.millisecondes
                }
            }
            code = ""
            enCours = false
        }
    }

    EcranVerrou(
        longueur = code.length,
        message = if (attente > 0) TextesVerrou.attendre(attente) else message,
        enCours = enCours,
        bloque = attente > 0,
        avecEmpreinte = reglages.biometrie,
        avecOubli = phraseDisponible,
        onChiffre = { chiffre ->
            if (code.length < RegleVerrou.CODE_MAX) code += chiffre
            message = null
        },
        onEffacer = { code = code.dropLast(1) },
        onValider = valider,
        onEmpreinte = empreinte,
        onOubli = { oubli = EtapeOubli.Phrase },
        sos = sos,
    )

    when (oubli) {
        EtapeOubli.Aucune -> Unit
        EtapeOubli.Phrase -> DialoguePhrase(
            onValider = verrou::essayerPhrase,
            onReussite = { oubli = EtapeOubli.NouveauCode },
            onFermer = { oubli = EtapeOubli.Aucune },
        )
        EtapeOubli.NouveauCode -> DialogueNouveauCode(
            titre = TextesVerrou.NOUVEAU_CODE,
            onValider = verrou::remplacerApresPhrase,
            // Pas d'abandon possible : la phrase est vérifiée, l'appli s'ouvre avec le nouveau code.
            onFini = { oubli = EtapeOubli.Aucune },
            annulable = false,
        )
    }
}

private enum class EtapeOubli { Aucune, Phrase, NouveauCode }

@Composable
fun EcranVerrou(
    longueur: Int,
    message: String?,
    enCours: Boolean,
    bloque: Boolean,
    avecEmpreinte: Boolean,
    avecOubli: Boolean,
    onChiffre: (Char) -> Unit,
    onEffacer: () -> Unit,
    onValider: () -> Unit,
    onEmpreinte: () -> Unit,
    onOubli: () -> Unit,
    sos: @Composable () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimens.Space5, vertical = Dimens.Space6),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.Space4),
        ) {
            Icon(CocoIcons.Cadenas, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
            Text("Cocooning", style = MaterialTheme.typography.titleLarge)
            Points(longueur)
            Text(
                text = message.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .heightIn(min = 20.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
            Pave(
                actif = !enCours && !bloque,
                avecEmpreinte = avecEmpreinte,
                onChiffre = onChiffre,
                onEffacer = onEffacer,
                onEmpreinte = onEmpreinte,
            )
            CocoButton(
                texte = TextesVerrou.OUVRIR,
                onClick = onValider,
                enabled = !bloque && longueur >= RegleVerrou.CODE_MIN,
                chargement = enCours,
                texteChargement = TextesVerrou.VERIFICATION,
                modifier = Modifier.widthIn(max = 320.dp).fillMaxWidth(),
            )
            if (avecOubli) {
                TextButton(onClick = onOubli) { Text(TextesVerrou.OUBLI) }
            }
            Spacer(Modifier.heightIn(min = Dimens.Space4))
            sos()
        }
    }
}

/** Un point par chiffre tapé : la longueur du code n'est jamais montrée d'avance. */
@Composable
private fun Points(longueur: Int) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(Dimens.Space2),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .heightIn(min = 16.dp)
            .semantics { contentDescription = TextesVerrou.chiffresTapes(longueur) },
    ) {
        repeat(longueur) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(12.dp)) {}
        }
    }
}

@Composable
private fun Pave(
    actif: Boolean,
    avecEmpreinte: Boolean,
    onChiffre: (Char) -> Unit,
    onEffacer: () -> Unit,
    onEmpreinte: () -> Unit,
) {
    val lignes = listOf("123", "456", "789")
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space3), horizontalAlignment = Alignment.CenterHorizontally) {
        lignes.forEach { ligne ->
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.Space5)) {
                ligne.forEach { c -> Touche(actif, c.toString(), onClick = { onChiffre(c) }) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.Space5)) {
            if (avecEmpreinte) {
                ToucheIcone(true, TextesVerrou.EMPREINTE, onEmpreinte) {
                    Icon(CocoIcons.Empreinte, contentDescription = null)
                }
            } else {
                Box(Modifier.size(TAILLE_TOUCHE))
            }
            Touche(actif, "0", onClick = { onChiffre('0') })
            ToucheIcone(actif, TextesVerrou.EFFACER, onEffacer) {
                Icon(CocoIcons.Effacer, contentDescription = null)
            }
        }
    }
}

private val TAILLE_TOUCHE = 72.dp

@Composable
private fun Touche(actif: Boolean, chiffre: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = actif,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.size(TAILLE_TOUCHE),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(chiffre, style = MaterialTheme.typography.headlineSmall)
        }
    }
}

@Composable
private fun ToucheIcone(actif: Boolean, description: String, onClick: () -> Unit, icone: @Composable () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = actif,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .size(TAILLE_TOUCHE)
            .semantics { contentDescription = description },
    ) {
        Box(contentAlignment = Alignment.Center) { icone() }
    }
}

@CocoPreviews
@Composable
private fun EcranVerrouPreview() {
    CocooningTheme {
        EcranVerrou(
            longueur = 3, message = null, enCours = false, bloque = false, avecEmpreinte = true, avecOubli = true,
            onChiffre = {}, onEffacer = {}, onValider = {}, onEmpreinte = {}, onOubli = {}, sos = {},
        )
    }
}
