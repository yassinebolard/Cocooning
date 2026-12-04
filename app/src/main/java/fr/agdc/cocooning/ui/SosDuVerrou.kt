package fr.agdc.cocooning.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.SosButton
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import fr.agdc.cocooning.di.ConteneurApp
import fr.agdc.cocooning.feature.sos.AlerteEmiseActivity

/**
 * Le S.O.S sur l'écran du verrou (choix du 30/11/2026) : jamais derrière le code, mêmes règles que
 * sur l'accueil. Une alerte montrée rouvre son suivi ; une alerte cachée par « Arrêter » ne se
 * trahit pas, le bouton normal reste (arrêt discret, cahier 6.8).
 */
@Composable
internal fun SosDuVerrou(conteneur: ConteneurApp) {
    val sos by conteneur.sos.etat.collectAsStateWithLifecycle()
    val prenomPartenaire by conteneur.prenomPartenaire.collectAsStateWithLifecycle(initialValue = "ton partenaire")
    val contexte = LocalContext.current
    if (sos.emissionVisible) {
        CocoButton(
            texte = if (sos.emise?.test == true) "Essai S.O.S en cours" else "Alerte S.O.S en cours",
            onClick = { AlerteEmiseActivity.ouvrir(contexte) },
            icone = CocoIcons.Alerte,
        )
    } else {
        SosButton(nomPartenaire = prenomPartenaire, onDeclenche = { conteneur.sos.declencher(test = false) })
    }
}
