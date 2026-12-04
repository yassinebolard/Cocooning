package fr.agdc.cocooning.feature.sos

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import fr.agdc.cocooning.core.securite.sauvegarde.TemoinSecret
import fr.agdc.cocooning.feature.sos.domaine.AlerteEmise
import fr.agdc.cocooning.feature.sos.domaine.EffetSos
import fr.agdc.cocooning.feature.sos.domaine.EtatSos
import fr.agdc.cocooning.feature.sos.domaine.PointSos
import fr.agdc.cocooning.feature.sos.domaine.RaisonFin
import fr.agdc.cocooning.feature.sos.domaine.RythmeSos
import fr.agdc.cocooning.feature.sos.domaine.ReglagesSos
import fr.agdc.cocooning.feature.sos.domaine.ReglesSos
import fr.agdc.cocooning.feature.sos.domaine.TextesSos
import fr.agdc.cocooning.protocole.contenu.ContenuClair
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.Instant
import java.util.UUID

/**
 * Ce dont le S.O.S a besoin du reste de l'appli : l'envoi chiffré par la messagerie Signal (le
 * serveur ne lit ni l'alerte ni la position, ENF-SEC-07) et la relève des accusés.
 */
interface TransportSos {
    /**
     * Envoie [sos] en message urgent aux autres membres, ou aux seuls membres [pour]. Vrai si le
     * serveur l'a accepté ; lève une exception ou rend faux sinon.
     */
    suspend fun envoyer(sos: ContenuClair.Sos, pour: Set<String>? = null): Boolean

    /** Relève la boîte aux lettres tout de suite : les accusés de l'alerte arrivent par là. */
    suspend fun relever()
}

/** L'objet Application fournit la centrale aux services et activités du S.O.S. */
interface HoteSos {
    val sos: CentraleSos
}

/** Prénoms connus par l'appli (profils, EF-ONB-05). */
interface PrenomsSos {
    /** Prénom de ce téléphone, pour le SMS de secours. */
    fun moi(): String

    /** Prénom du membre [membre], ou nul s'il n'est pas encore connu. */
    fun de(membre: String): String?

    /** Prénom de l'autre membre, ou « ton partenaire ». */
    fun partenaire(): String
}

/**
 * Le S.O.S de Cocooning (cahier, section 6), une seule instance par processus.
 *
 * Côté émetteur : [declencher] lance [ServiceAlerteSos], qui envoie l'alerte, puis la position
 * toutes les 10 s (plus espacée batterie basse) tant que l'alerte dure. [demanderArret] ne fait que
 * cacher une vraie alerte (cahier 6.8) : elle finit par le code d'annulation saisi chez le
 * partenaire, par [finParPhrase] avec un délai, ou par le repli automatique.
 * Côté récepteur : [recevoir] range chaque message et lance la sonnerie ([ServiceSonnerieSos]),
 * l'écran plein écran et les accusés (EF-SOS-05 à 07) ; [clore] et [maintenir] répondent à l'émetteur.
 */
class CentraleSos(
    context: Context,
    private val magasin: MagasinSos,
    private val transport: TransportSos,
    val prenoms: PrenomsSos,
    private val horloge: Clock = Clock.systemUTC(),
) {
    private val appContext = context.applicationContext
    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Dernier état connu, pour les écrans et les services. */
    val etat: StateFlow<EtatSos> = magasin.etat.stateIn(portee, SharingStarted.Eagerly, EtatSos())

    suspend fun lire(): EtatSos = magasin.lire()

    /** Journal des alertes de ce téléphone (EF-SOS-11). */
    val journal: StateFlow<fr.agdc.cocooning.feature.sos.domaine.JournalSos> =
        magasin.journal.stateIn(portee, SharingStarted.Lazily, fr.agdc.cocooning.feature.sos.domaine.JournalSos())

    /** Retire une alerte finie du journal, ou toutes avec [id] nul. */
    fun effacerDuJournal(id: String?) {
        portee.launch { magasin.effacerDuJournal(id, horloge.millis()) }
    }

    /** À l'ouverture de l'appli : canaux, et son d'origine rendu si l'appli a été tuée en pleine sonnerie. */
    fun demarrer() {
        CanauxSos.creer(appContext)
        // Le numéro du partenaire suit sa fiche contact : relu maintenant, puis à chaque changement du carnet.
        actualiserContact()
        runCatching {
            appContext.contentResolver.registerContentObserver(
                android.provider.ContactsContract.AUTHORITY_URI,
                true,
                object : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) {
                    override fun onChange(selfChange: Boolean) = actualiserContact()
                },
            )
        }
        portee.launch {
            val etat = magasin.lire()
            if (etat.sonAvant != null && !ServiceSonnerieSos.actif) ServiceSonnerieSos.retablirSon(appContext, this@CentraleSos)
            // Alerte émise encore en cours après un redémarrage du téléphone : son service la reprend.
            val emise = etat.emise
            if (emise != null && emise.enCours) {
                if (horloge.millis() >= emise.finPrevue) finirEmission(emise.raisonFinPrevue) else ServiceAlerteSos.reprendre(appContext)
            }
            // Alerte reçue qui sonnait quand l'appli a été tuée : elle se remet à sonner.
            val sonnait = etat.recues.firstOrNull { it.sonne && it.vueLe == null && !it.terminee(horloge.millis()) }
            if (sonnait != null && !ServiceSonnerieSos.actif) {
                ServiceSonnerieSos.demarrer(appContext, sonnait.id)
            }
        }
    }

    // Émetteur

    /**
     * Fin du compte à rebours de 5 s (EF-SOS-02) : l'alerte part. À appeler depuis l'écran, appli au
     * premier plan : c'est la condition pour démarrer la localisation (cahier 6.1, étape 1).
     *
     * @return faux si une alerte est déjà en cours (elle continue).
     */
    fun declencher(test: Boolean): Boolean {
        val emise = etat.value.emise
        if (emise != null && emise.enCours) {
            if (emise.visible) {
                AlerteEmiseActivity.ouvrir(appContext)
                return false
            }
            // Alerte cachée par « Arrêter » : un essai ne la trahit pas (rien ne part, rien ne s'ouvre),
            // un nouveau S.O.S la remontre et le partenaire voit qu'elle est de nouveau affichée.
            if (test) return true
            portee.launch {
                magasin.changer(ReglesSos::reafficher)
                reveillerEmission()
            }
            AlerteEmiseActivity.ouvrir(appContext)
            return true
        }
        ServiceAlerteSos.demarrer(appContext, UUID.randomUUID().toString(), test)
        AlerteEmiseActivity.ouvrir(appContext)
        return true
    }

    /** Appelé par le service : l'alerte est créée, puis envoyée avec la dernière position connue. */
    internal suspend fun creerEmission(id: String, test: Boolean) {
        magasin.changer { ReglesSos.declencher(it, id, test, horloge.millis(), batterie()) }
    }

    /** Envoie le début de l'alerte, ou une position, ou rien si l'alerte n'est plus en cours. Vrai si parti. */
    internal suspend fun envoyerEmission(type: ContenuClair.TypeSos, point: PointSos?): Boolean {
        if (point != null) magasin.changer { ReglesSos.nouvellePosition(it, point, batterie()) }
        val emise = magasin.lire().emise?.takeIf { it.enCours } ?: return false
        // Une position avant que le début ne soit parti : c'est le début qu'on renvoie, avec elle.
        val genre = if (emise.envoyeeLe == null) ContenuClair.TypeSos.Debut else type
        val parti = try {
            transport.envoyer(emise.versProtocole(genre))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w(JOURNAL, "Envoi S.O.S impossible", e)
            false
        }
        magasin.changer {
            if (parti) ReglesSos.envoiReussi(it, emise.id, horloge.millis()) else ReglesSos.envoiEchoue(it, emise.id)
        }
        return parti
    }

    /** Le service envoie tout de suite au lieu d'attendre son prochain tour (arrêt demandé, phrase, reprise). */
    internal val reveil = Channel<Unit>(Channel.CONFLATED)

    private fun reveillerEmission() {
        reveil.trySend(Unit)
    }

    /** Relève les accusés, au mieux. */
    internal suspend fun releverAccuses() {
        try {
            transport.relever()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.i(JOURNAL, "Relève des accusés impossible : ${e.javaClass.simpleName}")
        }
    }

    /**
     * « Arrêter » touché sur l'écran de l'alerte (cahier 6.8). Une alerte d'essai s'arrête vraiment.
     * Une vraie alerte est seulement cachée : l'écran se ferme, rien ne s'affiche plus nulle part, la
     * notification devient anodine, mais la position continue de partir et le partenaire est prévenu.
     */
    fun demanderArret() {
        portee.launch {
            val avant = magasin.lire().emise?.takeIf { it.enCours } ?: return@launch
            magasin.changer { ReglesSos.arretDemande(it, horloge.millis()) }
            if (avant.test) {
                envoyerFin(avant)
            } else {
                NotificationsSos.retirerSecours(appContext)
                android.util.Log.i(JOURNAL, "Alerte cachée, elle continue")
                reveillerEmission()
            }
        }
    }

    /** Ce que rend la saisie de la phrase de sauvegarde. */
    enum class ResultatPhrase {
        /** Phrase juste. La réponse à l'écran est la même qu'une alerte soit en cours ou non. */
        Acceptee,
        Incorrecte,

        /** Aucune phrase exportée depuis ce téléphone : rien à vérifier. */
        AucunePhrase,
    }

    /**
     * Fausse alerte, partenaire injoignable : la phrase de sauvegarde programme la fin de l'alerte
     * en cours dans 1 h (cahier 6.8). Le partenaire est prévenu et peut la refuser. Argon2id :
     * quelques secondes, hors du fil principal.
     */
    suspend fun finParPhrase(phrase: String): ResultatPhrase {
        val temoin = magasin.temoinPhrase() ?: return ResultatPhrase.AucunePhrase
        val juste = withContext(Dispatchers.Default) { TemoinSecret.verifier(phrase, temoin, TemoinSecret.Usage.PhraseSauvegarde) }
        if (!juste) return ResultatPhrase.Incorrecte
        val avant = magasin.lire().emise?.takeIf { it.enCours } ?: return ResultatPhrase.Acceptee
        magasin.changer { ReglesSos.finParPhrase(it, horloge.millis()) }
        if (avant.test) envoyerFin(avant) else reveillerEmission()
        return ResultatPhrase.Acceptee
    }

    /** Pour le service : la fin continue d'être envoyée dans la portée de la centrale, après son arrêt. */
    internal fun finirSeule(raison: RaisonFin) {
        portee.launch { finirEmission(raison) }
    }

    /** Fin réelle de l'alerte émise sans geste de personne : fin programmée par la phrase, ou repli. */
    internal suspend fun finirEmission(raison: RaisonFin) {
        val avant = magasin.lire().emise?.takeIf { it.enCours } ?: run {
            ServiceAlerteSos.arreter(appContext)
            return
        }
        magasin.changer { ReglesSos.arreter(it, horloge.millis(), raison) }
        envoyerFin(avant)
    }

    /**
     * L'alerte est finie dans l'état : le service s'arrête et la fin part aux autres membres, avec
     * quelques essais si le réseau manque.
     */
    private suspend fun envoyerFin(avant: AlerteEmise) {
        ServiceAlerteSos.arreter(appContext)
        NotificationsSos.retirerSecours(appContext)
        android.util.Log.i(JOURNAL, "Alerte finie : ${magasin.lire().emise?.raisonFin}")
        if (avant.envoyeeLe == null && !avant.echecEnvoi) return
        repeat(ESSAIS_FIN) { essai ->
            val parti = try {
                transport.envoyer(avant.versProtocole(ContenuClair.TypeSos.Fin))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
            if (parti) return
            delay(ATTENTE_ESSAI_MS * (essai + 1))
        }
    }

    /** L'écran de l'alerte émise terminée a été fermé : il ne se rouvre plus. */
    fun oublierEmission() {
        portee.launch { magasin.changer { if (it.emise?.enCours == false) it.copy(emise = null) else it } }
    }

    // Récepteur

    /**
     * Un message S.O.S reçu de [auteur] (appelé pendant la relève de la messagerie, qu'il ne faut
     * pas rappeler d'ici : les envois partent à côté).
     */
    suspend fun recevoir(auteur: String, sos: ContenuClair.Sos, le: Instant) {
        val effets = magasin.modifier { ReglesSos.recevoir(it, auteur, sos, horloge.millis()) }
        effets.forEach(::produire)
        // L'écran de l'alerte émise se met à jour seul ; l'accusé « vue » retire la notification de secours.
        if (sos.type == ContenuClair.TypeSos.Vue) NotificationsSos.retirerSecours(appContext)
    }

    /** « J'ai vu » (EF-SOS-06) : la sonnerie se coupe, l'émetteur est prévenu, l'alerte reste affichée. */
    fun jaiVu(id: String) {
        portee.launch {
            val effets = magasin.modifier { ReglesSos.jaiVu(it, id, horloge.millis()) }
            effets.forEach(::produire)
        }
    }

    /**
     * Code d'annulation saisi pour l'alerte reçue [id] (cahier 6.8). Vérifié ici, sur le témoin
     * envoyé par l'émetteur : s'il est juste, l'alerte est close et l'émetteur l'apprend. Faux si le
     * code est faux, ou si l'émetteur n'a pas de code (voir [cloreSansCode]).
     */
    suspend fun clore(id: String, code: String): Boolean {
        val temoin = magasin.lire().recue(id)?.temoinCode ?: return false
        val juste = withContext(Dispatchers.Default) { TemoinSecret.verifier(code, temoin, TemoinSecret.Usage.CodeAnnulationSos) }
        if (!juste) return false
        val effets = magasin.modifier { ReglesSos.clore(it, id, horloge.millis()) }
        effets.forEach(::produire)
        return true
    }

    /** L'émetteur n'a pas créé de code : je clos après une confirmation (choix de Yassine du 30/11/2026). */
    fun cloreSansCode(id: String) {
        portee.launch {
            if (magasin.lire().recue(id)?.temoinCode != null) return@launch
            val effets = magasin.modifier { ReglesSos.clore(it, id, horloge.millis()) }
            effets.forEach(::produire)
        }
    }

    /** Je refuse la fin programmée par la phrase de l'émetteur. */
    fun maintenir(id: String) {
        portee.launch {
            val effets = magasin.modifier { ReglesSos.maintenir(it, id, horloge.millis()) }
            effets.forEach(::produire)
        }
    }

    /** L'écran d'une alerte reçue et terminée est fermé. */
    fun fermer(id: String) {
        portee.launch {
            magasin.changer { ReglesSos.fermer(it, id) }
            NotificationsSos.retirerAlerte(appContext, id)
        }
    }

    // Réglages

    fun changerReglages(transformation: (ReglagesSos) -> ReglagesSos) {
        portee.launch { magasin.changer { it.copy(reglages = transformation(it.reglages)) } }
    }

    /** Le contact du partenaire choisi dans le carnet : son numéro sert à « Appeler » et au SMS de secours. */
    internal fun choisirContact(contact: ContactsSos.Lu) = changerReglages {
        it.copy(contactCle = contact.cle, contactNom = contact.nom, numeroPartenaire = TextesSos.numeroNettoye(contact.numero.orEmpty()))
    }

    internal fun oublierContact() = changerReglages { it.copy(contactCle = null, contactNom = null, numeroPartenaire = "") }

    /**
     * Relit la fiche du contact retenu. Sans la permission des contacts, ou si le contact a été
     * supprimé, le dernier numéro connu est gardé.
     */
    fun actualiserContact() {
        portee.launch {
            val cle = magasin.lire().reglages.contactCle ?: return@launch
            val lu = ContactsSos.relire(appContext, cle) ?: return@launch
            val numero = TextesSos.numeroNettoye(lu.numero.orEmpty())
            magasin.changer { etat ->
                val r = etat.reglages
                if (r.contactCle != cle || (r.contactNom == lu.nom && r.numeroPartenaire == numero && r.contactCle == lu.cle)) etat
                else etat.copy(reglages = r.copy(contactCle = lu.cle, contactNom = lu.nom, numeroPartenaire = numero))
            }
        }
    }

    /**
     * Crée ou change le code d'annulation de mes alertes. Seul son témoin est gardé ; il part dans
     * chaque nouvelle alerte. Une alerte déjà en cours garde l'ancien.
     */
    suspend fun definirCode(code: String) {
        val temoin = withContext(Dispatchers.Default) { TemoinSecret.creer(code, TemoinSecret.Usage.CodeAnnulationSos) }
        magasin.changer { it.copy(reglages = it.reglages.copy(temoinCode = temoin)) }
    }

    /** Alerte d'essai (EF-SOS-10) : même chemin qu'une vraie, marquée « TEST » partout. */
    fun essai(): Boolean = declencher(test = true)

    // Son d'origine (ADR 0001)

    internal suspend fun retenirSon(transformation: (EtatSos) -> EtatSos) = magasin.changer(transformation)

    /** Travail qui doit survivre au service qui le lance (écriture de l'état, envoi). */
    internal fun enArrierePlan(travail: suspend () -> Unit) {
        portee.launch { travail() }
    }

    private fun produire(effet: EffetSos) {
        when (effet) {
            is EffetSos.Sonner -> ServiceSonnerieSos.demarrer(appContext, effet.id)
            is EffetSos.NotifierSansSon -> portee.launch {
                magasin.lire().recue(effet.id)?.let { NotificationsSos.alerteSansSon(appContext, it, nom(it.auteur)) }
            }
            is EffetSos.CouperSon -> {
                ServiceSonnerieSos.couper(appContext, effet.id)
                portee.launch {
                    magasin.lire().recue(effet.id)?.let { NotificationsSos.alerteSansSon(appContext, it, nom(it.auteur)) }
                }
            }
            is EffetSos.Accuser -> portee.launch { accuser(effet) }
            is EffetSos.ChercherAdresse -> portee.launch { chercherAdresse(effet.id) }
            is EffetSos.Informer -> portee.launch {
                if (ServiceSonnerieSos.actif) return@launch
                magasin.lire().recue(effet.id)?.let { NotificationsSos.alerteSansSon(appContext, it, nom(it.auteur)) }
            }
            is EffetSos.FinirEmission -> portee.launch {
                val finie = magasin.lire().emise ?: return@launch
                envoyerFin(finie)
            }
        }
    }

    private suspend fun accuser(effet: EffetSos.Accuser) {
        val contenu = ContenuClair.Sos(alerte = effet.id, type = effet.type, test = effet.test, declencheeLe = effet.declencheeLe)
        repeat(ESSAIS_ACCUSE) { essai ->
            val parti = try {
                transport.envoyer(contenu, pour = setOf(effet.auteur))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.i(JOURNAL, "Accusé S.O.S non envoyé : ${e.javaClass.simpleName}")
                false
            }
            if (parti) return
            delay(ATTENTE_ESSAI_MS * (essai + 1))
        }
    }

    private suspend fun chercherAdresse(id: String) {
        if (!AdressesSos.ACTIVE) return
        val point = magasin.lire().recue(id)?.derniere ?: return
        val adresse = AdressesSos.chercher(appContext, point)
        magasin.changer { ReglesSos.adresseTrouvee(it, id, point, adresse) }
    }

    /** Nom affiché de [membre] : son prénom, ou « Ton partenaire ». */
    fun nom(membre: String): String = prenoms.de(membre) ?: "Ton partenaire"

    internal fun batterie(): Int? = Batterie.niveau(appContext)

    internal companion object {
        const val JOURNAL = "CocooningSos"
        const val ESSAIS_ACCUSE = 5
        const val ESSAIS_FIN = 6
        const val ATTENTE_ESSAI_MS = 5_000L
    }
}

/** Niveau et charge de la batterie, pour le rythme de l'alerte et l'économie extrême (cahier 6.9). */
internal object Batterie {
    fun niveau(context: Context): Int? = runCatching {
        context.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            .takeIf { it in 0..100 }
    }.getOrNull()

    fun enCharge(context: Context): Boolean = runCatching {
        val etat = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        etat == BatteryManager.BATTERY_STATUS_CHARGING || etat == BatteryManager.BATTERY_STATUS_FULL
    }.getOrDefault(false)

    /** Économie extrême : batterie à 15 % ou moins, hors charge. */
    fun economie(context: Context): Boolean = RythmeSos.economie(niveau(context), enCharge(context))

    /** Le rythme d'envoi de la position selon la batterie (cahier 6.9). */
    fun intervalle(context: Context): Long = RythmeSos.intervalle(niveau(context), enCharge(context))
}

/** La centrale de l'appli, depuis n'importe quel composant Android. */
internal val Context.centraleSos: CentraleSos? get() = (applicationContext as? HoteSos)?.sos
