package fr.agdc.cocooning.core.reseau

import fr.agdc.cocooning.protocole.api.CheminsApi
import fr.agdc.cocooning.protocole.api.TrameTempsReel
import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.bearerAuth
import io.ktor.websocket.Frame
import io.ktor.websocket.WebSocketSession
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.seconds

/**
 * La WebSocket du serveur, ouverte tant que l'appli est au premier plan (ADR 0003, section 7) :
 * le serveur y annonce « nouveaux » dès qu'un message arrive, sans attendre de réveil.
 * Elle se reconnecte seule, avec une attente qui double jusqu'à une minute.
 */
class ClientTempsReel(
    adresseServeur: String,
    private val jeton: suspend () -> String,
    private val client: HttpClient = creerClient(),
    private val journal: (Throwable) -> Unit = {},
) {
    private val adresse = adresseWebSocket(adresseServeur)

    /** La session ouverte, nulle pendant une coupure : les éphémères n'attendent jamais. */
    @Volatile private var session: WebSocketSession? = null

    /**
     * Envoie un éphémère (« en train d'écrire ») si la WebSocket est ouverte. Rien n'est gardé
     * ni renvoyé : un éphémère manqué ne compte pas.
     *
     * @return vrai si la trame est partie.
     */
    suspend fun envoyerEphemere(destinataire: String, contenu: ByteArray): Boolean {
        val ouverte = session ?: return false
        val texte = jsonApi.encodeToString(TrameTempsReel.serializer(), TrameTempsReel.Ephemere(destinataire, contenu))
        return runCatching { ouverte.send(Frame.Text(texte)) }.isSuccess
    }

    /**
     * Écoute jusqu'à l'annulation de l'appelant. [surOuverture] est appelé à chaque connexion
     * (pour relever ce qui est arrivé pendant la coupure), [surNouveaux] à chaque annonce,
     * [surEphemere] à chaque éphémère reçu, avec l'appareil qui l'a envoyé.
     */
    suspend fun ecouter(
        surOuverture: suspend () -> Unit,
        surNouveaux: suspend () -> Unit,
        surEphemere: suspend (expediteur: String, contenu: ByteArray) -> Unit = { _, _ -> },
    ) {
        var attente = ATTENTE_MIN
        while (true) {
            try {
                val acces = jeton()
                client.webSocket(urlString = adresse, request = { bearerAuth(acces) }) {
                    attente = ATTENTE_MIN
                    session = this
                    try {
                        surOuverture()
                        for (trame in incoming) {
                            if (trame !is Frame.Text) continue
                            when (val lue = lire(trame.readText())) {
                                TrameTempsReel.Nouveaux -> surNouveaux()
                                is TrameTempsReel.Ephemere -> surEphemere(lue.appareil, lue.contenu)
                                null -> Unit
                            }
                        }
                    } finally {
                        session = null
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                journal(e)
            }
            delay(attente)
            attente = (attente * 2).coerceAtMost(ATTENTE_MAX)
        }
    }

    companion object {
        private val ATTENTE_MIN = 2.seconds
        private val ATTENTE_MAX = 60.seconds

        /** http(s)://hote:port devient ws(s)://hote:port/v1/temps-reel. */
        fun adresseWebSocket(adresseServeur: String): String {
            val base = adresseServeur.trimEnd('/')
            val ws = when {
                base.startsWith("https://") -> "wss://" + base.removePrefix("https://")
                base.startsWith("http://") -> "ws://" + base.removePrefix("http://")
                else -> base
            }
            return ws + CheminsApi.TEMPS_REEL
        }

        /** Vrai pour une trame « nouveaux » ; faux pour un éphémère ou une trame illisible. */
        fun estAnnonceNouveaux(texte: String): Boolean = lire(texte) is TrameTempsReel.Nouveaux

        /** La trame, ou null si elle est illisible. */
        fun lire(texte: String): TrameTempsReel? =
            runCatching { jsonApi.decodeFromString(TrameTempsReel.serializer(), texte) }.getOrNull()

        fun creerClient(): HttpClient = HttpClient(io.ktor.client.engine.okhttp.OkHttp) {
            install(WebSockets) { pingIntervalMillis = 30_000 }
        }
    }
}
