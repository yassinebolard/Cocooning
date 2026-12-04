package fr.agdc.cocooning.core.agenda.telephone

import android.Manifest
import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import fr.agdc.cocooning.core.agenda.domaine.Evenement
import fr.agdc.cocooning.core.agenda.domaine.Frequence
import fr.agdc.cocooning.core.agenda.domaine.Occurrence
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Un agenda du téléphone (Google, Samsung, local…), proposé à l'import en lecture (EF-CAL-04). */
data class AgendaDuTelephone(val id: Long, val nom: String, val compte: String, val couleur: Long)

/** Ce que les écrans lisent des agendas du téléphone (remplacé par un faux dans les tests). */
interface AgendasDuTelephone {
    fun peutLire(): Boolean
    fun peutEcrire(): Boolean
    fun agendas(): List<AgendaDuTelephone>
    fun occurrences(ids: Set<Long>, de: LocalDateTime, a: LocalDateTime, zone: ZoneId): List<Occurrence>
}

/**
 * Lien avec le Calendar Provider d'Android :
 *
 * - EF-CAL-03 : un agenda local « Cocooning » (ACCOUNT_TYPE_LOCAL) reçoit une copie des
 *   évènements. Il n'est rattaché à aucun compte en ligne : Google Agenda ou Samsung Calendar
 *   l'affichent sur le téléphone sans l'envoyer à leurs serveurs. Il est en lecture seule pour les
 *   autres applis : on modifie dans Cocooning, la copie suit ;
 * - EF-CAL-04 : lecture des agendas choisis par l'utilisateur, sans jamais y écrire.
 *
 * Sans l'autorisation d'Android, tout renvoie vide ou faux, sans erreur.
 */
class AgendaTelephone(context: Context) : AgendasDuTelephone {
    private val context = context.applicationContext
    private val resolver get() = context.contentResolver

    override fun peutLire(): Boolean = accordee(Manifest.permission.READ_CALENDAR)

    override fun peutEcrire(): Boolean = peutLire() && accordee(Manifest.permission.WRITE_CALENDAR)

    private fun accordee(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /** Agendas du téléphone visibles, sauf celui de Cocooning. */
    override fun agendas(): List<AgendaDuTelephone> = sansErreur(emptyList()) {
        if (!peutLire()) return@sansErreur emptyList()
        val colonnes = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.ACCOUNT_TYPE,
            CalendarContract.Calendars.CALENDAR_COLOR,
        )
        resolver.query(CalendarContract.Calendars.CONTENT_URI, colonnes, "${CalendarContract.Calendars.VISIBLE} = 1", null, null)?.use { c ->
            buildList {
                while (c.moveToNext()) {
                    if (c.getString(2) == NOM_COMPTE && c.getString(3) == CalendarContract.ACCOUNT_TYPE_LOCAL) continue
                    add(AgendaDuTelephone(c.getLong(0), c.getString(1).orEmpty(), c.getString(2).orEmpty(), c.getInt(4).toLong() and 0xFFFFFFFF))
                }
            }.sortedBy { it.nom.lowercase() }
        }.orEmpty()
    }

    /** Occurrences des agendas [ids] qui touchent [[de], [a][, heures locales de [zone]. */
    override fun occurrences(ids: Set<Long>, de: LocalDateTime, a: LocalDateTime, zone: ZoneId): List<Occurrence> = sansErreur(emptyList()) {
        if (ids.isEmpty() || !peutLire()) return@sansErreur emptyList()
        val noms = agendas().associate { it.id to it.nom }
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .also { ContentUris.appendId(it, de.atZone(zone).toInstant().toEpochMilli()) }
            .also { ContentUris.appendId(it, a.atZone(zone).toInstant().toEpochMilli()) }
            .build()
        val colonnes = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.DISPLAY_COLOR,
            CalendarContract.Instances.CALENDAR_ID,
        )
        val filtre = "${CalendarContract.Instances.CALENDAR_ID} IN (${ids.joinToString(",")})"
        resolver.query(uri, colonnes, filtre, null, null)?.use { c ->
            buildList {
                while (c.moveToNext()) {
                    val journee = c.getInt(5) == 1
                    // Une journée est rangée en UTC dans le Calendar Provider.
                    val zoneLecture = if (journee) ZoneOffset.UTC else zone
                    val debut = LocalDateTime.ofInstant(Instant.ofEpochMilli(c.getLong(1)), zoneLecture)
                    val fin = LocalDateTime.ofInstant(Instant.ofEpochMilli(c.getLong(2)), zoneLecture)
                    add(
                        Occurrence(
                            cle = "tel-${c.getLong(0)}@${c.getLong(1)}",
                            idEvenement = null,
                            titre = c.getString(3).orEmpty().ifBlank { "Sans titre" },
                            lieu = c.getString(4).orEmpty(),
                            debut = debut,
                            fin = maxOf(fin, debut),
                            journee = journee,
                            couleur = c.getInt(6).toLong() and 0xFFFFFFFF,
                            agendaTelephone = noms[c.getLong(7)].orEmpty(),
                        ),
                    )
                }
            }
        }.orEmpty()
    }

    /**
     * Recopie [evenements] dans l'agenda « Cocooning » du téléphone (EF-CAL-03), en le créant au
     * besoin : ajoute, met à jour et retire ce qu'il faut. Vrai si la copie est à jour.
     */
    fun recopier(evenements: List<Evenement>): Boolean = sansErreur(false) {
        if (!peutEcrire()) return@sansErreur false
        val agenda = agendaCocooning() ?: creerAgendaCocooning() ?: return@sansErreur false
        val existants = mutableMapOf<String, Pair<Long, String?>>()
        resolver.query(
            CalendarContract.Events.CONTENT_URI,
            arrayOf(CalendarContract.Events._ID, CalendarContract.Events._SYNC_ID, CalendarContract.Events.SYNC_DATA1),
            "${CalendarContract.Events.CALENDAR_ID} = ?",
            arrayOf(agenda.toString()),
            null,
        )?.use { c -> while (c.moveToNext()) c.getString(1)?.let { existants[it] = c.getLong(0) to c.getString(2) } }

        val operations = ArrayList<ContentProviderOperation>()
        val voulus = evenements.associateBy { it.id }
        for ((id, existant) in existants) {
            if (id !in voulus) operations += ContentProviderOperation.newDelete(enAdaptateur(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, existant.first))).build()
        }
        for (evenement in evenements) {
            val valeurs = valeurs(agenda, evenement)
            val empreinte = valeurs.toString().hashCode().toString()
            valeurs.put(CalendarContract.Events.SYNC_DATA1, empreinte)
            val existant = existants[evenement.id]
            operations += when {
                existant == null -> ContentProviderOperation.newInsert(enAdaptateur(CalendarContract.Events.CONTENT_URI)).withValues(valeurs).build()
                existant.second == empreinte -> continue
                else -> ContentProviderOperation.newUpdate(enAdaptateur(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, existant.first)))
                    .withValues(valeurs).build()
            }
        }
        if (operations.isNotEmpty()) resolver.applyBatch(CalendarContract.AUTHORITY, operations)
        true
    }

    /** Retire l'agenda « Cocooning » du téléphone, et toutes ses copies, quand la copie est coupée. */
    fun retirerCopie(): Boolean = sansErreur(false) {
        if (!peutEcrire()) return@sansErreur false
        val agenda = agendaCocooning() ?: return@sansErreur true
        resolver.delete(enAdaptateur(ContentUris.withAppendedId(CalendarContract.Calendars.CONTENT_URI, agenda)), null, null)
        true
    }

    private fun valeurs(agenda: Long, evenement: Evenement): ContentValues = ContentValues().apply {
        val horaire = evenement.horaire
        put(CalendarContract.Events.CALENDAR_ID, agenda)
        put(CalendarContract.Events._SYNC_ID, evenement.id)
        put(CalendarContract.Events.TITLE, evenement.titre)
        put(CalendarContract.Events.EVENT_LOCATION, evenement.lieu)
        put(CalendarContract.Events.EVENT_COLOR, evenement.couleur.argb.toInt())
        // Les rappels sont donnés par Cocooning, aux seuls membres concernés : pas de double alarme.
        put(CalendarContract.Events.HAS_ALARM, 0)
        put(CalendarContract.Events.ACCESS_LEVEL, CalendarContract.Events.ACCESS_DEFAULT)
        val debut: Long
        val fin: Long
        if (horaire.journee) {
            put(CalendarContract.Events.ALL_DAY, 1)
            put(CalendarContract.Events.EVENT_TIMEZONE, "UTC")
            debut = LocalDate.parse(horaire.debut).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            fin = LocalDate.parse(horaire.fin).plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        } else {
            put(CalendarContract.Events.ALL_DAY, 0)
            put(CalendarContract.Events.EVENT_TIMEZONE, horaire.fuseau)
            val zone = ZoneId.of(horaire.fuseau)
            debut = LocalDateTime.parse(horaire.debut).atZone(zone).toInstant().toEpochMilli()
            fin = LocalDateTime.parse(horaire.fin).atZone(zone).toInstant().toEpochMilli()
        }
        put(CalendarContract.Events.DTSTART, debut)
        val rrule = evenement.frequence.rrule
        if (rrule == null || evenement.frequence == Frequence.Aucune) {
            put(CalendarContract.Events.DTEND, fin)
            putNull(CalendarContract.Events.RRULE)
            putNull(CalendarContract.Events.DURATION)
        } else {
            // Un évènement répété prend une durée, pas de fin (règle du Calendar Provider).
            putNull(CalendarContract.Events.DTEND)
            put(CalendarContract.Events.RRULE, rrule)
            val secondes = ((fin - debut) / 1000).coerceAtLeast(0)
            put(CalendarContract.Events.DURATION, if (horaire.journee) "P${secondes / 86_400}D" else "PT${secondes}S")
        }
    }

    private fun agendaCocooning(): Long? = resolver.query(
        CalendarContract.Calendars.CONTENT_URI,
        arrayOf(CalendarContract.Calendars._ID),
        "${CalendarContract.Calendars.ACCOUNT_NAME} = ? AND ${CalendarContract.Calendars.ACCOUNT_TYPE} = ?",
        arrayOf(NOM_COMPTE, CalendarContract.ACCOUNT_TYPE_LOCAL),
        null,
    )?.use { c -> if (c.moveToFirst()) c.getLong(0) else null }

    private fun creerAgendaCocooning(): Long? {
        val valeurs = ContentValues().apply {
            put(CalendarContract.Calendars.ACCOUNT_NAME, NOM_COMPTE)
            put(CalendarContract.Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            put(CalendarContract.Calendars.NAME, NOM_COMPTE)
            put(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME, NOM_COMPTE)
            put(CalendarContract.Calendars.CALENDAR_COLOR, COULEUR_AGENDA.toInt())
            // Lecture seule pour les autres applis : on modifie dans Cocooning.
            put(CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL, CalendarContract.Calendars.CAL_ACCESS_READ)
            put(CalendarContract.Calendars.OWNER_ACCOUNT, NOM_COMPTE)
            put(CalendarContract.Calendars.VISIBLE, 1)
            put(CalendarContract.Calendars.SYNC_EVENTS, 1)
            put(CalendarContract.Calendars.CALENDAR_TIME_ZONE, ZoneId.systemDefault().id)
        }
        return resolver.insert(enAdaptateur(CalendarContract.Calendars.CONTENT_URI), valeurs)?.let(ContentUris::parseId)
    }

    /** Écrire comme l'adaptateur de synchro du compte local : seul moyen d'écrire dans un agenda en lecture seule. */
    private fun enAdaptateur(uri: Uri): Uri = uri.buildUpon()
        .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
        .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_NAME, NOM_COMPTE)
        .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
        .build()

    private inline fun <T> sansErreur(defaut: T, bloc: () -> T): T = try {
        bloc()
    } catch (e: SecurityException) {
        defaut
    } catch (e: IllegalArgumentException) {
        defaut
    } catch (e: android.database.sqlite.SQLiteException) {
        defaut
    } catch (e: android.content.OperationApplicationException) {
        defaut
    } catch (e: android.os.RemoteException) {
        defaut
    }

    companion object {
        const val NOM_COMPTE = "Cocooning"

        /** Lavande de la marque, couleur de l'agenda dans les applis du téléphone. */
        private const val COULEUR_AGENDA = 0xFF7C5CC4
    }
}
