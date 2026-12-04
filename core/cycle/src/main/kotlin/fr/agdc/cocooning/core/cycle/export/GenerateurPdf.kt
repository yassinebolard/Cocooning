package fr.agdc.cocooning.core.cycle.export

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.graphics.withTranslation
import fr.agdc.cocooning.core.cycle.export.ExportCycle.date
import fr.agdc.cocooning.core.cycle.export.ExportCycle.libelle
import fr.agdc.cocooning.core.cycle.export.ExportCycle.nombre
import java.io.OutputStream

/**
 * Export PDF pour un rendez-vous médical (EF-CYC-13), dessiné avec l'API d'Android
 * ([PdfDocument]) : aucune bibliothèque tierce, rien ne quitte le téléphone.
 *
 * Page A4, texte noir sur blanc, tableaux qui continuent sur les pages suivantes avec leur ligne
 * de titres répétée, pied de page sur chaque page.
 */
object GenerateurPdf {

    /** A4 en points (1/72 de pouce). */
    const val LARGEUR = 595
    const val HAUTEUR = 842

    fun generer(contenu: ContenuExport, sortie: OutputStream) {
        val total = Mise(contenu, null, 0).executer()
        val document = PdfDocument()
        try {
            Mise(contenu, document, total).executer()
            document.writeTo(sortie)
        } finally {
            document.close()
        }
    }

    /** Nombre de pages qu'aura le document. */
    fun pages(contenu: ContenuExport): Int = Mise(contenu, null, 0).executer()
}

/**
 * Mise en page. Sans [document], elle ne fait que mesurer : c'est le premier passage, qui donne
 * le nombre total de pages pour « Page 2 / 5 ».
 */
private class Mise(private val c: ContenuExport, private val document: PdfDocument?, private val total: Int) {

    private val marge = 40f
    private val largeurUtile = GenerateurPdf.LARGEUR - 2 * marge
    private val bas = GenerateurPdf.HAUTEUR - marge - 22f
    private val espaceCellule = 4f

    private val normal = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    private val gras = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    private val encre = Color.rgb(0x22, 0x1F, 0x2B)
    private val gris = Color.rgb(0x5E, 0x59, 0x6B)
    private val lavande = Color.rgb(0x4B, 0x3F, 0x72)

    private fun peinture(taille: Float, police: Typeface = normal, couleur: Int = encre) =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = taille
            typeface = police
            color = couleur
        }

    private val titre = peinture(20f, gras, lavande)
    private val section = peinture(13f, gras, lavande)
    private val corps = peinture(10f)
    private val discret = peinture(9f, couleur = gris)
    private val cellule = peinture(8.5f)
    private val enTeteCellule = peinture(8.5f, gras)
    private val pied = peinture(7.5f, couleur = gris)
    private val trait = Paint().apply {
        color = Color.rgb(0xD5, 0xD0, 0xDE)
        strokeWidth = 0.6f
    }
    private val fondEnTete = Paint().apply { color = Color.rgb(0xF0, 0xEC, 0xF7) }

    private var numero = 0
    private var page: PdfDocument.Page? = null
    private val toile: Canvas? get() = page?.canvas
    private var y = 0f

    fun executer(): Int {
        nouvellePage()
        enTete()
        resume()
        if (c.vide) {
            paragraphe("Aucune donnée notée sur cette période.", corps)
        } else {
            tableauCycles()
            tableauJours()
        }
        terminerPage()
        return numero
    }

    private fun nouvellePage() {
        terminerPage()
        numero++
        page = document?.startPage(PdfDocument.PageInfo.Builder(GenerateurPdf.LARGEUR, GenerateurPdf.HAUTEUR, numero).create())
        y = marge
    }

    private fun terminerPage() {
        val p = page ?: return
        val base = GenerateurPdf.HAUTEUR - marge + 6f
        p.canvas.drawLine(marge, base - 12f, marge + largeurUtile, base - 12f, trait)
        p.canvas.drawText(ExportCycle.PIED_DE_PAGE, marge, base, pied)
        val numeros = "Page $numero / $total"
        p.canvas.drawText(numeros, marge + largeurUtile - pied.measureText(numeros), base, pied)
        document?.finishPage(p)
        page = null
    }

    private fun mise(texte: String, p: TextPaint, largeur: Float): StaticLayout =
        StaticLayout.Builder.obtain(texte, 0, texte.length, p, largeur.toInt().coerceAtLeast(1))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false)
            .build()

    private fun dessiner(l: StaticLayout, x: Float, haut: Float) {
        toile?.withTranslation(x, haut) { l.draw(this) }
    }

    private fun paragraphe(texte: String, p: TextPaint, apres: Float = 4f) {
        val l = mise(texte, p, largeurUtile)
        if (y + l.height > bas) nouvellePage()
        dessiner(l, marge, y)
        y += l.height + apres
    }

    private fun enTete() {
        paragraphe(ExportCycle.TITRE, titre, 8f)
        if (c.prenom.isNotEmpty()) paragraphe("Prénom : ${c.prenom}", corps)
        paragraphe("Période : du ${date(c.du)} au ${date(c.au)}", corps)
        paragraphe("Généré le ${ExportCycle.generation(c.genereLe)}", discret, 14f)
    }

    private fun titreSection(texte: String, suite: Float) {
        val l = mise(texte, section, largeurUtile)
        // Le titre ne reste jamais seul en bas de page.
        if (y + l.height + suite > bas) nouvellePage()
        dessiner(l, marge, y)
        y += l.height + 6f
    }

    private fun resume() {
        val r = c.resume
        val lignes = listOf(
            "Nombre de cycles" to "${r.cycles} (${r.cyclesComplets} complets)",
            "Durée moyenne du cycle" to (r.dureeMoyenne?.let { "${nombre(it)} jours" } ?: "non calculable"),
            "Cycle le plus court" to (r.plusCourt?.let { "$it jours" } ?: "non calculable"),
            "Cycle le plus long" to (r.plusLong?.let { "$it jours" } ?: "non calculable"),
            "Durée moyenne des règles" to (r.dureeMoyenneRegles?.let { "${nombre(it)} jours" } ?: "non notée"),
        )
        titreSection("Résumé", 5 * 16f)
        lignes.forEach { (cle, valeur) ->
            val gauche = mise(cle, corps, largeurUtile * 0.45f)
            val droite = mise(valeur, peinture(10f, gras), largeurUtile * 0.55f)
            val h = maxOf(gauche.height, droite.height).toFloat()
            if (y + h > bas) nouvellePage()
            dessiner(gauche, marge, y)
            dessiner(droite, marge + largeurUtile * 0.45f, y)
            y += h + 4f
        }
        paragraphe(
            "Les moyennes ne comptent que les cycles terminés d'une durée de 15 à 60 jours.",
            discret,
            14f,
        )
    }

    private fun tableauCycles() {
        if (c.cycles.isEmpty()) return
        tableau(
            nom = "Cycles",
            colonnes = listOf("Début des règles" to 1f, "Durée des règles" to 1f, "Durée du cycle" to 1f),
            lignes = c.cycles.map { l ->
                listOf(
                    date(l.debut),
                    l.dureeRegles?.let { "$it jours" } ?: "fin non notée",
                    l.dureeCycle?.let { "$it jours" } ?: "en cours",
                )
            },
        )
    }

    private fun tableauJours() {
        if (c.jours.isEmpty()) return
        val colonnes = buildList {
            add("Date" to 60f)
            add("Jour" to 30f)
            add("Flux" to 66f)
            add("Douleur (0 à 10)" to 56f)
            add("Symptômes notés" to 0f)
            if (c.avecAntidouleur) add("Antidouleur" to 56f)
            if (c.avecSignesOvulation) add("Signes d'ovulation" to 96f)
            if (c.avecHumeur) add("Humeur" to 48f)
        }
        // La colonne des symptômes prend la place qui reste.
        val fixes = colonnes.sumOf { it.second.toDouble() }.toFloat()
        val largeurs = colonnes.map { (t, l) -> t to if (l == 0f) largeurUtile - fixes else l }
        tableau(
            nom = "Jours notés",
            colonnes = largeurs,
            proportions = false,
            lignes = c.jours.map { j ->
                buildList {
                    add(date(j.date))
                    add(j.jourCycle?.let { "J$it" }.orEmpty())
                    add(ExportCycle.flux(j))
                    add(j.douleur?.toString().orEmpty())
                    add(j.symptomes.joinToString(", "))
                    if (c.avecAntidouleur) add(j.antidouleur?.let(::libelle).orEmpty())
                    if (c.avecSignesOvulation) add(ExportCycle.ovulation(j))
                    if (c.avecHumeur) add(j.humeur?.let(::libelle).orEmpty())
                }
            },
        )
    }

    /**
     * Tableau qui continue sur la page suivante quand il ne tient plus, en répétant ses titres.
     *
     * @param colonnes titre et largeur de chaque colonne : en points, ou en parts de la largeur
     *   utile quand [proportions] est vrai.
     */
    private fun tableau(
        nom: String,
        colonnes: List<Pair<String, Float>>,
        lignes: List<List<String>>,
        proportions: Boolean = true,
    ) {
        val somme = colonnes.sumOf { it.second.toDouble() }.toFloat()
        val largeurs = colonnes.map { if (proportions) it.second / somme * largeurUtile else it.second }

        fun cellules(textes: List<String>, p: TextPaint) =
            textes.mapIndexed { i, t -> mise(t, p, largeurs[i] - 2 * espaceCellule) }

        fun hauteur(ls: List<StaticLayout>) = ls.maxOf { it.height } + 2 * espaceCellule

        val titres = cellules(colonnes.map { it.first }, enTeteCellule)
        val hTitres = hauteur(titres)

        fun ligneDeTitres() {
            toile?.drawRect(marge, y, marge + largeurUtile, y + hTitres, fondEnTete)
            dessinerLigne(titres, largeurs)
            y += hTitres
        }

        val premiere = lignes.firstOrNull()?.let { hauteur(cellules(it, cellule)) } ?: 0f
        y += 6f
        titreSection(nom, hTitres + premiere)
        ligneDeTitres()
        lignes.forEach { textes ->
            val ls = cellules(textes, cellule)
            val h = hauteur(ls)
            if (y + h > bas) {
                nouvellePage()
                ligneDeTitres()
            }
            dessinerLigne(ls, largeurs)
            y += h
            toile?.drawLine(marge, y, marge + largeurUtile, y, trait)
        }
        y += 10f
    }

    private fun dessinerLigne(cellules: List<StaticLayout>, largeurs: List<Float>) {
        var x = marge
        cellules.forEachIndexed { i, l ->
            dessiner(l, x + espaceCellule, y + espaceCellule)
            x += largeurs[i]
        }
    }
}
