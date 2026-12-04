package fr.agdc.cocooning.feature.apropos

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.CocoButtonStyle
import fr.agdc.cocooning.designsystem.components.CocoCard
import fr.agdc.cocooning.designsystem.components.CocoIconButton
import fr.agdc.cocooning.designsystem.icons.CocoIcons

/**
 * Écran « À propos » : version, licence de Cocooning avec le lien vers son code source (exigé
 * par l'AGPL-3.0, article 13), puis chaque composant tiers avec sa licence complète.
 *
 * @param version le nom de version de l'appli (BuildConfig de `:app`).
 */
@Composable
fun AProposRoute(
    version: String,
    onOuvrirLicence: (TexteLicenceCle) -> Unit,
    onRetour: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    val liens = LocalUriHandler.current
    EcranAPropos(
        version = version,
        actions = ActionsAPropos(
            // Sans navigateur sur le téléphone, le lien reste lisible et sélectionnable à l'écran.
            onOuvrirLien = { adresse -> runCatching { liens.openUri(adresse) } },
            onOuvrirLicence = onOuvrirLicence,
            onRetour = onRetour,
        ),
        modifier = modifier,
        margeBas = margeBas,
    )
}

data class ActionsAPropos(
    val onOuvrirLien: (String) -> Unit = {},
    val onOuvrirLicence: (TexteLicenceCle) -> Unit = {},
    val onRetour: () -> Unit = {},
)

@Composable
fun EcranAPropos(
    version: String,
    actions: ActionsAPropos,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(margeBas)
            .padding(horizontal = Dimens.Space5, vertical = Dimens.Space6),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space4),
    ) {
        EnTeteAPropos(titre = "À propos", sousTitre = "Cocooning, version $version", onRetour = actions.onRetour)

        CocoCard(titre = "Un logiciel libre", icone = CocoIcons.Cadenas, modifier = Modifier.fillMaxWidth()) {
            Paragraphe(
                "Cocooning est publié sous la ${Cocooning.LICENCE} (AGPL-3.0) : tu peux l'utiliser, " +
                    "l'étudier, le modifier et le partager en respectant ses conditions.",
            )
            Paragraphe("Il est fourni sans aucune garantie, dans les limites permises par la loi.")
            Paragraphe("Son code source complet, serveur compris, est public :")
            SelectionContainer {
                Text(
                    text = Cocooning.CODE_SOURCE,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            CocoButton(
                texte = "Voir le code source",
                onClick = { actions.onOuvrirLien(Cocooning.CODE_SOURCE) },
                style = CocoButtonStyle.Tonal,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "Voir le code source de Cocooning sur GitHub" },
            )
            CocoButton(
                texte = "Lire la licence AGPL-3.0",
                onClick = { actions.onOuvrirLicence(TexteLicenceCle("Licence de Cocooning", Cocooning.FICHIER_LICENCE)) },
                style = CocoButtonStyle.Texte,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space1)) {
            Text(
                text = "Composants utilisés",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.semantics { heading() },
            )
            Paragraphe("Cocooning s'appuie sur ces logiciels et données libres. Merci à leurs auteurs.")
        }

        composantsTiers.forEach { composant ->
            CarteComposant(composant, actions)
        }
    }
}

@Composable
private fun CarteComposant(composant: ComposantTiers, actions: ActionsAPropos) {
    CocoCard(titre = composant.nom, modifier = Modifier.fillMaxWidth()) {
        Paragraphe(composant.role)
        Text(
            text = "${composant.auteurs.removeSuffix(".")}. Licence : ${composant.licence}.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        composant.fichierLicence?.let { fichier ->
            CocoButton(
                texte = "Lire la licence",
                onClick = { actions.onOuvrirLicence(TexteLicenceCle("Licence ${de(composant.nom)}", fichier)) },
                style = CocoButtonStyle.Texte,
                compact = true,
                modifier = Modifier.semantics { contentDescription = "Lire la licence ${de(composant.nom)}" },
            )
        }
        CocoButton(
            texte = if (composant.fichierLicence == null) "Lire la licence en ligne" else "Site du projet",
            onClick = { actions.onOuvrirLien(composant.adresse) },
            style = CocoButtonStyle.Texte,
            compact = true,
            modifier = Modifier.semantics {
                contentDescription = if (composant.fichierLicence == null) {
                    "Lire la licence ${de(composant.nom)} en ligne"
                } else {
                    "Site du projet ${composant.nom}"
                }
            },
        )
    }
}

/** Titre d'écran, lu comme un titre par TalkBack, avec le bouton de fermeture. */
@Composable
internal fun EnTeteAPropos(titre: String, sousTitre: String?, onRetour: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
        CocoIconButton(icone = CocoIcons.Fermer, contentDescription = "Fermer", onClick = onRetour)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.Space1)) {
            Text(
                text = titre,
                style = MaterialTheme.typography.headlineMedium,
                color = scheme.onBackground,
                modifier = Modifier.semantics { heading() },
            )
            if (sousTitre != null) {
                Text(text = sousTitre, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Paragraphe(texte: String) {
    Text(text = texte, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
}

/** Lien discret vers l'écran « À propos », en bas de l'accueil faute d'écran de réglages. */
@Composable
fun LienAPropos(onOuvrir: () -> Unit, modifier: Modifier = Modifier) {
    CocoButton(
        texte = "À propos et licences",
        onClick = onOuvrir,
        style = CocoButtonStyle.Texte,
        icone = CocoIcons.Fichier,
        modifier = modifier,
    )
}

@CocoPreviews
@Composable
private fun EcranAProposPreview() {
    CocooningTheme {
        EcranAPropos(version = "1.0", actions = ActionsAPropos())
    }
}
