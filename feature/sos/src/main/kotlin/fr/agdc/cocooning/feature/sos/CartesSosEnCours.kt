package fr.agdc.cocooning.feature.sos

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import fr.agdc.cocooning.feature.sos.domaine.AlerteEmise
import fr.agdc.cocooning.feature.sos.domaine.AlerteRecueSos
import fr.agdc.cocooning.feature.sos.domaine.EtatSos

/**
 * Cartes de l'accueil pendant une alerte (cahier 6.10) : l'écran de suivi se rouvre d'un geste,
 * même si sa notification a disparu.
 *
 * - Mon alerte, tant qu'elle est montrée. Une alerte cachée par « Arrêter » ne se trahit pas : pas
 *   de carte (cahier 6.8). La remontrer passe par un nouveau S.O.S, comme avant.
 * - L'alerte reçue d'un autre membre, tant qu'elle n'est ni finie ni close.
 *
 * Rien quand aucune alerte n'est en cours.
 */
@Composable
fun CartesSosEnCours(centrale: CentraleSos, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val etat by centrale.etat.collectAsStateWithLifecycle()
    val cartes = CartesSos.depuis(etat, System.currentTimeMillis())
    if (cartes.emise == null && cartes.recue == null) return
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
        cartes.recue?.let { recue ->
            CarteAlerteRecueEnCours(recue, centrale.nom(recue.auteur), onOuvrir = { AlerteRecueActivity.ouvrir(context) })
        }
        cartes.emise?.let { emise ->
            CarteMonAlerteEnCours(emise, centrale.prenoms.partenaire(), onOuvrir = { AlerteEmiseActivity.ouvrir(context) })
        }
    }
}

/** Ce que l'accueil montre pendant une alerte. Pur : les règles se testent sur la JVM. */
data class CartesSos(val emise: AlerteEmise?, val recue: AlerteRecueSos?) {
    companion object {
        fun depuis(etat: EtatSos, maintenant: Long) = CartesSos(
            // `visible` : en cours et pas cachée par « Arrêter ».
            emise = etat.emise?.takeIf { it.visible },
            recue = etat.recues.filterNot { it.terminee(maintenant) }.maxByOrNull { it.declencheeLe },
        )
    }
}

/** Textes des cartes, sans Android. */
object TextesCartesSos {
    fun titreEmise(emise: AlerteEmise) = if (emise.test) "Ton essai S.O.S est en cours" else "Ton alerte S.O.S est en cours"

    fun detailEmise(emise: AlerteEmise, partenaire: String): String {
        val accuse = when {
            emise.vueLe != null -> "Vue par $partenaire."
            emise.recueLe != null -> "Reçue par $partenaire, pas encore vue."
            emise.envoyeeLe != null -> "Envoyée, pas encore reçue par $partenaire."
            else -> "Pas encore partie, nouvel essai toutes les 10 secondes."
        }
        val position = if (emise.envoyeeLe != null) " Ta position est partagée." else ""
        return "$accuse$position Touche pour suivre ton alerte."
    }

    fun titreRecue(recue: AlerteRecueSos, nom: String) = if (recue.test) "TEST : $nom teste l'alerte S.O.S" else "S.O.S : $nom a besoin d'aide"

    fun detailRecue(recue: AlerteRecueSos, nom: String): String = when {
        recue.finProgrammeeActive != null -> "$nom a saisi sa phrase de sauvegarde : l'alerte finira dans l'heure. Touche pour la maintenir."
        recue.arretDemandeLe != null -> "$nom a touché Arrêter, mais l'alerte continue. Touche pour voir sa position."
        else -> "Touche pour voir sa position."
    }
}

@Composable
fun CarteMonAlerteEnCours(emise: AlerteEmise, partenaire: String, onOuvrir: () -> Unit, modifier: Modifier = Modifier) {
    CarteSos(
        titre = TextesCartesSos.titreEmise(emise),
        detail = TextesCartesSos.detailEmise(emise, partenaire),
        onClick = onOuvrir,
        modifier = modifier,
    )
}

@Composable
fun CarteAlerteRecueEnCours(recue: AlerteRecueSos, nom: String, onOuvrir: () -> Unit, modifier: Modifier = Modifier) {
    CarteSos(
        titre = TextesCartesSos.titreRecue(recue, nom),
        detail = TextesCartesSos.detailRecue(recue, nom),
        onClick = onOuvrir,
        modifier = modifier,
    )
}

/**
 * Carte d'alerte : couleur `sos` (réservée au S.O.S), toute la carte est cible. Annoncée par
 * TalkBack dès qu'elle apparaît ou change.
 */
@Composable
private fun CarteSos(titre: String, detail: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val cocoon = CocooningTheme.cocoon
    Card(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.MinTouchTarget)
            .semantics { liveRegion = LiveRegionMode.Polite },
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = cocoon.sos, contentColor = cocoon.onSos),
    ) {
        Row(
            modifier = Modifier.padding(Dimens.Space4),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(Dimens.Space3),
        ) {
            Icon(CocoIcons.Alerte, contentDescription = null, modifier = Modifier.size(Dimens.IconSizeSmall))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.Space1)) {
                Text(titre, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(detail, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@CocoPreviews
@Composable
private fun CartesSosPreview() {
    CocooningTheme {
        Column(Modifier.padding(Dimens.Space5), verticalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
            CarteAlerteRecueEnCours(
                AlerteRecueSos(id = "b", auteur = "m", test = false, declencheeLe = 0, recueLe = 0, sonne = true, vueLe = 1),
                "Alex",
                onOuvrir = {},
            )
            CarteMonAlerteEnCours(AlerteEmise(id = "a", test = false, declencheeLe = 0, envoyeeLe = 1, recueLe = 2), "Yassine", onOuvrir = {})
        }
    }
}
