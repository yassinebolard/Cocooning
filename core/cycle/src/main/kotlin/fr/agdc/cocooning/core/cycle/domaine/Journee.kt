package fr.agdc.cocooning.core.cycle.domaine

import java.time.LocalDate

/*
 * Questionnaire quotidien du cycle (EF-CYC-05 à 08, cahier des charges section 5.4).
 *
 * Les réponses restent sur le téléphone de madame, dans la base chiffrée du cycle. Elles ne font
 * jamais partie du résumé partagé (EF-CYC-12) : monsieur ne voit aucune réponse brute.
 */

/** Humeur du jour, de très mal à très bien (5 icônes, adaptées de l'échelle du DRSP). */
enum class Humeur(val niveau: Int) { TresMal(1), Mal(2), Moyen(3), Bien(4), TresBien(5) }

enum class Emotion { Triste, Anxieuse, Irritable, SautesHumeur, Debordee, Sereine, Joyeuse }

enum class Sommeil { Bien, Moyen, Mal, Trop }

enum class ZoneDouleur { Ventre, Dos, Tete, Seins, Articulations }

enum class Flux { Spotting, Leger, Moyen, Abondant, TresAbondant }

enum class SigneCorps { Ballonnements, Fringales, Acne, Nausees, Libido }

/** Réponse à « As-tu du mal à te concentrer ? ». */
enum class Concentration { Oui, UnPeu, Non }

/**
 * Réponse à « Calmée par un antidouleur ? », posée pendant les règles quand la douleur atteint
 * [Questionnaire.SEUIL_ANTIDOULEUR] (section 5.5, signe d'alerte endométriose).
 */
enum class Antidouleur { Oui, Non, PasPris }

/** Glaire cervicale, de la plus sèche à la plus filante. */
enum class Glaire { Seche, Collante, Cremeuse, Aqueuse, Filante }

enum class TestLh { Negatif, Positif }

/**
 * Réponses de madame pour un jour. Tout est facultatif : une réponse vide n'est pas une erreur.
 *
 * @param intensiteDouleur de 0 à 10, nulle si madame n'a rien indiqué.
 * @param temperature température basale en centièmes de degré (3655 pour 36,55 °C), pour éviter
 *   les arrondis des nombres à virgule.
 * @param passee madame a choisi « Passer » ce jour-là : plus de rappel, rien n'est perdu (EF-CYC-08).
 */
data class Journee(
    val date: LocalDate,
    val humeur: Humeur? = null,
    val emotions: Set<Emotion> = emptySet(),
    val energie: Int? = null,
    val sommeil: Sommeil? = null,
    val douleurs: Set<ZoneDouleur> = emptySet(),
    val intensiteDouleur: Int? = null,
    val antidouleur: Antidouleur? = null,
    val flux: Flux? = null,
    val caillots: Boolean = false,
    val corps: Set<SigneCorps> = emptySet(),
    val concentration: Concentration? = null,
    val temperature: Int? = null,
    val glaire: Glaire? = null,
    val testLh: TestLh? = null,
    /** Codes des besoins du jour, ceux de [fr.agdc.cocooning.core.profil.CatalogueHumeur]. */
    val besoins: Set<String> = emptySet(),
    val passee: Boolean = false,
) {
    /** Au moins une réponse : le jour compte comme rempli. */
    val remplie: Boolean
        get() = humeur != null || emotions.isNotEmpty() || energie != null || sommeil != null ||
            douleurs.isNotEmpty() || intensiteDouleur != null || antidouleur != null || flux != null || caillots ||
            corps.isNotEmpty() || concentration != null || besoins.isNotEmpty() || aSignesOvulation

    val aSignesOvulation: Boolean get() = temperature != null || glaire != null || testLh != null

    /** Les valeurs hors limites sont ramenées dans leurs bornes. */
    fun bornee(): Journee = copy(
        energie = energie?.coerceIn(ENERGIE),
        intensiteDouleur = intensiteDouleur?.coerceIn(INTENSITE),
        temperature = temperature?.coerceIn(TEMPERATURE),
    )

    companion object {
        val ENERGIE = 1..5
        val INTENSITE = 0..10

        /** De 35,00 à 38,50 °C, en centièmes. */
        val TEMPERATURE = 3500..3850

        /** Pas du compteur de température, en centièmes (0,05 °C). */
        const val PAS_TEMPERATURE = 5

        /** Valeur de départ du compteur quand aucune température n'a encore été notée. */
        const val TEMPERATURE_DEPART = 3650
    }
}

/**
 * Réglages du questionnaire, sur le téléphone de madame. Tout est coupé par défaut.
 *
 * @param rappel notification à [heureRappel] (minutes depuis minuit) les jours non remplis (EF-CYC-06).
 * @param enPause plus de rappel, le questionnaire reste ouvert à la demande (EF-CYC-08).
 * @param signesOvulation ajoute température, glaire et test LH (EF-CYC-05). Sans lien avec le
 *   partage : ces signes ne partent jamais chez monsieur.
 */
data class ReglagesQuestionnaire(
    val rappel: Boolean = false,
    val heureRappel: Int = HEURE_PAR_DEFAUT,
    val enPause: Boolean = false,
    val signesOvulation: Boolean = false,
) {
    /** Un rappel doit être posé. */
    val rappelActif: Boolean get() = rappel && !enPause

    companion object {
        /** 20 h 30. */
        const val HEURE_PAR_DEFAUT = 20 * 60 + 30
    }
}

/** Les questions possibles, dans l'ordre de l'écran. */
enum class Question {
    Humeur, Emotions, Energie, Sommeil, Douleur, Flux, Corps, Concentration, Temperature, Glaire, TestLh, Besoins,
}

/**
 * Choix des questions selon la phase (EF-CYC-07, section 5.4).
 *
 * - tous les jours : humeur, émotions, énergie, sommeil, douleur, et les besoins du jour en dernier ;
 * - pendant les règles : flux ;
 * - phases ovulatoire et lutéale : signes du corps ;
 * - fin de phase lutéale (les [JOURS_FIN_LUTEALE] derniers jours avant les règles prévues, ou en
 *   retard) : concentration ;
 * - avec les signes d'ovulation : température chaque jour, glaire hors des règles, test LH autour
 *   de la fenêtre fertile.
 *
 * Une question déjà répondue ce jour-là reste affichée même si la phase a changé depuis (une date
 * de règles corrigée ne cache aucune réponse).
 */
object Questionnaire {

    const val JOURS_FIN_LUTEALE = 5

    /** Jours avant la fenêtre fertile et après l'ovulation où le test LH est proposé. */
    const val MARGE_TEST_LH = 2

    /** Intensité de douleur à partir de laquelle « Calmée par un antidouleur ? » est demandé. */
    const val SEUIL_ANTIDOULEUR = 5

    /**
     * La sous-question de la douleur : pendant les règles (le flux est demandé) avec une douleur
     * d'au moins [SEUIL_ANTIDOULEUR], ou déjà répondue.
     */
    fun demanderAntidouleur(questions: List<Question>, journee: Journee): Boolean =
        journee.antidouleur != null ||
            (Question.Flux in questions && (journee.intensiteDouleur ?: 0) >= SEUIL_ANTIDOULEUR)

    fun questions(etat: EtatCycle, reglages: ReglagesQuestionnaire, deja: Journee?, date: LocalDate): List<Question> {
        val choisies = buildSet {
            add(Question.Humeur)
            add(Question.Emotions)
            add(Question.Energie)
            add(Question.Sommeil)
            add(Question.Douleur)
            if (etat is EtatCycle.Suivi) {
                val regles = etat.reglesEnCours || etat.jour <= etat.dureeRegles
                if (regles) add(Question.Flux)
                if (!regles && etat.phase in setOf(Phase.Ovulatoire, Phase.Luteale)) add(Question.Corps)
                if (finLuteale(etat, date)) add(Question.Concentration)
                if (reglages.signesOvulation) {
                    add(Question.Temperature)
                    if (!regles) add(Question.Glaire)
                    val debutLh = etat.fenetreFertile.start.minusDays(MARGE_TEST_LH.toLong())
                    val finLh = etat.ovulationEstimee.plusDays(MARGE_TEST_LH.toLong())
                    if (!date.isBefore(debutLh) && !date.isAfter(finLh)) add(Question.TestLh)
                }
            } else if (reglages.signesOvulation) {
                add(Question.Temperature)
                add(Question.Glaire)
            }
            add(Question.Besoins)
            if (deja != null) addAll(repondues(deja))
        }
        return Question.entries.filter { it in choisies }
    }

    private fun finLuteale(etat: EtatCycle.Suivi, date: LocalDate): Boolean {
        if (etat.reglesEnCours) return false
        if (etat.joursDeRetard > 0) return true
        val centre = etat.debut.plusDays(etat.dureeCycle.jours.toLong())
        return etat.phase == Phase.Luteale && !date.isBefore(centre.minusDays(JOURS_FIN_LUTEALE.toLong()))
    }

    /** Questions qui ont une réponse dans [journee]. */
    fun repondues(journee: Journee): Set<Question> = buildSet {
        if (journee.humeur != null) add(Question.Humeur)
        if (journee.emotions.isNotEmpty()) add(Question.Emotions)
        if (journee.energie != null) add(Question.Energie)
        if (journee.sommeil != null) add(Question.Sommeil)
        if (journee.douleurs.isNotEmpty() || journee.intensiteDouleur != null || journee.antidouleur != null) add(Question.Douleur)
        if (journee.flux != null || journee.caillots) add(Question.Flux)
        if (journee.corps.isNotEmpty()) add(Question.Corps)
        if (journee.concentration != null) add(Question.Concentration)
        if (journee.temperature != null) add(Question.Temperature)
        if (journee.glaire != null) add(Question.Glaire)
        if (journee.testLh != null) add(Question.TestLh)
        if (journee.besoins.isNotEmpty()) add(Question.Besoins)
    }
}

/**
 * Envoi volontaire des besoins du jour, et de l'humeur si madame le veut (section 5.4, « Partage »).
 * Rien ne part sans sa touche : le questionnaire n'envoie jamais rien de lui-même (EF-CYC-12).
 * Seuls les besoins et les émotions qui ont un équivalent dans le catalogue partent ; l'humeur de
 * 1 à 5, l'énergie, la douleur, le flux et les signes d'ovulation restent sur son téléphone.
 */
object PartageJour {

    /** Émotions du questionnaire traduites en puces d'humeur du catalogue partagé. */
    val EMOTIONS: Map<Emotion, String> = mapOf(
        Emotion.Joyeuse to "humeur.joie",
        Emotion.Sereine to "humeur.serenite",
        Emotion.Triste to "humeur.tristesse",
        Emotion.Irritable to "humeur.irritable",
        Emotion.Anxieuse to "humeur.stress",
        Emotion.Debordee to "humeur.stress",
    )

    /** L'envoi correspondant, nul s'il n'y a rien à envoyer. */
    fun envoi(journee: Journee, avecHumeur: Boolean, le: Long): fr.agdc.cocooning.core.profil.EnvoiHumeur? {
        val humeur = if (avecHumeur) journee.emotions.mapNotNull { EMOTIONS[it] } else emptyList()
        val puces = fr.agdc.cocooning.core.profil.CatalogueHumeur.connus(humeur + journee.besoins).map { it.code }
        return if (puces.isEmpty()) null else fr.agdc.cocooning.core.profil.EnvoiHumeur(puces = puces, le = le)
    }
}
