package fr.agdc.cocooning.feature.apropos

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import fr.agdc.cocooning.designsystem.CocoPreviews
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.ErrorState
import fr.agdc.cocooning.designsystem.components.LoadingState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Ce que l'écran d'une licence affiche : en cours de lecture, le texte, ou une erreur. */
sealed interface EtatTexteLicence {
    data object Lecture : EtatTexteLicence
    data class Pret(val paragraphes: List<String>) : EtatTexteLicence
    data object Introuvable : EtatTexteLicence
}

/** Texte complet d'une licence, lu dans les assets de l'appli. */
@Composable
fun TexteLicenceRoute(
    cle: TexteLicenceCle,
    onRetour: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    val context = LocalContext.current
    val etat by produceState<EtatTexteLicence>(EtatTexteLicence.Lecture, cle.fichier) {
        value = withContext(Dispatchers.IO) { lireLicence(context, cle.fichier) }
    }
    EcranTexteLicence(titre = cle.titre, etat = etat, onRetour = onRetour, modifier = modifier, margeBas = margeBas)
}

private fun lireLicence(context: Context, fichier: String): EtatTexteLicence = runCatching {
    val texte = context.assets.open("licences/$fichier").bufferedReader().use { it.readText() }
    EtatTexteLicence.Pret(paragraphes(texte))
}.getOrDefault(EtatTexteLicence.Introuvable)

/**
 * Découpe une licence en paragraphes, pour une liste paresseuse : l'AGPL fait 35 Ko. Les lignes
 * d'un même paragraphe sont réunies, sans leur indentation.
 */
fun paragraphes(texte: String): List<String> =
    texte.trimStart(BOM)
        .lines()
        // L'indentation d'origine centrait les titres sur 80 colonnes : sans objet sur un téléphone.
        .map { it.trim() }
        // Les filets de tirets ou de signes égal n'ont de sens qu'en police à chasse fixe.
        .filterNot { ligne -> ligne.length >= 3 && ligne.all { it == '-' || it == '=' } }
        .joinToString(SAUT)
        .split(Regex(SAUT + "{2,}"))
        // Les retours à la ligne d'origine coupent les phrases à 80 colonnes : le texte se replie
        // de lui-même à la largeur de l'écran et du texte agrandi.
        .map { it.replace(SAUT, " ").trim() }
        .filter { it.isNotBlank() }

private const val BOM = '\uFEFF'
private const val SAUT = "\n"

@Composable
fun EcranTexteLicence(
    titre: String,
    etat: EtatTexteLicence,
    onRetour: () -> Unit,
    modifier: Modifier = Modifier,
    margeBas: PaddingValues = PaddingValues(),
) {
    val marges = PaddingValues(
        start = Dimens.Space5,
        end = Dimens.Space5,
        top = Dimens.Space6,
        bottom = Dimens.Space6 + margeBas.calculateBottomPadding(),
    )
    SelectionContainer(modifier.fillMaxSize()) {
        LazyColumn(contentPadding = marges, verticalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
            item { EnTeteAPropos(titre = titre, sousTitre = "Texte original, en anglais", onRetour = onRetour) }
            when (etat) {
                EtatTexteLicence.Lecture -> item { LoadingState(lignes = 6) }
                EtatTexteLicence.Introuvable -> item {
                    ErrorState(message = "Ce texte n'a pas pu être lu. Il reste consultable sur le site du projet.")
                }
                is EtatTexteLicence.Pret -> itemsIndexed(etat.paragraphes) { _, paragraphe ->
                    Text(
                        text = paragraphe,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@CocoPreviews
@Composable
private fun EcranTexteLicencePreview() {
    CocooningTheme {
        EcranTexteLicence(
            titre = "Licence de Baloo 2",
            etat = EtatTexteLicence.Pret(
                listOf(
                    "Copyright 2019 The Baloo 2 Project Authors (https://github.com/EkType/Baloo2)",
                    "This Font Software is licensed under the SIL Open Font License, Version 1.1.",
                ),
            ),
            onRetour = {},
        )
    }
}
