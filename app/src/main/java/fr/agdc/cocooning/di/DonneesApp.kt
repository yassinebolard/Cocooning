package fr.agdc.cocooning.di

import android.app.ActivityManager
import android.content.Context
import android.database.Cursor
import android.net.Uri
import androidx.sqlite.db.SupportSQLiteDatabase
import fr.agdc.cocooning.core.profil.EtatProfils
import fr.agdc.cocooning.core.profil.PhotosProfils
import fr.agdc.cocooning.core.reseau.ErreurReseau
import fr.agdc.cocooning.feature.donnees.DonneesPersonnelles
import fr.agdc.cocooning.feature.donnees.Effacement
import fr.agdc.cocooning.feature.donnees.EtatServeur
import fr.agdc.cocooning.feature.donnees.Quantite
import fr.agdc.cocooning.feature.donnees.ResultatEffacement
import fr.agdc.cocooning.feature.donnees.VerificationCode
import fr.agdc.cocooning.protocole.api.DonneesServeur
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Droits sur les données (ENF-RGPD-03), branchés aux bases, aux préférences et au serveur.
 *
 * L'export écrit un .zip de fichiers JSON : chaque base est vidée table par table, sans les
 * colonnes binaires (clés de médias, vignettes). La base Signal n'y est jamais : ce sont des clés
 * secrètes, pas des données de la personne. Les médias restent hors de l'archive (trop lourds).
 *
 * L'effacement du compte passe d'abord par le serveur, puis vide l'appli par
 * [ActivityManager.clearApplicationUserData] : fichiers, bases, préférences, clés du Keystore,
 * alarmes, tâches et notifications partent d'un coup, comme « Effacer les données » d'Android.
 */
class DonneesApp(
    private val context: Context,
    /** Bases lisibles par leur nom de fichier ; une base absente n'est pas créée pour rien. */
    private val bases: Map<String, () -> SupportSQLiteDatabase>,
    private val nomBaseCycle: String,
    private val dossierMedias: File,
    private val profils: suspend () -> EtatProfils,
    private val modifierProfils: suspend ((EtatProfils) -> EtatProfils) -> Unit,
    private val photos: PhotosProfils,
    private val inscrit: suspend () -> Boolean,
    private val mesDonneesServeur: suspend () -> DonneesServeur?,
    private val effacerCompteServeur: suspend () -> Unit,
    private val sosEnCours: () -> Boolean,
    private val verifierCodeVerrou: suspend (String) -> VerificationCode,
    private val viderCycle: suspend () -> Unit,
    private val apresCycleEfface: suspend () -> Unit,
    private val retirerAgendaTelephone: () -> Unit,
    override val cycleEffacable: Flow<Boolean>,
    override val codeExige: Flow<Boolean>,
    override val partenaire: Flow<String?>,
) : DonneesPersonnelles {

    override suspend fun telephone(): List<Quantite> = withContext(Dispatchers.IO) {
        val etat = profils()
        buildList {
            add(Quantite("Membres connus", etat.autres.size + if (etat.moi != null) 1 else 0))
            compter("cocooning_messagerie.db", "SELECT COUNT(*) FROM messages WHERE supprime_pour_tous = 0")?.let { add(Quantite("Messages", it)) }
            add(Quantite("Médias", dossierMedias.listFiles()?.count { it.isFile } ?: 0))
            compter("cocooning_notes.db", "SELECT COUNT(*) FROM carnet WHERE genre = 'note' AND supprimee = 0")?.let { add(Quantite("Notes", it)) }
            compter("cocooning_agenda.db", "SELECT COUNT(*) FROM evenements WHERE supprime = 0")?.let { add(Quantite("Évènements", it)) }
            compter(nomBaseCycle, "SELECT COUNT(*) FROM cycles")?.takeIf { it > 0 }?.let { add(Quantite("Cycles", it)) }
            compter(nomBaseCycle, "SELECT COUNT(*) FROM journees")?.takeIf { it > 0 }?.let { add(Quantite("Jours notés", it)) }
        }
    }

    override suspend fun serveur(): EtatServeur {
        if (!inscrit()) return EtatServeur.SansCompte
        return try {
            mesDonneesServeur()?.let { EtatServeur.Connu(it) } ?: EtatServeur.SansCompte
        } catch (e: ErreurReseau) {
            EtatServeur.Injoignable
        }
    }

    override suspend fun exporter(cible: Uri): Unit = withContext(Dispatchers.IO) {
        val etat = profils()
        val serveur = if (inscrit()) runCatching { mesDonneesServeur() }.getOrNull() else null
        val sortie = checkNotNull(context.contentResolver.openOutputStream(cible, "wt")) { "Fichier d'export introuvable" }
        ZipOutputStream(sortie.buffered()).use { zip ->
            zip.texte("LISEZMOI.txt", LISEZMOI)
            zip.texte("profils.json", jsonLisible.encodeToString(EtatProfils.serializer(), etat))
            photos.lire(PhotosProfils.MOI)?.let { zip.octets("photos/moi.jpg", it) }
            etat.autres.keys.forEach { membre -> photos.lire(membre)?.let { zip.octets("photos/$membre.jpg", it) } }
            for ((nom, fichier) in EXPORTS) {
                if (!context.getDatabasePath(nom).exists()) continue
                val base = bases[nom] ?: continue
                zip.texte(fichier, vider(base()).toString(2))
            }
            serveur?.let { zip.texte("serveur.json", jsonLisible.encodeToString(DonneesServeur.serializer(), it)) }
        }
    }

    override suspend fun verifierCode(code: String): VerificationCode = verifierCodeVerrou(code)

    override suspend fun effacer(quoi: Effacement): ResultatEffacement = when (quoi) {
        Effacement.Cycle -> effacerCycle()
        Effacement.Compte -> effacerCompte()
    }

    private suspend fun effacerCycle(): ResultatEffacement {
        withContext(Dispatchers.IO) {
            if (context.getDatabasePath(nomBaseCycle).exists()) viderCycle()
            // Les exports « Pour le médecin » encore en cache partent aussi.
            File(context.cacheDir, "exports").deleteRecursively()
        }
        // Accord retiré, partage coupé : le résumé disparaît aussi chez le partenaire.
        modifierProfils { it.copy(consentementCycle = null, partageCycle = fr.agdc.cocooning.core.profil.ReglagesPartageCycle()) }
        apresCycleEfface()
        return ResultatEffacement.Fait
    }

    private suspend fun effacerCompte(): ResultatEffacement {
        if (sosEnCours()) return ResultatEffacement.SosEnCours
        if (inscrit()) {
            try {
                effacerCompteServeur()
            } catch (e: ErreurReseau.HorsLigne) {
                return ResultatEffacement.HorsLigne
            } catch (e: ErreurReseau.Http) {
                // Compte déjà absent du serveur : il ne reste que le téléphone à vider.
                if (e.statut != 401 && e.statut != 404) return ResultatEffacement.Echec
            }
        }
        // L'agenda « Cocooning » du téléphone est dans le Calendar Provider, hors des données de l'appli.
        runCatching { retirerAgendaTelephone() }
        val vide = context.getSystemService(ActivityManager::class.java).clearApplicationUserData()
        return if (vide) ResultatEffacement.Fait else ResultatEffacement.Echec
    }

    private fun compter(nom: String, sql: String): Int? {
        if (!context.getDatabasePath(nom).exists()) return null
        val base = bases[nom] ?: return null
        return runCatching { base().query(sql).use { if (it.moveToFirst()) it.getInt(0) else 0 } }.getOrNull()
    }

    /** Toutes les tables utiles de [base], ligne par ligne, sans colonnes binaires. */
    private fun vider(base: SupportSQLiteDatabase): JSONObject {
        val tables = base.query("SELECT name FROM sqlite_master WHERE type = 'table' ORDER BY name").use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0)) }
        }.filterNot { nom -> TABLES_TECHNIQUES.any { nom.startsWith(it) } }
        val resultat = JSONObject()
        tables.forEach { table ->
            val lignes = JSONArray()
            base.query("SELECT * FROM `$table`").use { c ->
                while (c.moveToNext()) {
                    val ligne = JSONObject()
                    for (i in 0 until c.columnCount) {
                        when (c.getType(i)) {
                            Cursor.FIELD_TYPE_NULL -> ligne.put(c.getColumnName(i), JSONObject.NULL)
                            Cursor.FIELD_TYPE_INTEGER -> ligne.put(c.getColumnName(i), c.getLong(i))
                            Cursor.FIELD_TYPE_FLOAT -> ligne.put(c.getColumnName(i), c.getDouble(i))
                            Cursor.FIELD_TYPE_STRING -> ligne.put(c.getColumnName(i), texteOuJson(c.getString(i)))
                            else -> Unit // binaire : clés et vignettes, illisibles hors de l'appli
                        }
                    }
                    lignes.put(ligne)
                }
            }
            resultat.put(table, lignes)
        }
        return resultat
    }

    /** Un document JSON rangé en texte (note, évènement) est exporté tel quel, lisible. */
    private fun texteOuJson(texte: String): Any {
        val t = texte.trimStart()
        if (t.startsWith("{")) runCatching { return JSONObject(texte) }
        if (t.startsWith("[")) runCatching { return JSONArray(texte) }
        return texte
    }

    private fun ZipOutputStream.texte(nom: String, contenu: String) = octets(nom, contenu.toByteArray(Charsets.UTF_8))

    private fun ZipOutputStream.octets(nom: String, contenu: ByteArray) {
        putNextEntry(ZipEntry(nom))
        write(contenu)
        closeEntry()
    }

    companion object {
        private val jsonLisible = Json {
            prettyPrint = true
            encodeDefaults = true
        }

        /** Base, puis nom du fichier dans l'archive. Jamais `cocooning_signal.db`. */
        private val EXPORTS = listOf(
            "cocooning_messagerie.db" to "messages.json",
            "cocooning_notes.db" to "notes.json",
            "cocooning_agenda.db" to "calendrier.json",
            "cocooning_cycle.db" to "cycle.json",
        )

        private val TABLES_TECHNIQUES = listOf("room_", "sqlite_", "android_", "etat_synchro")

        private val LISEZMOI = """
            Données Cocooning exportées depuis ce téléphone.

            profils.json     ton profil, ceux des autres membres et tes réglages
            photos/          les photos de profil
            messages.json    les messages (texte), accusés, réactions et textes des notes vocales
            notes.json       les notes partagées
            calendrier.json  les évènements du calendrier
            cycle.json       le suivi du cycle, s'il existe sur ce téléphone
            serveur.json     ce que le serveur garde sur toi, si le serveur a répondu

            Les dates sont en millisecondes depuis le 1er janvier 1970 (UTC), ou en jours depuis
            cette date pour le cycle. Les photos, vidéos et notes vocales des messages ne sont pas
            dans ce fichier : enregistre-les depuis la conversation.
        """.trimIndent()
    }
}
