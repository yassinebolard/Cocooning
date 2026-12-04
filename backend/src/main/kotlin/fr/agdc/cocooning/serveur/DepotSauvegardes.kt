package fr.agdc.cocooning.serveur

import fr.agdc.cocooning.protocole.api.EtatTransfert
import fr.agdc.cocooning.protocole.api.SauvegardeDeposee
import fr.agdc.cocooning.protocole.api.TransfertCree
import io.ktor.http.HttpStatusCode
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readAvailable
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Clock
import java.util.Base64

/**
 * Sauvegardes chiffrées des téléphones (EF-CPT-08) et transferts directs (EF-CPT-09).
 *
 * Le serveur ne lit rien : les fichiers sont chiffrés par une clé tirée de la phrase de
 * l'utilisateur, ou par la clé du QR code. Une sauvegarde par membre, remplacée chaque jour,
 * retrouvée sans compte grâce au localisateur dérivé de la phrase, dont le serveur ne garde que
 * le SHA-256. Un transfert ne sert qu'une fois et expire vite ; son identifiant n'est gardé que
 * haché, comme un jeton.
 */
class DepotSauvegardes(private val base: Base, private val config: ConfigServeur, private val horloge: Clock) {

    private val dossier = File(config.dossierSauvegardesEffectif).apply { mkdirs() }
    private val dossierTransferts = File(dossier, "transferts").apply { mkdirs() }
    private val aleatoire = SecureRandom()

    /** Remplace la sauvegarde du membre de [appelant]. 409 si le localisateur appartient à un autre membre. */
    suspend fun deposer(appelant: Appelant, localisateur: ByteArray, corps: ByteReadChannel): SauvegardeDeposee {
        if (localisateur.size != 32) throw ErreurServeur(HttpStatusCode.BadRequest, "localisateur_invalide", "Localisateur de 32 octets attendu")
        val empreinte = sha256(localisateur)
        val autre = base.tx {
            premier("SELECT membre FROM sauvegardes WHERE localisateur = ?", empreinte) { it.getString(1) }
        }
        if (autre != null && autre != appelant.membre) {
            throw ErreurServeur(HttpStatusCode.Conflict, "phrase_deja_utilisee", "Cette phrase protège déjà une autre sauvegarde")
        }
        val fichier = File(dossier, nomFichier(appelant.membre))
        val taille = recevoir(corps, fichier)
        val le = horloge.millis()
        base.tx {
            executer(
                """INSERT INTO sauvegardes(membre, localisateur, taille, depose_le) VALUES (?, ?, ?, ?)
                   ON CONFLICT(membre) DO UPDATE SET localisateur = excluded.localisateur,
                   taille = excluded.taille, depose_le = excluded.depose_le""",
                appelant.membre, empreinte, taille, le,
            )
        }
        return SauvegardeDeposee(taille, le)
    }

    /** Sauvegarde du membre qui l'a protégée par cette phrase ; 404 si aucune. */
    suspend fun fichier(localisateur: ByteArray): File {
        val membre = base.tx {
            premier("SELECT membre FROM sauvegardes WHERE localisateur = ?", sha256(localisateur)) { it.getString(1) }
        }
        val fichier = membre?.let { File(dossier, nomFichier(it)) }
        if (fichier == null || !fichier.isFile) {
            throw ErreurServeur(HttpStatusCode.NotFound, "sauvegarde_introuvable", "Aucune sauvegarde pour cette phrase")
        }
        return fichier
    }

    /** Ce que le serveur a pour le membre de [appelant], ou nul. */
    suspend fun etat(appelant: Appelant): SauvegardeDeposee? = base.tx {
        premier("SELECT taille, depose_le FROM sauvegardes WHERE membre = ?", appelant.membre) {
            SauvegardeDeposee(it.getLong(1), it.getLong(2))
        }
    }

    // Transferts

    suspend fun creerTransfert(appelant: Appelant, corps: ByteReadChannel): TransfertCree {
        val brut = ByteArray(32).also(aleatoire::nextBytes)
        val id = Base64.getUrlEncoder().withoutPadding().encodeToString(brut)
        val cle = hacher(id)
        val fichier = File(dossierTransferts, cle)
        val taille = recevoir(corps, fichier)
        val expire = horloge.millis() + config.validiteTransfert.toMillis()
        base.tx {
            // Un seul transfert en cours par appareil : le précédent ne sert plus.
            lister("SELECT id FROM transferts WHERE appareil = ?", appelant.appareil) { it.getString(1) }
                .forEach { File(dossierTransferts, it).delete() }
            executer("DELETE FROM transferts WHERE appareil = ?", appelant.appareil)
            executer(
                "INSERT INTO transferts(id, appareil, taille, expire_le, recupere_le) VALUES (?, ?, ?, ?, NULL)",
                cle, appelant.appareil, taille, expire,
            )
        }
        return TransfertCree(id, expire)
    }

    /**
     * Le fichier d'un transfert valable, lu une seule fois : il est marqué récupéré, et la route
     * l'efface par [effacerFichierTransfert] une fois envoyé. La ligne reste une heure pour que
     * l'ancien téléphone voie le transfert abouti. 404 sinon, sans dire s'il a existé.
     */
    suspend fun retirerTransfert(id: String): File {
        val cle = hacher(id)
        val maintenant = horloge.millis()
        val pris = base.tx {
            executer(
                "UPDATE transferts SET recupere_le = ? WHERE id = ? AND recupere_le IS NULL AND expire_le > ?",
                maintenant, cle, maintenant,
            ) == 1
        }
        val fichier = File(dossierTransferts, cle)
        if (!pris || !fichier.isFile) throw ErreurServeur(HttpStatusCode.NotFound, "transfert_introuvable", "Transfert introuvable ou expiré")
        return fichier
    }

    fun effacerFichierTransfert(id: String) {
        File(dossierTransferts, hacher(id)).delete()
    }

    /** Vu par l'appareil qui a déposé le transfert, et lui seul. */
    suspend fun etatTransfert(appelant: Appelant, id: String): EtatTransfert {
        val ligne = base.tx {
            premier("SELECT appareil, expire_le, recupere_le FROM transferts WHERE id = ?", hacher(id)) {
                Triple(it.getString(1), it.getLong(2), it.getObject(3) != null)
            }
        }
        if (ligne == null || ligne.first != appelant.appareil) {
            throw ErreurServeur(HttpStatusCode.NotFound, "transfert_introuvable", "Transfert introuvable")
        }
        return EtatTransfert(recupere = ligne.third, expire = !ligne.third && ligne.second <= horloge.millis())
    }

    /** Fichiers d'un membre effacé : sa sauvegarde et ses transferts ([transferts] tels que rangés en base). */
    fun effacerFichiers(membre: String, transferts: List<String>) {
        File(dossier, nomFichier(membre)).delete()
        transferts.forEach { File(dossierTransferts, it).delete() }
    }

    /** Transferts expirés, ou récupérés depuis plus d'une heure : fichiers et lignes effacés. */
    suspend fun purger() {
        val maintenant = horloge.millis()
        val perimes = base.tx {
            lister(
                "SELECT id FROM transferts WHERE expire_le <= ? OR (recupere_le IS NOT NULL AND recupere_le <= ?)",
                maintenant, maintenant - 3_600_000,
            ) { it.getString(1) }.onEach { executer("DELETE FROM transferts WHERE id = ?", it) }
        }
        perimes.forEach { File(dossierTransferts, it).delete() }
    }

    /** Copie [corps] dans [cible] par un fichier provisoire, sans dépasser la taille permise. */
    private suspend fun recevoir(corps: ByteReadChannel, cible: File): Long {
        val provisoire = File(cible.parentFile, cible.name + ".part")
        var taille = 0L
        try {
            provisoire.outputStream().use { sortie ->
                val tampon = ByteArray(64 * 1024)
                while (true) {
                    // Attend des octets ; -1 une fois le corps entièrement lu.
                    val lus = corps.readAvailable(tampon, 0, tampon.size)
                    if (lus < 0) break
                    taille += lus
                    if (taille > config.tailleMaxSauvegarde) {
                        throw ErreurServeur(HttpStatusCode.PayloadTooLarge, "sauvegarde_trop_grosse", "Sauvegarde de plus de ${config.tailleMaxSauvegarde} octets")
                    }
                    sortie.write(tampon, 0, lus)
                }
            }
            if (taille == 0L) throw ErreurServeur(HttpStatusCode.BadRequest, "sauvegarde_vide", "Fichier vide")
            Files.move(provisoire.toPath(), cible.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            return taille
        } finally {
            provisoire.delete()
        }
    }

    private fun nomFichier(membre: String) = hacher(membre)

    private fun hacher(texte: String) = sha256(texte.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

    private fun sha256(octets: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(octets)
}
