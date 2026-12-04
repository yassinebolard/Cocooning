package fr.agdc.cocooning.feature.sos

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.core.content.ContextCompat

/**
 * Le contact du partenaire dans le carnet du téléphone (choix de Yassine du 30/11/2026) : on retient
 * sa clé de recherche (`LOOKUP_KEY`), stable même si Android renumérote les contacts, et l'on relit
 * son numéro à chaque ouverture de l'appli et à chaque changement du carnet. Rien ne quitte le
 * téléphone.
 */
internal object ContactsSos {

    /** Un contact lu : son nom affiché et le numéro retenu pour le S.O.S. */
    data class Lu(val cle: String, val nom: String, val numero: String?)

    fun lecturePermise(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    /**
     * Le contact choisi dans le sélecteur d'Android ([uri] rendu par `PickContact`). Lisible même sans
     * la permission des contacts : le sélecteur donne un accès ponctuel à ce contact-là.
     */
    fun depuisChoix(resolver: ContentResolver, uri: Uri): Lu? = runCatching {
        val (cle, nom, id) = resolver.query(
            uri,
            arrayOf(ContactsContract.Contacts.LOOKUP_KEY, ContactsContract.Contacts.DISPLAY_NAME, ContactsContract.Contacts._ID),
            null, null, null,
        )?.use { c -> if (c.moveToFirst()) Triple(c.getString(0), c.getString(1).orEmpty(), c.getLong(2)) else null } ?: return null
        Lu(cle, nom, numero(resolver, id))
    }.getOrNull()

    /** Relit le contact retenu ; nul sans permission, ou si le contact a été supprimé. */
    fun relire(context: Context, cle: String): Lu? {
        if (!lecturePermise(context)) return null
        val resolver = context.contentResolver
        return runCatching {
            val adresse = ContactsContract.Contacts.lookupContact(
                resolver, Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_LOOKUP_URI, cle),
            ) ?: return null
            depuisChoix(resolver, adresse)
        }.getOrNull()
    }

    /** Le numéro par défaut du contact, sinon son mobile, sinon le premier. */
    private fun numero(resolver: ContentResolver, contact: Long): String? = resolver.query(
        Phone.CONTENT_URI,
        arrayOf(Phone.NUMBER, Phone.TYPE, Phone.IS_SUPER_PRIMARY),
        "${Phone.CONTACT_ID} = ?",
        arrayOf(contact.toString()),
        null,
    )?.use { c ->
        val numeros = buildList {
            while (c.moveToNext()) add(Triple(c.getString(0).orEmpty(), c.getInt(1), c.getInt(2) != 0))
        }.filter { it.first.isNotBlank() }
        (numeros.firstOrNull { it.third } ?: numeros.firstOrNull { it.second == Phone.TYPE_MOBILE } ?: numeros.firstOrNull())?.first
    }
}
