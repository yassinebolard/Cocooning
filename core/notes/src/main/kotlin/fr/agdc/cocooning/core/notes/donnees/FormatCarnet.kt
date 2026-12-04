package fr.agdc.cocooning.core.notes.donnees

import fr.agdc.cocooning.core.notes.domaine.DocumentDossier
import fr.agdc.cocooning.core.notes.domaine.DocumentNote
import fr.agdc.cocooning.core.notes.domaine.ObjetCarnet
import fr.agdc.cocooning.core.notes.domaine.ancien.DocumentNoteV1
import fr.agdc.cocooning.core.notes.domaine.ancien.dossierNecessaire
import fr.agdc.cocooning.core.notes.domaine.ancien.versFormat2
import kotlinx.serialization.json.Json

/** Une ligne de la table `carnet`, sans Room. */
data class LigneCarnet(
    val id: String,
    val genre: String,
    val document: String,
    val supprimee: Boolean,
    val modifieeLe: Long,
)

/** Lecture et écriture du carnet en JSON, et conversion de l'ancienne table. */
object FormatCarnet {
    const val GENRE_NOTE = "note"
    const val GENRE_DOSSIER = "dossier"

    private val json = Json { ignoreUnknownKeys = true }

    fun encoder(objet: ObjetCarnet): String = json.encodeToString(ObjetCarnet.serializer(), objet)

    /** L'objet, ou null si le JSON est illisible. */
    fun decoder(document: String): ObjetCarnet? = runCatching { json.decodeFromString(ObjetCarnet.serializer(), document) }.getOrNull()

    fun decoderV1(document: String): DocumentNoteV1? = runCatching { json.decodeFromString(DocumentNoteV1.serializer(), document) }.getOrNull()

    fun genre(objet: ObjetCarnet): String = when (objet) {
        is DocumentNote -> GENRE_NOTE
        is DocumentDossier -> GENRE_DOSSIER
    }

    fun ligne(objet: ObjetCarnet) = LigneCarnet(
        id = objet.id,
        genre = genre(objet),
        document = encoder(objet),
        supprimee = when (objet) {
            is DocumentNote -> objet.supprimee.valeur
            is DocumentDossier -> objet.supprime.valeur
        },
        modifieeLe = objet.derniereModification.temps,
    )

    /**
     * Les lignes du carnet tirées des notes du format 1 ([documentsV1], JSON de l'ancienne table)
     * : chaque note convertie, puis les dossiers des catégories utilisées. Une ligne illisible est
     * laissée de côté ; elle reste dans l'ancienne table, qui n'est pas effacée.
     */
    fun convertirAnciennes(documentsV1: List<String>): List<LigneCarnet> {
        val anciennes = documentsV1.mapNotNull(::decoderV1)
        val notes = anciennes.map { it.versFormat2() }
        val dossiers = anciennes.filterNot { it.supprimee.valeur }.mapNotNull { it.dossierNecessaire() }.distinctBy { it.id }
        return (notes + dossiers).map(::ligne)
    }
}
