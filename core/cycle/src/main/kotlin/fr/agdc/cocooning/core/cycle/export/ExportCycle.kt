package fr.agdc.cocooning.core.cycle.export

import fr.agdc.cocooning.core.cycle.domaine.Antidouleur
import fr.agdc.cocooning.core.cycle.domaine.CalculateurCycle
import fr.agdc.cocooning.core.cycle.domaine.Concentration
import fr.agdc.cocooning.core.cycle.domaine.CycleSaisi
import fr.agdc.cocooning.core.cycle.domaine.Flux
import fr.agdc.cocooning.core.cycle.domaine.Glaire
import fr.agdc.cocooning.core.cycle.domaine.Humeur
import fr.agdc.cocooning.core.cycle.domaine.Journee
import fr.agdc.cocooning.core.cycle.domaine.SigneCorps
import fr.agdc.cocooning.core.cycle.domaine.TestLh
import fr.agdc.cocooning.core.cycle.domaine.ZoneDouleur
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/*
 * Export du suivi pour un rendez-vous médical (EF-CYC-13).
 *
 * Le fichier est préparé sur le téléphone de madame et ne part que si elle le partage elle-même.
 * Il ne contient que des faits notés, sans interprétation ni diagnostic. En sont exclus : les
 * besoins du jour, les émotions, l'humeur (sauf si madame le demande), l'énergie, le sommeil,
 * la libido, et tout ce qui a été partagé avec monsieur.
 */

/** Période couverte par l'export. */
enum class PeriodeExport(val mois: Long?) { TroisMois(3), SixMois(6), DouzeMois(12), Tout(null) }

/** Format du fichier. */
enum class FormatExport(val extension: String, val typeMime: String) {
    Pdf("pdf", "application/pdf"),
    Csv("csv", "text/csv"),
}

/**
 * Chiffres clés de la période.
 *
 * @param cycles cycles commencés dans la période, le cycle en cours compris.
 * @param cyclesComplets cycles dont le suivant a commencé : seuls ceux d'une durée plausible
 *   ([CalculateurCycle.CYCLE_PLAUSIBLE]) entrent dans la moyenne, le minimum et le maximum.
 */
data class ResumeExport(
    val cycles: Int,
    val cyclesComplets: Int,
    val dureeMoyenne: Double?,
    val plusCourt: Int?,
    val plusLong: Int?,
    val dureeMoyenneRegles: Double?,
)

/**
 * Un cycle de la période.
 *
 * @param dureeRegles du début à la fin saisie, incluses ; nulle si la fin n'a pas été notée.
 * @param dureeCycle jusqu'au début du cycle suivant ; nulle pour le cycle en cours.
 */
data class LigneCycle(val debut: LocalDate, val dureeRegles: Int?, val dureeCycle: Int?)

/**
 * Un jour noté, réduit à ce qui peut servir à un médecin.
 *
 * @param jourCycle J1 = premier jour des règles ; nul avant le premier cycle saisi.
 * @param symptomes zones de douleur, signes du corps (sans la libido) et concentration.
 * @param humeur seulement quand madame a choisi de l'inclure.
 */
data class LigneJour(
    val date: LocalDate,
    val jourCycle: Int?,
    val flux: Flux?,
    val caillots: Boolean,
    val douleur: Int?,
    val symptomes: List<String>,
    val antidouleur: Antidouleur?,
    val temperature: Int?,
    val glaire: Glaire?,
    val testLh: TestLh?,
    val humeur: Humeur?,
)

/**
 * Tout ce que contient un export, déjà filtré.
 *
 * @param prenom facultatif, vide par défaut : aucun nom n'est imposé.
 */
data class ContenuExport(
    val du: LocalDate,
    val au: LocalDate,
    val genereLe: LocalDateTime,
    val prenom: String,
    val avecHumeur: Boolean,
    val resume: ResumeExport,
    val cycles: List<LigneCycle>,
    val jours: List<LigneJour>,
) {
    val vide: Boolean get() = cycles.isEmpty() && jours.isEmpty()
    val avecSignesOvulation: Boolean get() = jours.any { it.temperature != null || it.glaire != null || it.testLh != null }
    val avecAntidouleur: Boolean get() = jours.any { it.antidouleur != null }
}

object ExportCycle {

    const val TITRE = "Suivi du cycle"
    const val PIED_DE_PAGE = "Données notées par l'utilisatrice dans Cocooning."

    /** Début de la période : le lendemain du même jour [PeriodeExport.mois] mois plus tôt, ou la première donnée. */
    fun debutPeriode(
        periode: PeriodeExport,
        historique: List<CycleSaisi>,
        journees: List<Journee>,
        aujourdhui: LocalDate,
    ): LocalDate = periode.mois?.let { aujourdhui.minusMonths(it).plusDays(1) }
        ?: listOfNotNull(historique.minOfOrNull { it.debut }, journees.minOfOrNull { it.date }).minOrNull()
        ?: aujourdhui

    fun preparer(
        historique: List<CycleSaisi>,
        journees: List<Journee>,
        periode: PeriodeExport,
        aujourdhui: LocalDate,
        genereLe: LocalDateTime,
        avecHumeur: Boolean = false,
        prenom: String = "",
    ): ContenuExport {
        val du = debutPeriode(periode, historique, journees, aujourdhui)
        val tous = historique.filter { !it.debut.isAfter(aujourdhui) }.sortedBy { it.debut }

        val lignesCycles = tous.mapIndexedNotNull { i, cycle ->
            if (cycle.debut.isBefore(du)) return@mapIndexedNotNull null
            LigneCycle(
                debut = cycle.debut,
                dureeRegles = cycle.finRegles?.let { CalculateurCycle.joursEntreInclus(cycle.debut, it) },
                dureeCycle = tous.getOrNull(i + 1)?.let { CalculateurCycle.joursEntre(cycle.debut, it.debut) },
            )
        }

        val lignesJours = journees
            .filter { !it.date.isBefore(du) && !it.date.isAfter(aujourdhui) }
            .sortedBy { it.date }
            .mapNotNull { ligne(it, tous, avecHumeur) }

        return ContenuExport(
            du = du,
            au = aujourdhui,
            genereLe = genereLe,
            prenom = prenom.trim(),
            avecHumeur = avecHumeur,
            resume = resumer(lignesCycles),
            cycles = lignesCycles,
            jours = lignesJours,
        )
    }

    /** Résumé chiffré : les cycles en cours ou de durée improbable ne comptent pas dans les durées. */
    fun resumer(cycles: List<LigneCycle>): ResumeExport {
        val complets = cycles.mapNotNull { it.dureeCycle }
        val retenus = complets.filter { it in CalculateurCycle.CYCLE_PLAUSIBLE }
        val regles = cycles.mapNotNull { it.dureeRegles }.filter { it in CalculateurCycle.REGLES_PLAUSIBLES }
        return ResumeExport(
            cycles = cycles.size,
            cyclesComplets = complets.size,
            dureeMoyenne = retenus.takeIf { it.isNotEmpty() }?.average()?.let(::dixieme),
            plusCourt = retenus.minOrNull(),
            plusLong = retenus.maxOrNull(),
            dureeMoyenneRegles = regles.takeIf { it.isNotEmpty() }?.average()?.let(::dixieme),
        )
    }

    /** La ligne d'un jour, nulle s'il n'y a rien d'utile à un médecin ce jour-là. */
    private fun ligne(j: Journee, cycles: List<CycleSaisi>, avecHumeur: Boolean): LigneJour? {
        val symptomes = buildList {
            ZoneDouleur.entries.filter { it in j.douleurs }.forEach { add(libelle(it)) }
            SigneCorps.entries.filter { it in j.corps && it != SigneCorps.Libido }.forEach { add(libelle(it)) }
            when (j.concentration) {
                Concentration.Oui -> add("Mal à se concentrer")
                Concentration.UnPeu -> add("Un peu de mal à se concentrer")
                Concentration.Non, null -> Unit
            }
        }
        val humeur = j.humeur.takeIf { avecHumeur }
        val utile = j.flux != null || j.caillots || j.intensiteDouleur != null || symptomes.isNotEmpty() ||
            j.antidouleur != null || j.aSignesOvulation || humeur != null
        if (!utile) return null
        val cycle = cycles.lastOrNull { !it.debut.isAfter(j.date) }
        return LigneJour(
            date = j.date,
            jourCycle = cycle?.let { CalculateurCycle.joursEntre(it.debut, j.date) + 1 },
            flux = j.flux,
            caillots = j.caillots,
            douleur = j.intensiteDouleur,
            symptomes = symptomes,
            antidouleur = j.antidouleur,
            temperature = j.temperature,
            glaire = j.glaire,
            testLh = j.testLh,
            humeur = humeur,
        )
    }

    private fun dixieme(v: Double): Double = (v * 10).roundToInt() / 10.0

    // Libellés communs au PDF et au CSV.

    val DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    private val HEURE = DateTimeFormatter.ofPattern("HH:mm")

    fun date(d: LocalDate): String = DATE.format(d)

    fun generation(d: LocalDateTime): String = "${DATE.format(d)} à ${HEURE.format(d)}"

    fun nombre(v: Double): String = if (v % 1.0 == 0.0) v.toInt().toString() else v.toString().replace('.', ',')

    fun temperature(centiemes: Int): String = "%d,%02d °C".format(centiemes / 100, centiemes % 100)

    fun libelle(f: Flux): String = when (f) {
        Flux.Spotting -> "Spotting"
        Flux.Leger -> "Léger"
        Flux.Moyen -> "Moyen"
        Flux.Abondant -> "Abondant"
        Flux.TresAbondant -> "Très abondant"
    }

    fun flux(l: LigneJour): String = listOfNotNull(l.flux?.let(::libelle), "caillots".takeIf { l.caillots })
        .joinToString(", ")
        .replaceFirstChar { it.uppercase() }

    fun libelle(z: ZoneDouleur): String = when (z) {
        ZoneDouleur.Ventre -> "Douleur au ventre"
        ZoneDouleur.Dos -> "Douleur au dos"
        ZoneDouleur.Tete -> "Maux de tête"
        ZoneDouleur.Seins -> "Seins douloureux"
        ZoneDouleur.Articulations -> "Douleurs articulaires"
    }

    fun libelle(s: SigneCorps): String = when (s) {
        SigneCorps.Ballonnements -> "Ballonnements"
        SigneCorps.Fringales -> "Fringales"
        SigneCorps.Acne -> "Acné"
        SigneCorps.Nausees -> "Nausées"
        SigneCorps.Libido -> "Libido"
    }

    fun libelle(a: Antidouleur): String = when (a) {
        Antidouleur.Oui -> "Calmée"
        Antidouleur.Non -> "Pas calmée"
        Antidouleur.PasPris -> "Non pris"
    }

    fun libelle(g: Glaire): String = when (g) {
        Glaire.Seche -> "Sèche"
        Glaire.Collante -> "Collante"
        Glaire.Cremeuse -> "Crémeuse"
        Glaire.Aqueuse -> "Aqueuse"
        Glaire.Filante -> "Filante"
    }

    fun libelle(t: TestLh): String = when (t) {
        TestLh.Negatif -> "Négatif"
        TestLh.Positif -> "Positif"
    }

    fun libelle(h: Humeur): String = when (h) {
        Humeur.TresMal -> "Très mal"
        Humeur.Mal -> "Mal"
        Humeur.Moyen -> "Moyen"
        Humeur.Bien -> "Bien"
        Humeur.TresBien -> "Très bien"
    }

    /** Signes d'ovulation notés, en une cellule. */
    fun ovulation(l: LigneJour): String = listOfNotNull(
        l.temperature?.let(::temperature),
        l.glaire?.let { "glaire ${libelle(it).lowercase()}" },
        l.testLh?.let { "test LH ${libelle(it).lowercase()}" },
    ).joinToString(", ")

    /** Nom du fichier, sans prénom ni donnée. */
    fun nomFichier(format: FormatExport, le: LocalDate): String = "suivi-cycle-$le.${format.extension}"
}
