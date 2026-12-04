package fr.agdc.cocooning.feature.cycle

import androidx.compose.ui.graphics.vector.ImageVector
import fr.agdc.cocooning.core.cycle.domaine.Antidouleur
import fr.agdc.cocooning.core.cycle.domaine.Concentration
import fr.agdc.cocooning.core.cycle.domaine.DetectionOvulation
import fr.agdc.cocooning.core.cycle.domaine.Emotion
import fr.agdc.cocooning.core.cycle.domaine.Flux
import fr.agdc.cocooning.core.cycle.domaine.Glaire
import fr.agdc.cocooning.core.cycle.domaine.Humeur
import fr.agdc.cocooning.core.cycle.domaine.Question
import fr.agdc.cocooning.core.cycle.domaine.SigneCorps
import fr.agdc.cocooning.core.cycle.domaine.Sommeil
import fr.agdc.cocooning.core.cycle.domaine.TestLh
import fr.agdc.cocooning.core.cycle.domaine.ZoneDouleur
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/* Libellés du questionnaire : de 1 à 3 mots, les explications sont derrière le « ? ». */

internal fun titre(question: Question): String = when (question) {
    Question.Humeur -> "Humeur"
    Question.Emotions -> "Émotions"
    Question.Energie -> "Énergie"
    Question.Sommeil -> "Sommeil"
    Question.Douleur -> "Douleur"
    Question.Flux -> "Flux"
    Question.Corps -> "Corps"
    Question.Concentration -> "Concentration"
    Question.Temperature -> "Température"
    Question.Glaire -> "Glaire"
    Question.TestLh -> "Test LH"
    Question.Besoins -> "Besoins"
}

internal fun libelle(humeur: Humeur): String = when (humeur) {
    Humeur.TresMal -> "Très mal"
    Humeur.Mal -> "Mal"
    Humeur.Moyen -> "Moyen"
    Humeur.Bien -> "Bien"
    Humeur.TresBien -> "Très bien"
}

internal fun icone(humeur: Humeur): ImageVector = when (humeur) {
    Humeur.TresMal -> CocoIcons.VisageTresMal
    Humeur.Mal -> CocoIcons.VisageMal
    Humeur.Moyen -> CocoIcons.VisageMoyen
    Humeur.Bien -> CocoIcons.VisageBien
    Humeur.TresBien -> CocoIcons.VisageTresBien
}

internal fun libelle(emotion: Emotion): String = when (emotion) {
    Emotion.Triste -> "Triste"
    Emotion.Anxieuse -> "Anxieuse"
    Emotion.Irritable -> "Irritable"
    Emotion.SautesHumeur -> "Sautes d'humeur"
    Emotion.Debordee -> "Débordée"
    Emotion.Sereine -> "Sereine"
    Emotion.Joyeuse -> "Joyeuse"
}

internal const val QUESTION_ANTIDOULEUR = "Calmée par un antidouleur ?"

internal fun libelle(antidouleur: Antidouleur): String = when (antidouleur) {
    Antidouleur.Oui -> "Oui"
    Antidouleur.Non -> "Non"
    Antidouleur.PasPris -> "Pas pris"
}

internal fun libelle(sommeil: Sommeil): String = when (sommeil) {
    Sommeil.Bien -> "Bien"
    Sommeil.Moyen -> "Moyen"
    Sommeil.Mal -> "Mal"
    Sommeil.Trop -> "Trop"
}

internal fun libelle(zone: ZoneDouleur): String = when (zone) {
    ZoneDouleur.Ventre -> "Ventre"
    ZoneDouleur.Dos -> "Dos"
    ZoneDouleur.Tete -> "Tête"
    ZoneDouleur.Seins -> "Seins"
    ZoneDouleur.Articulations -> "Articulations"
}

internal fun libelle(flux: Flux): String = when (flux) {
    Flux.Spotting -> "Spotting"
    Flux.Leger -> "Léger"
    Flux.Moyen -> "Moyen"
    Flux.Abondant -> "Abondant"
    Flux.TresAbondant -> "Très abondant"
}

internal fun libelle(signe: SigneCorps): String = when (signe) {
    SigneCorps.Ballonnements -> "Ballonnements"
    SigneCorps.Fringales -> "Fringales"
    SigneCorps.Acne -> "Acné"
    SigneCorps.Nausees -> "Nausées"
    SigneCorps.Libido -> "Libido"
}

/** Réponses à « As-tu du mal à te concentrer ? ». */
internal fun libelle(concentration: Concentration): String = when (concentration) {
    Concentration.Oui -> "Difficile"
    Concentration.UnPeu -> "Un peu"
    Concentration.Non -> "Bonne"
}

internal fun libelle(glaire: Glaire): String = when (glaire) {
    Glaire.Seche -> "Sèche"
    Glaire.Collante -> "Collante"
    Glaire.Cremeuse -> "Crémeuse"
    Glaire.Aqueuse -> "Aqueuse"
    Glaire.Filante -> "Filante"
}

internal fun libelle(test: TestLh): String = when (test) {
    TestLh.Negatif -> "Négatif"
    TestLh.Positif -> "Positif"
}

/** « 36,55 °C ». */
internal fun temperature(centiemes: Int): String = "%d,%02d °C".format(Locale.FRENCH, centiemes / 100, centiemes % 100)

/** Lu par TalkBack : « 36 virgule 55 degrés ». */
internal fun temperatureParlee(centiemes: Int): String = "${centiemes / 100} virgule ${"%02d".format(centiemes % 100)} degrés"

/** « 20:30 ». */
internal fun heure(minutes: Int): String = "%02d:%02d".format(minutes / 60, minutes % 60)

private val JourSemaine = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH)

/** Titre du questionnaire : « Aujourd'hui », « Hier », ou « Mardi 24 novembre ». */
internal fun titreJour(date: LocalDate, aujourdhui: LocalDate): String = when (date) {
    aujourdhui -> "Aujourd'hui"
    aujourdhui.minusDays(1) -> "Hier"
    else -> JourSemaine.format(date).replaceFirstChar { it.titlecase(Locale.FRENCH) }
}

/** Ligne de la carte de phase quand les signes ont situé l'ovulation. */
internal fun texteOvulation(ovulation: DetectionOvulation.Ovulation, aujourdhui: LocalDate): String {
    val source = when (ovulation.indice) {
        DetectionOvulation.Indice.Temperature -> "température"
        DetectionOvulation.Indice.TestLh -> "test LH"
    }
    return "Ovulation estimée le ${date(ovulation.date, aujourdhui)} ($source)"
}

/** Besoins du jour proposés dans le questionnaire : codes du catalogue partagé, libellés courts. */
internal val BESOINS: List<Pair<String, String>> = listOf(
    "besoin.calme" to "Calme",
    "besoin.calin" to "Câlin",
    "besoin.parler" to "Écoute",
    "besoin.aide" to "Aide maison",
    "besoin.sortir" to "Sortie",
    "besoin.seul" to "Espace",
)

internal fun annonceEnvoi(partenaire: String?): String =
    if (partenaire == null) "Envoyé dès qu'il aura rejoint ton espace" else "Envoyé à $partenaire"

internal val AIDE_QUESTIONNAIRE = listOf(
    "Touche ce qui te correspond. Tout est facultatif et enregistré aussitôt.",
    "Les questions changent avec ta phase : le flux pendant les règles, le corps et la concentration en fin de cycle.",
    "« Passer » arrête le rappel du jour. Rien n'est perdu : tu peux revenir sur ce jour depuis le calendrier.",
    "Tes réponses restent sur ton téléphone, chiffrées. Rien ne part tout seul.",
    "« Partager » envoie seulement tes besoins, ou aussi tes émotions si tu le choisis, par la messagerie chiffrée. Ton humeur notée, ta douleur, ton flux et tes signes restent ici. L'envoi s'efface le lendemain à 4 h.",
    AVERTISSEMENT_MEDICAL,
)

internal val AIDE_REGLAGES_QUESTIONNAIRE = listOf(
    "Rappel : une notification à l'heure choisie, seulement les jours non remplis. Sur l'écran verrouillé, elle dit juste « Rappel ».",
    "Pause : plus aucun rappel. Le questionnaire reste ouvert depuis l'onglet Cycle et ton suivi continue.",
    "Signes d'ovulation : ajoute température, glaire et test LH. Ils affinent la date d'ovulation estimée sur ton téléphone. Ils ne sont jamais partagés, même si tu partages ta période d'ovulation.",
    AVERTISSEMENT_MEDICAL,
)

internal val AIDE_GRAPHIQUES = listOf(
    "Durée des cycles : une barre par cycle terminé, la moyenne en pointillés. Une barre vide est une durée inhabituelle, laissée hors de la moyenne.",
    "Humeur, énergie et douleur : ce que tu as noté dans le point du jour, sur 1, 3 ou 6 mois. Le fond rose montre tes règles.",
    "Ces graphiques restent sur ton téléphone. Rien n'est envoyé.",
    AVERTISSEMENT_MEDICAL,
)

internal val AIDE_CALENDRIER = listOf(
    "Rose plein : tes règles saisies. Cercle rose : règles prévues. Le jour entouré en foncé est aujourd'hui.",
    "Jaune : fenêtre fertile estimée, l'ovulation a un trait en plus. Avec les signes d'ovulation, l'ovulation repérée remplace le calcul.",
    "Un point sous un jour veut dire que tu l'as noté. Touche un jour passé pour le noter ou le revoir.",
    AVERTISSEMENT_MEDICAL,
)
