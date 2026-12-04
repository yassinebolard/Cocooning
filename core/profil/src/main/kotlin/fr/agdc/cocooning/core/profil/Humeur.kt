package fr.agdc.cocooning.core.profil

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** Une puce à choisir : un besoin du jour ou une humeur (EF-NTF-08). */
data class PuceHumeur(
    /** Code stable envoyé à l'autre téléphone ; ne jamais le renommer. */
    val code: String,
    val type: Type,
    private val feminin: String,
    private val masculin: String = feminin,
) {
    enum class Type { Humeur, Besoin }

    /** Libellé accordé au sexe de la personne qui envoie (EF-NTF-09). */
    fun libelle(sexe: Sexe?): String = accorder(feminin, masculin, sexe)
}

/** Les mêmes puces pour les deux membres, accordées au sexe de celui qui envoie. */
object CatalogueHumeur {
    val puces: List<PuceHumeur> = listOf(
        PuceHumeur("humeur.joie", PuceHumeur.Type.Humeur, "Joyeuse", "Joyeux"),
        PuceHumeur("humeur.serenite", PuceHumeur.Type.Humeur, "Sereine", "Serein"),
        PuceHumeur("humeur.amour", PuceHumeur.Type.Humeur, "Amoureuse", "Amoureux"),
        PuceHumeur("humeur.calin", PuceHumeur.Type.Humeur, "Câline", "Câlin"),
        PuceHumeur("humeur.fatigue", PuceHumeur.Type.Humeur, "Fatiguée", "Fatigué"),
        PuceHumeur("humeur.stress", PuceHumeur.Type.Humeur, "Stressée", "Stressé"),
        PuceHumeur("humeur.irritable", PuceHumeur.Type.Humeur, "Irritable"),
        PuceHumeur("humeur.tristesse", PuceHumeur.Type.Humeur, "Triste"),
        PuceHumeur("humeur.malade", PuceHumeur.Type.Humeur, "Malade"),
        PuceHumeur("besoin.calme", PuceHumeur.Type.Besoin, "Besoin de calme"),
        PuceHumeur("besoin.calin", PuceHumeur.Type.Besoin, "Envie d'un câlin"),
        PuceHumeur("besoin.parler", PuceHumeur.Type.Besoin, "Besoin de parler"),
        PuceHumeur("besoin.aide", PuceHumeur.Type.Besoin, "Besoin d'aide à la maison"),
        PuceHumeur("besoin.seul", PuceHumeur.Type.Besoin, "Besoin d'être seule", "Besoin d'être seul"),
        PuceHumeur("besoin.sortir", PuceHumeur.Type.Besoin, "Envie de sortir"),
    )

    private val parCode = puces.associateBy { it.code }

    fun puce(code: String): PuceHumeur? = parCode[code]

    /** Codes connus seulement, dans l'ordre du catalogue : un code d'une version future est ignoré. */
    fun connus(codes: Collection<String>): List<PuceHumeur> = puces.filter { it.code in codes }
}

/**
 * Les besoins et l'humeur qu'un membre a envoyés (EF-NTF-08). Un seul envoi actif par membre ;
 * il s'éteint le lendemain à 4 h, heure du téléphone qui l'affiche (EF-NTF-11).
 */
@Serializable
data class EnvoiHumeur(
    val puces: List<String>,
    val texte: String? = null,
    /** Millisecondes depuis 1970 (UTC), heure de l'expéditeur. */
    val le: Long,
) {
    init {
        require(puces.isNotEmpty() || !texte.isNullOrBlank()) { "Un envoi porte au moins une puce ou un texte" }
    }

    fun expireLe(zone: ZoneId): Instant {
        val lendemain = Instant.ofEpochMilli(le).atZone(zone).toLocalDate().plusDays(1)
        return lendemain.atTime(HEURE_FIN).atZone(zone).toInstant()
    }

    fun actif(maintenant: Instant, zone: ZoneId): Boolean = maintenant.isBefore(expireLe(zone))

    /**
     * Phrase de la notification et de la carte : « Myla : fatiguée, besoin de calme ». Les libellés
     * sont accordés au sexe de l'expéditeur ; le texte libre suit, entre guillemets.
     */
    fun resume(prenom: String, sexe: Sexe?): String {
        val libelles = CatalogueHumeur.connus(puces).map { it.libelle(sexe).replaceFirstChar(Char::lowercase) }
        val corps = buildList {
            if (libelles.isNotEmpty()) add(libelles.joinToString(", "))
            texte?.takeIf { it.isNotBlank() }?.let { add("« ${it.trim()} »") }
        }.joinToString(" ")
        return "$prenom : $corps"
    }

    companion object {
        const val TEXTE_MAX = 120
        val HEURE_FIN: LocalTime = LocalTime.of(4, 0)
    }
}
