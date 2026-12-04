package fr.agdc.cocooning.feature.messages

import android.graphics.ImageDecoder
import android.graphics.drawable.Drawable
import android.widget.ImageView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoIconButton
import fr.agdc.cocooning.designsystem.components.CocoTextField
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import fr.agdc.cocooning.protocole.api.GifApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer

/**
 * Recherche de GIF (EF-MSG-04) : seuls les mots tapés ici partent chez Klipy, par le serveur
 * Cocooning. Les aperçus passent aussi par le serveur : Klipy ne voit jamais le téléphone.
 */
@Composable
fun PanneauGifs(
    etat: MessagesUiState.RechercheGif,
    onMots: (String) -> Unit,
    onChoisir: (GifApi) -> Unit,
    onPlus: () -> Unit,
    onFermer: () -> Unit,
    apercu: suspend (String) -> ByteArray?,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onFermer)
    val grille = rememberLazyGridState()
    val auBas by remember {
        derivedStateOf {
            val dernier = grille.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            dernier >= grille.layoutInfo.totalItemsCount - 6
        }
    }
    LaunchedEffect(auBas, etat.resultats.size) { if (auBas && etat.resultats.isNotEmpty()) onPlus() }

    Surface(modifier = modifier.fillMaxWidth(), tonalElevation = 3.dp, shadowElevation = 6.dp) {
        Column(
            modifier = Modifier.padding(Dimens.Space3),
            verticalArrangement = Arrangement.spacedBy(Dimens.Space2),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CocoTextField(
                    valeur = etat.mots,
                    onValeurChange = onMots,
                    // Mention du fournisseur, demandée par Klipy.
                    libelle = "Rechercher sur Klipy",
                    erreur = etat.erreur,
                    modifier = Modifier.weight(1f),
                )
                CocoIconButton(icone = CocoIcons.Fermer, contentDescription = "Fermer la recherche de GIF", onClick = onFermer)
            }
            Box(modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 320.dp), contentAlignment = Alignment.Center) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    state = grille,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.Space1),
                    verticalArrangement = Arrangement.spacedBy(Dimens.Space1),
                ) {
                    items(etat.resultats, key = { it.id }) { gif ->
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.small)
                                .clickable(role = Role.Button, onClickLabel = "envoyer ce GIF") { onChoisir(gif) }
                                .semantics { contentDescription = "GIF ${etat.mots}" },
                            contentAlignment = Alignment.Center,
                        ) { ApercuGif(gif.apercu, apercu) }
                    }
                }
                if (etat.chargement && etat.resultats.isEmpty()) CircularProgressIndicator(modifier = Modifier.size(32.dp))
            }
        }
    }
}

@Composable
private fun ApercuGif(url: String, charger: suspend (String) -> ByteArray?) {
    val dessin by produceState<Drawable?>(null, url) {
        value = charger(url)?.let { octets ->
            withContext(Dispatchers.Default) {
                runCatching { ImageDecoder.decodeDrawable(ImageDecoder.createSource(ByteBuffer.wrap(octets))) }.getOrNull()
            }
        }
    }
    // Ici toucher envoie le GIF : animations coupées, l'aperçu reste fixe.
    val joue = appliAffichee() && !CocooningTheme.motion.animationsCoupees
    dessin?.let {
        ImageGif(it, joue = joue, cadrage = ImageView.ScaleType.CENTER_CROP, modifier = Modifier.fillMaxSize())
    }
}
