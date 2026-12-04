package fr.agdc.cocooning.serveur

import fr.agdc.cocooning.protocole.api.Acquittement
import fr.agdc.cocooning.protocole.api.AppareilsIncoherents
import fr.agdc.cocooning.protocole.api.CheminsApi
import fr.agdc.cocooning.protocole.api.CreationEspace
import fr.agdc.cocooning.protocole.api.CreationMedia
import fr.agdc.cocooning.protocole.api.Defi
import fr.agdc.cocooning.protocole.api.DemandeDefi
import fr.agdc.cocooning.protocole.api.DemandeJeton
import fr.agdc.cocooning.protocole.api.EnvoiMessage
import fr.agdc.cocooning.protocole.api.DepotNote
import fr.agdc.cocooning.protocole.api.ErreurApi
import fr.agdc.cocooning.protocole.api.NoteChiffree
import fr.agdc.cocooning.protocole.api.Jeton
import fr.agdc.cocooning.protocole.api.PublicationClesApi
import fr.agdc.cocooning.protocole.api.RecupererSauvegarde
import fr.agdc.cocooning.protocole.api.RejoindreEspace
import fr.agdc.cocooning.protocole.api.RemplacerAppareil
import fr.agdc.cocooning.protocole.api.ReveilApi
import fr.agdc.cocooning.protocole.api.TrameTempsReel
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.ApplicationStopped
import io.ktor.server.application.install
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.bearer
import io.ktor.server.auth.principal
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.forwardedheaders.XForwardedHeaders
import io.ktor.server.plugins.origin
import io.ktor.server.plugins.ratelimit.RateLimit
import io.ktor.server.plugins.ratelimit.RateLimitName
import io.ktor.server.plugins.ratelimit.rateLimit
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.httpMethod
import io.ktor.server.request.path
import io.ktor.server.request.receive
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondFile
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.pingPeriod
import io.ktor.server.websocket.webSocket
import io.ktor.utils.io.readRemaining
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.io.readByteArray
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import org.slf4j.event.Level
import java.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.toKotlinDuration

/** Format JSON commun : champs inconnus ignorés (compatibilité avec une appli plus récente). */
val jsonCocooning = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    classDiscriminator = "trame"
}

/** Tout ce dont les routes ont besoin, créé une fois au démarrage. */
class Services(
    val config: ConfigServeur,
    val base: Base,
    val horloge: Clock = Clock.systemUTC(),
    reveilleur: Reveilleur? = null,
) {
    val auth = Authentification(config, horloge)
    val espaces = DepotEspaces(base, config, horloge)
    val cles = DepotCles(base, config)
    val messages = DepotMessages(base, config, horloge)
    val medias = DepotMedias(base, config, horloge)
    val notes = DepotNotes(base, config, horloge)
    val notes2 = DepotNotes(base, config, horloge, DepotNotes.Table.Notes2)
    val agenda = DepotNotes(base, config, horloge, DepotNotes.Table.Agenda)
    val sauvegardes = DepotSauvegardes(base, config, horloge)
    val donnees = DepotDonnees(base, medias, sauvegardes)
    val tempsReel = TempsReel(jsonCocooning)
    private val client by lazy { HttpClient(CIO) }
    val gifs by lazy { RechercheGifs(config, client) }
    val reveilleur: Reveilleur = reveilleur ?: ReveilleurCocooning(ReveilleurNtfy(config, client), ReveilleurFcm.depuis(config, client) { espaces.oublierJetonFcm(it) })

    /** Purge périodique : messages et médias expirés, jetons et défis périmés. */
    suspend fun purger() {
        auth.purger()
        messages.purger()
        medias.purger()
        sauvegardes.purger()
        base.tx { executer("DELETE FROM invitations WHERE expire_le < ?", horloge.millis()) }
    }

    fun fermer() {
        if (reveilleur is ReveilleurCocooning) client.close()
        base.close()
    }
}

/** Sonde de santé : `curl http://127.0.0.1:8080/sante` répond « ok ». */
const val CHEMIN_SANTE = "/sante"

private val PUBLIC = RateLimitName("public")
private val INSCRIPTION = RateLimitName("inscription")
private val APPAREIL = RateLimitName("appareil")
private val RESTAURATION = RateLimitName("restauration")

/** Le serveur Cocooning : greffons Ktor et routes de l'API v1 (ADR 0004). */
fun Application.cocooning(services: Services) {
    val config = services.config
    val journal = LoggerFactory.getLogger("fr.agdc.cocooning.serveur")

    // Seule la dernière adresse de X-Forwarded-For est sûre : Nginx Proxy Manager l'ajoute. Les
    // précédentes sont écrites par le client et permettraient de contourner les limites d'essais.
    if (config.derriereProxy) install(XForwardedHeaders) { useLastProxy() }
    install(CallLogging) {
        level = Level.INFO
        // Le chemin d'un transfert porte son identifiant, qui suffit à le retirer : jamais au journal.
        format { call -> "${call.response.status() ?: "Sans réponse"}: ${call.request.httpMethod.value} - ${cheminJournal(call.request.path())}" }
    }
    install(ContentNegotiation) { json(jsonCocooning) }
    install(WebSockets) {
        pingPeriod = config.intervallePing.toKotlinDuration()
        maxFrameSize = (config.ephemereTailleMax * 2L).coerceAtLeast(16 * 1024)
    }
    install(StatusPages) {
        exception<ErreurServeur> { call, e ->
            call.respond(e.statut, ErreurApi(e.code, e.message.orEmpty(), e.detail as? AppareilsIncoherents, e.detail as? NoteChiffree))
        }
        exception<BadRequestException> { call, _ ->
            call.respond(HttpStatusCode.BadRequest, ErreurApi("requete_invalide", "Requête illisible"))
        }
        exception<SerializationException> { call, _ ->
            call.respond(HttpStatusCode.BadRequest, ErreurApi("requete_invalide", "Requête illisible"))
        }
        exception<Throwable> { call, e ->
            journal.error("Erreur inattendue", e)
            call.respond(HttpStatusCode.InternalServerError, ErreurApi("erreur_interne", "Erreur du serveur"))
        }
    }
    install(Authentication) {
        bearer("appareil") { authenticate { services.auth.verifier(it.token) } }
    }
    install(RateLimit) {
        register(PUBLIC) {
            rateLimiter(limit = 60, refillPeriod = 1.minutes)
            requestKey { it.adresseClient(config) }
        }
        register(INSCRIPTION) {
            rateLimiter(limit = config.inscriptionsParHeure, refillPeriod = 1.hours)
            requestKey { it.adresseClient(config) }
        }
        // Sans compte : retrouver une sauvegarde par sa phrase, retirer un transfert. Peu d'essais
        // par adresse, contre la recherche de phrases au hasard.
        register(RESTAURATION) {
            rateLimiter(limit = config.restaurationsParHeure, refillPeriod = 1.hours)
            requestKey { it.adresseClient(config) }
        }
        register(APPAREIL) {
            rateLimiter(limit = config.requetesParMinute, refillPeriod = 1.minutes)
            requestKey { it.principal<Appelant>()?.appareil ?: it.adresseClient(config) }
        }
    }

    routing {
        // Sonde de santé sans authentification, pour le guide de déploiement et la surveillance :
        // répond « ok » si la base répond. Aucune donnée de l'espace n'y figure.
        rateLimit(PUBLIC) {
            get(CHEMIN_SANTE) {
                services.base.tx { premier("SELECT 1") { it.getInt(1) } }
                call.respondText("ok")
            }
        }
        rateLimit(INSCRIPTION) { routesInscription(services) }
        rateLimit(PUBLIC) { routesAuthentification(services) }
        rateLimit(RESTAURATION) { routesRestauration(services) }
        authenticate("appareil") {
            rateLimit(APPAREIL) { routesAppareil(services) }
        }
    }

    val purge = launch {
        while (isActive) {
            delay(config.intervallePurge.toKotlinDuration())
            runCatching { services.purger() }.onFailure { journal.error("Purge impossible", it) }
        }
    }
    monitor.subscribe(ApplicationStopped) { purge.cancel() }
}

/**
 * Adresse du client pour les limites d'essais. Derrière le proxy, l'en-tête de Cloudflare
 * ([ConfigServeur.enTeteAdresseClient]) d'abord, sinon la dernière adresse de X-Forwarded-For.
 */
internal fun ApplicationCall.adresseClient(config: ConfigServeur): String {
    if (config.derriereProxy && config.enTeteAdresseClient.isNotBlank()) {
        request.headers[config.enTeteAdresseClient]?.trim()?.takeIf { it.isNotEmpty() && it.length <= 64 }?.let { return it }
    }
    return request.origin.remoteHost
}

/** Chemin écrit au journal : l'identifiant d'un transfert est masqué. */
internal fun cheminJournal(chemin: String): String =
    if (chemin.startsWith("/v1/transferts/")) "/v1/transferts/***" + (if (chemin.endsWith("/etat")) "/etat" else "") else chemin

private fun Route.routesInscription(services: Services) {
    post(CheminsApi.ESPACES) {
        val demande = call.receive<CreationEspace>()
        call.respond(HttpStatusCode.Created, services.espaces.creerEspace(demande.cleAuth, demande.empreinteRecuperation))
    }
    post(CheminsApi.REJOINDRE) {
        val demande = call.receive<RejoindreEspace>()
        call.respond(HttpStatusCode.Created, services.espaces.rejoindre(demande.code, demande.cleAuth, demande.empreinteRecuperation))
    }
    post(CheminsApi.REMPLACER_APPAREIL) {
        val demande = call.receive<RemplacerAppareil>()
        val (inscription, anciens) = services.espaces.remplacer(
            demande.membre, demande.secretRecuperation, demande.cleAuth, demande.empreinteRecuperation,
        )
        anciens.forEach {
            services.auth.revoquer(it)
            services.tempsReel.fermer(it)
        }
        call.respond(HttpStatusCode.Created, inscription)
    }
}

/** Nouveau téléphone sans compte (EF-CPT-09) : sauvegarde retrouvée par la phrase, ou transfert du QR code. */
private fun Route.routesRestauration(services: Services) {
    post(CheminsApi.RECUPERER_SAUVEGARDE) {
        val demande = call.receive<RecupererSauvegarde>()
        call.respondFile(services.sauvegardes.fichier(demande.localisateur))
    }
    get("/v1/transferts/{id}") {
        val id = call.parameters["id"].orEmpty()
        val fichier = services.sauvegardes.retirerTransfert(id)
        try {
            call.respondFile(fichier)
        } finally {
            services.sauvegardes.effacerFichierTransfert(id)
        }
    }
}

private fun Route.routesAuthentification(services: Services) {
    post(CheminsApi.DEFI) {
        val demande = call.receive<DemandeDefi>()
        // Un défi est donné même pour un appareil inconnu, pour ne pas révéler lesquels existent.
        val (defi, expire) = services.auth.nouveauDefi(demande.appareil)
        call.respond(Defi(defi, expire))
    }
    post(CheminsApi.JETON) {
        val demande = call.receive<DemandeJeton>()
        val appareil = services.espaces.appareil(demande.appareil)
            ?: throw ErreurServeur(HttpStatusCode.Unauthorized, "signature_invalide", "Signature refusée")
        val (jeton, expire) = services.auth.delivrerJeton(appareil.appelant, appareil.cleAuth, demande.defi, demande.signature)
        call.respond(Jeton(jeton, expire))
    }
}

private fun ApplicationCall.appelant(): Appelant = checkNotNull(principal<Appelant>())

private fun Route.routesAppareil(services: Services) {
    // Droits d'accès et d'effacement (ENF-RGPD-03).
    get(CheminsApi.MOI) { call.respond(services.donnees.lire(call.appelant())) }
    delete(CheminsApi.MOI) {
        val appelant = call.appelant()
        val effaces = services.donnees.effacer(appelant)
        call.respond(HttpStatusCode.NoContent)
        effaces.forEach {
            services.auth.revoquer(it)
            services.tempsReel.fermer(it)
        }
        // Les autres membres relisent l'espace et voient le départ.
        services.espaces.espace(appelant.espace).membres.flatMap { it.appareils }.forEach {
            services.tempsReel.envoyer(call.application, it.id, TrameTempsReel.Nouveaux)
        }
    }
    get(CheminsApi.ESPACE) { call.respond(services.espaces.espace(call.appelant().espace)) }
    post(CheminsApi.INVITATIONS) { call.respond(HttpStatusCode.Created, services.espaces.inviter(call.appelant())) }
    put(CheminsApi.REVEIL) {
        services.espaces.changerReveil(call.appelant(), call.receive<ReveilApi>())
        call.respond(HttpStatusCode.NoContent)
    }

    put(CheminsApi.CLES) { call.respond(services.cles.publier(call.appelant(), call.receive<PublicationClesApi>())) }
    get(CheminsApi.ETAT_CLES) { call.respond(services.cles.etat(call.appelant())) }
    get("/v1/membres/{membre}/cles") {
        call.respond(services.cles.paquets(call.appelant(), call.parameters["membre"].orEmpty()))
    }

    post(CheminsApi.MESSAGES) {
        val appelant = call.appelant()
        val envoi = call.receive<EnvoiMessage>()
        val (accuse, destinataires) = services.messages.deposer(appelant, envoi)
        call.respond(HttpStatusCode.Created, accuse)
        destinataires.forEach { appareil ->
            val enLigne = services.tempsReel.envoyer(call.application, appareil, TrameTempsReel.Nouveaux)
            // Alerte S.O.S : réveil en plus de la WebSocket, qui peut être morte sans qu'on le sache encore.
            if (!enLigne || envoi.urgent) services.espaces.appareil(appareil)?.let { services.reveilleur.reveiller(it.reveil) }
        }
    }
    get(CheminsApi.MESSAGES) {
        val apres = call.request.queryParameters["apres"]?.toLongOrNull() ?: 0
        val limite = call.request.queryParameters["limite"]?.toIntOrNull() ?: services.config.releveMax
        call.respond(services.messages.relever(call.appelant(), apres, limite))
    }
    post(CheminsApi.ACQUITTER) {
        services.messages.acquitter(call.appelant(), call.receive<Acquittement>().seqs)
        call.respond(HttpStatusCode.NoContent)
    }

    put(CheminsApi.SAUVEGARDE) {
        val localisateur = call.request.headers[CheminsApi.EN_TETE_LOCALISATEUR]
            ?.let { runCatching { java.util.Base64.getDecoder().decode(it) }.getOrNull() }
            ?: throw ErreurServeur(HttpStatusCode.BadRequest, "localisateur_invalide", "En-tête ${CheminsApi.EN_TETE_LOCALISATEUR} attendu")
        call.respond(services.sauvegardes.deposer(call.appelant(), localisateur, call.receiveChannel()))
    }
    get(CheminsApi.SAUVEGARDE) {
        val etat = services.sauvegardes.etat(call.appelant())
        if (etat == null) call.respond(HttpStatusCode.NoContent) else call.respond(etat)
    }
    post(CheminsApi.TRANSFERTS) {
        call.respond(HttpStatusCode.Created, services.sauvegardes.creerTransfert(call.appelant(), call.receiveChannel()))
    }
    get("/v1/transferts/{id}/etat") {
        call.respond(services.sauvegardes.etatTransfert(call.appelant(), call.parameters["id"].orEmpty()))
    }

    documentsChiffres(services, CheminsApi.NOTES, services.notes)
    // Notes au format 2 et dossiers (ADR 0006) : mêmes règles, dans leur propre table.
    documentsChiffres(services, CheminsApi.NOTES2, services.notes2)
    // Calendrier partagé (EF-CAL-05) : mêmes règles que les notes, dans sa propre table.
    documentsChiffres(services, CheminsApi.AGENDA, services.agenda)

    post(CheminsApi.MEDIAS) {
        call.respond(HttpStatusCode.Created, call.receive<CreationMedia>().let { services.medias.creer(call.appelant(), it.taille, it.persistant, it.id) })
    }
    get("/v1/medias/{id}") { call.respond(services.medias.etat(call.appelant(), call.parameters["id"].orEmpty())) }
    delete("/v1/medias/{id}") {
        services.medias.supprimer(call.appelant(), call.parameters["id"].orEmpty())
        call.respond(HttpStatusCode.NoContent)
    }
    put("/v1/medias/{id}/morceaux/{numero}") {
        val appelant = call.appelant()
        val id = call.parameters["id"].orEmpty()
        val numero = call.parameters["numero"]?.toIntOrNull() ?: throw BadRequestException("Numéro")
        val attendu = services.medias.tailleAttendue(appelant, id, numero)
        // Jamais plus d'un octet de trop en mémoire, quoi qu'annonce le client.
        val octets = call.receiveChannel().readRemaining(attendu + 1L).readByteArray()
        call.respond(services.medias.ecrireMorceau(appelant, id, numero, octets))
    }
    get("/v1/medias/{id}/morceaux/{numero}") {
        val numero = call.parameters["numero"]?.toIntOrNull() ?: throw BadRequestException("Numéro")
        call.respondFile(services.medias.fichierMorceau(call.appelant(), call.parameters["id"].orEmpty(), numero))
    }
    post("/v1/medias/{id}/terminer") {
        call.respond(services.medias.terminer(call.appelant(), call.parameters["id"].orEmpty()))
    }
    get(CheminsApi.GIFS) {
        val q = call.request.queryParameters["q"].orEmpty()
        call.respond(services.gifs.rechercher(q, call.request.queryParameters["suite"]))
    }
    get(CheminsApi.FICHIER_GIF) {
        call.respondBytes(services.gifs.fichier(call.request.queryParameters["url"].orEmpty()), ContentType.Image.GIF)
    }
    post("/v1/medias/{id}/recu") {
        services.medias.marquerRecu(call.appelant(), call.parameters["id"].orEmpty())
        call.respond(HttpStatusCode.NoContent)
    }

    webSocket(CheminsApi.TEMPS_REEL) {
        val appelant = call.appelant()
        services.tempsReel.ajouter(appelant.appareil, this)
        try {
            for (trame in incoming) {
                if (trame !is Frame.Text) continue
                val ephemere = runCatching {
                    jsonCocooning.decodeFromString(TrameTempsReel.serializer(), trame.readText())
                }.getOrNull() as? TrameTempsReel.Ephemere ?: continue
                if (ephemere.contenu.size > services.config.ephemereTailleMax) continue
                val destinataire = services.espaces.appareil(ephemere.appareil) ?: continue
                if (destinataire.appelant.espace != appelant.espace || destinataire.appelant.appareil == appelant.appareil) continue
                services.tempsReel.envoyer(
                    call.application,
                    ephemere.appareil,
                    TrameTempsReel.Ephemere(appelant.appareil, ephemere.contenu, ephemere.type),
                )
            }
        } finally {
            services.tempsReel.retirer(appelant.appareil, this)
        }
    }
}

/**
 * Relève et dépôt de documents chiffrés par la clé de couple (notes, calendrier) : `GET chemin`
 * et `PUT chemin/{id}`. Chaque dépôt est annoncé aux autres appareils de l'espace comme un
 * message : l'appli relève messages, notes et calendrier d'un même geste.
 */
private fun Route.documentsChiffres(services: Services, chemin: String, depot: DepotNotes) {
    get(chemin) {
        val depuis = call.request.queryParameters["depuis"]?.toLongOrNull() ?: 0
        val limite = call.request.queryParameters["limite"]?.toIntOrNull() ?: services.config.releveMax
        call.respond(depot.relever(call.appelant(), depuis, limite))
    }
    put("$chemin/{id}") {
        val appelant = call.appelant()
        val envoi = call.receive<DepotNote>()
        val (deposee, autres) = depot.deposer(appelant, call.parameters["id"].orEmpty(), envoi.base, envoi.contenu)
        call.respond(deposee)
        autres.forEach { appareil ->
            val enLigne = services.tempsReel.envoyer(call.application, appareil, TrameTempsReel.Nouveaux)
            if (!enLigne) services.espaces.appareil(appareil)?.let { services.reveilleur.reveiller(it.reveil) }
        }
    }
}
