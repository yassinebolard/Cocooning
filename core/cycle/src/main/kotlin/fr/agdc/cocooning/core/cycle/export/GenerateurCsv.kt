package fr.agdc.cocooning.core.cycle.export

import fr.agdc.cocooning.core.cycle.export.ExportCycle.date
import fr.agdc.cocooning.core.cycle.export.ExportCycle.libelle
import fr.agdc.cocooning.core.cycle.export.ExportCycle.nombre

/**
 * Export CSV pour un tableur (EF-CYC-13) : UTF-8 avec BOM et point-virgule, pour qu'Excel en
 * français l'ouvre directement ; dates jj/mm/aaaa ; fins de ligne CRLF.
 *
 * Un seul fichier en trois blocs séparés par une ligne vide : en-tête, cycles, jours notés.
 */
object GenerateurCsv {

    /** Marque d'ordre des octets (U+FEFF), écrite en tête pour qu'Excel reconnaisse l'UTF-8. */
    val BOM: String = Char(0xFEFF).toString()
    private const val SEPARATEUR = ';'
    private const val FIN = "\r\n"

    fun generer(contenu: ContenuExport): String = buildString {
        append(BOM)
        ligne(ExportCycle.TITRE)
        if (contenu.prenom.isNotEmpty()) ligne("Prénom", contenu.prenom)
        ligne("Période", "${date(contenu.du)} au ${date(contenu.au)}")
        ligne("Généré le", ExportCycle.generation(contenu.genereLe))
        append(FIN)

        val r = contenu.resume
        ligne("Résumé")
        ligne("Nombre de cycles", r.cycles.toString())
        ligne("Cycles complets", r.cyclesComplets.toString())
        ligne("Durée moyenne du cycle (jours)", r.dureeMoyenne?.let(::nombre).orEmpty())
        ligne("Cycle le plus court (jours)", r.plusCourt?.toString().orEmpty())
        ligne("Cycle le plus long (jours)", r.plusLong?.toString().orEmpty())
        ligne("Durée moyenne des règles (jours)", r.dureeMoyenneRegles?.let(::nombre).orEmpty())
        append(FIN)

        ligne("Cycles")
        ligne("Début des règles", "Durée des règles (jours)", "Durée du cycle (jours)")
        contenu.cycles.forEach { c ->
            ligne(date(c.debut), c.dureeRegles?.toString().orEmpty(), c.dureeCycle?.toString() ?: "en cours")
        }
        append(FIN)

        ligne("Jours notés")
        val antidouleur = contenu.avecAntidouleur
        val ovulation = contenu.avecSignesOvulation
        ligne(
            *buildList {
                addAll(listOf("Date", "Jour du cycle", "Flux", "Douleur (0 à 10)", "Symptômes"))
                if (antidouleur) add("Antidouleur")
                if (ovulation) addAll(listOf("Température", "Glaire", "Test LH"))
                if (contenu.avecHumeur) add("Humeur")
            }.toTypedArray(),
        )
        contenu.jours.forEach { j ->
            ligne(
                *buildList {
                    add(date(j.date))
                    add(j.jourCycle?.let { "J$it" }.orEmpty())
                    add(ExportCycle.flux(j))
                    add(j.douleur?.toString().orEmpty())
                    add(j.symptomes.joinToString(", "))
                    if (antidouleur) add(j.antidouleur?.let(::libelle).orEmpty())
                    if (ovulation) {
                        add(j.temperature?.let(ExportCycle::temperature).orEmpty())
                        add(j.glaire?.let(::libelle).orEmpty())
                        add(j.testLh?.let(::libelle).orEmpty())
                    }
                    if (contenu.avecHumeur) add(j.humeur?.let(::libelle).orEmpty())
                }.toTypedArray(),
            )
        }
        append(FIN)
        ligne(ExportCycle.PIED_DE_PAGE)
    }

    private fun StringBuilder.ligne(vararg champs: String) {
        champs.joinTo(this, SEPARATEUR.toString()) { echapper(it) }
        append(FIN)
    }

    /**
     * Met entre guillemets un champ qui contient le séparateur, un guillemet ou un retour à la
     * ligne, en doublant ses guillemets. Un champ qui commence par = + - ou @ est précédé d'une
     * apostrophe, pour qu'un tableur ne le prenne pas pour une formule.
     */
    fun echapper(champ: String): String {
        val sur = if (champ.isNotEmpty() && champ[0] in "=+-@") "'$champ" else champ
        val aProteger = sur.any { it == SEPARATEUR || it == '"' || it == '\n' || it == '\r' }
        return if (aProteger) "\"" + sur.replace("\"", "\"\"") + "\"" else sur
    }
}
