package fr.agdc.cocooning.core.cycle.export

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.agdc.cocooning.core.cycle.domaine.Antidouleur
import fr.agdc.cocooning.core.cycle.domaine.CycleSaisi
import fr.agdc.cocooning.core.cycle.domaine.Flux
import fr.agdc.cocooning.core.cycle.domaine.Glaire
import fr.agdc.cocooning.core.cycle.domaine.Journee
import fr.agdc.cocooning.core.cycle.domaine.SigneCorps
import fr.agdc.cocooning.core.cycle.domaine.ZoneDouleur
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

/** Fichiers d'export (EF-CYC-13) : PDF réel, nettoyage et fournisseur limité à `cacheDir/exports`. */
@RunWith(AndroidJUnit4::class)
class ExportFichiersTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dossier = FichiersExport.dossier(context)
    private val aujourdhui = LocalDate.of(2026, 12, 1)

    @Before
    @After
    fun vider() {
        dossier.deleteRecursively()
    }

    private fun contenu(jours: Int): ContenuExport {
        val debut = aujourdhui.minusDays(jours.toLong() - 1)
        val historique = (0 until jours step 28).mapIndexed { i, j ->
            CycleSaisi(i.toLong() + 1, debut.plusDays(j.toLong()), debut.plusDays(j + 4L))
        }
        val journees = (0 until jours).map { i ->
            val date = debut.plusDays(i.toLong())
            val regles = i % 28 < 5
            Journee(
                date,
                flux = if (regles) Flux.entries[i % 5] else null,
                intensiteDouleur = i % 11,
                antidouleur = if (regles) Antidouleur.Oui else null,
                douleurs = if (i % 3 == 0) setOf(ZoneDouleur.Ventre, ZoneDouleur.Tete) else emptySet(),
                corps = if (i % 4 == 0) setOf(SigneCorps.Ballonnements, SigneCorps.Nausees) else emptySet(),
                temperature = 3640 + i % 40,
                glaire = if (!regles) Glaire.entries[i % 5] else null,
            )
        }
        return ExportCycle.preparer(historique, journees, PeriodeExport.Tout, aujourdhui, aujourdhui.atTime(10, 0), prenom = "Alex")
    }

    @Test
    fun pdfValideEtPagine() {
        val court = FichiersExport.ecrire(dossier, contenu(10), FormatExport.Pdf)
        assertTrue(court.exists())
        assertEquals("%PDF", court.readBytes().copyOfRange(0, 4).toString(Charsets.US_ASCII))
        assertEquals(1, GenerateurPdf.pages(contenu(10)))

        val long = contenu(365)
        val pages = GenerateurPdf.pages(long)
        // Plus de 365 lignes de tableau : plusieurs pages, sans exagération.
        assertTrue("pages : $pages", pages in 8..40)
        val fichier = FichiersExport.ecrire(dossier, long, FormatExport.Pdf)
        val texte = fichier.readBytes().toString(Charsets.ISO_8859_1)
        assertTrue(texte.startsWith("%PDF"))
        assertEquals(pages, Regex("/Type\\s*/Page[^s]").findAll(texte).count())
        // Un nouvel export efface le précédent.
        assertEquals(listOf(fichier.name), dossier.list()!!.toList())
    }

    @Test
    fun csvEcritEnUtf8AvecBom() {
        val fichier = FichiersExport.ecrire(dossier, contenu(40), FormatExport.Csv)
        val octets = fichier.readBytes()
        assertEquals(listOf(0xEF, 0xBB, 0xBF), octets.take(3).map { it.toInt() and 0xFF })
        assertTrue(fichier.name.endsWith(".csv"))
    }

    @Test
    fun nettoyageDesExportsDePlusDUneHeure() {
        dossier.mkdirs()
        val ancien = File(dossier, "ancien.pdf").apply { writeText("x") }
        val recent = File(dossier, "recent.pdf").apply { writeText("x") }
        val maintenant = System.currentTimeMillis()
        ancien.setLastModified(maintenant - FichiersExport.DUREE_DE_VIE_MS - 1000)
        FichiersExport.nettoyer(dossier, maintenant)
        assertFalse(ancien.exists())
        assertTrue(recent.exists())
    }

    @Test
    fun leFournisseurNeSertQueLeDossierDesExports() {
        val fichier = FichiersExport.ecrire(dossier, contenu(10), FormatExport.Pdf)
        val uri = FichiersExport.uri(context, fichier)
        assertEquals("content", uri.scheme)
        assertEquals("${context.packageName}.export", uri.authority)
        context.contentResolver.openInputStream(uri)!!.use { assertEquals('%'.code, it.read()) }

        val ailleurs = listOf(
            File(context.cacheDir, "autre.txt"),
            File(context.cacheDir, "capture/photo.jpg"),
            File(context.filesDir, "secret.txt"),
            File(context.getDatabasePath("cocooning_cycle.db").path),
            File(dossier, "../autre.txt"),
        )
        ailleurs.forEach { f ->
            f.parentFile?.mkdirs()
            f.writeText("x")
            try {
                FichiersExport.uri(context, f)
                fail("${f.path} ne doit pas être servi")
            } catch (e: IllegalArgumentException) {
                // Attendu : hors de cacheDir/exports.
            } finally {
                f.delete()
            }
        }
        // Une adresse forgée vers un autre dossier ne s'ouvre pas.
        val forgee = Uri.parse("content://${context.packageName}.export/exports/../../files/secret.txt")
        try {
            context.contentResolver.openInputStream(forgee)?.close()
            fail("adresse forgée ouverte")
        } catch (e: Exception) {
            // Attendu.
        }
    }

    @Test
    fun lePartageAccordeSeulementLaLecture() {
        val fichier = FichiersExport.ecrire(dossier, contenu(10), FormatExport.Pdf)
        val choix = FichiersExport.intentionPartage(context, fichier, FormatExport.Pdf)
        assertEquals(Intent.ACTION_CHOOSER, choix.action)
        @Suppress("DEPRECATION")
        val envoi = choix.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals(Intent.ACTION_SEND, envoi.action)
        assertEquals("application/pdf", envoi.type)
        assertTrue(envoi.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertEquals(0, envoi.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
    }
}
