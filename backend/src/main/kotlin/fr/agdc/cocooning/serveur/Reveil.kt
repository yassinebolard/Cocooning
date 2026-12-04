package fr.agdc.cocooning.serveur

import fr.agdc.cocooning.protocole.api.ReveilApi
import fr.agdc.cocooning.protocole.api.TrameTempsReel
import fr.agdc.cocooning.protocole.api.TypeReveil
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.isSuccess
import io.ktor.server.websocket.DefaultWebSocketServerSession
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.util.concurrent.ConcurrentHashMap

/**
 * Réveil d'un appareil qui a du courrier (ENF-EVO-03). Le réveil ne porte aucun contenu, ni même
 * l'expéditeur (ENF-SEC-07) : le téléphone se réveille, relève sa boîte et déchiffre lui-même.
 */
fun interface Reveilleur {
    suspend fun reveiller(reveil: ReveilApi)
}

/**
 * Le réveilleur du serveur : FCM pour un téléphone qui a donné un jeton Firebase, ntfy pour un
 * téléphone sans Google (ADR 0003, section 8).
 */
class ReveilleurCocooning(private val ntfy: Reveilleur, private val fcm: Reveilleur) : Reveilleur {
    override suspend fun reveiller(reveil: ReveilApi) = when (reveil.type) {
        TypeReveil.Aucun -> Unit
        TypeReveil.Fcm -> fcm.reveiller(reveil)
        TypeReveil.Ntfy -> ntfy.reveiller(reveil)
    }
}

/**
 * Réveil par ntfy, auto-hébergé sur le Proxmox. La cible est le sujet choisi par le téléphone,
 * long et aléatoire : le connaître permet de l'écouter, mais on n'y apprend rien (le corps est « 1 »).
 */
class ReveilleurNtfy(private val config: ConfigServeur, private val client: HttpClient) : Reveilleur {
    private val journal = LoggerFactory.getLogger(ReveilleurNtfy::class.java)

    override suspend fun reveiller(reveil: ReveilApi) {
        if (reveil.type != TypeReveil.Ntfy || config.ntfyUrl.isBlank() || reveil.cible.isBlank()) return
        runCatching {
            val reponse = client.post("${config.ntfyUrl.trimEnd('/')}/${reveil.cible}") {
                header("Priority", "high")
                if (config.ntfyJeton.isNotBlank()) header("Authorization", "Bearer ${config.ntfyJeton}")
                setBody("1")
            }
            if (reponse.status.isSuccess()) journal.info("Réveil ntfy envoyé") else journal.warn("Réveil ntfy refusé : {}", reponse.status)
        }.onFailure { journal.warn("Réveil ntfy impossible : {}", it.message) }
    }
}

/** Connexions WebSocket ouvertes, par appareil (plusieurs onglets ou reconnexions possibles). */
class TempsReel(private val json: Json) {
    private val connexions = ConcurrentHashMap<String, MutableSet<DefaultWebSocketServerSession>>()

    fun ajouter(appareil: String, session: DefaultWebSocketServerSession) {
        connexions.computeIfAbsent(appareil) { ConcurrentHashMap.newKeySet() }.add(session)
    }

    fun retirer(appareil: String, session: DefaultWebSocketServerSession) {
        connexions[appareil]?.remove(session)
    }

    fun connecte(appareil: String): Boolean = !connexions[appareil].isNullOrEmpty()

    /** Envoie [trame] à toutes les connexions de l'appareil ; vrai si au moins une existait. */
    fun envoyer(scope: CoroutineScope, appareil: String, trame: TrameTempsReel): Boolean {
        val sessions = connexions[appareil].orEmpty().toList()
        val texte = json.encodeToString(TrameTempsReel.serializer(), trame)
        sessions.forEach { session -> scope.launch { runCatching { session.send(Frame.Text(texte)) } } }
        return sessions.isNotEmpty()
    }

    /** Ferme les connexions d'un appareil désactivé. */
    suspend fun fermer(appareil: String) {
        connexions.remove(appareil)?.forEach { runCatching { it.close() } }
    }
}
