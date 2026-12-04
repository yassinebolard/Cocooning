package fr.agdc.cocooning.feature.donnees

import fr.agdc.cocooning.protocole.api.AppareilDonnees
import fr.agdc.cocooning.protocole.api.DonneesServeur
import fr.agdc.cocooning.protocole.api.TypeReveil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class TextesDonneesTest {

    @Test
    fun `les tailles se lisent en francais`() {
        assertEquals("850 o", TextesDonnees.taille(850))
        assertEquals("2 Ko", TextesDonnees.taille(2048))
        assertEquals("3,2 Mo", TextesDonnees.taille(3_355_443))
        assertEquals("12 Mo", TextesDonnees.taille(12_582_912))
        assertEquals("1 Go", TextesDonnees.taille(1_073_741_824))
    }

    @Test
    fun `le mot d'effacement ignore casse et espaces, rien d'autre`() {
        assertTrue(TextesEffacement.motCorrect("EFFACER"))
        assertTrue(TextesEffacement.motCorrect(" effacer "))
        assertFalse(TextesEffacement.motCorrect("effacé"))
        assertFalse(TextesEffacement.motCorrect("EFFACE"))
        assertFalse(TextesEffacement.motCorrect(""))
    }

    @Test
    fun `le bouton ne s'allume qu'avec le mot, et le code s'il est demande`() {
        val base = EffacementUi(Effacement.Compte)
        assertFalse(base.possible)
        assertTrue(base.copy(mot = "effacer").possible)
        assertFalse(base.copy(mot = "effacer", codeExige = true).possible)
        assertFalse(base.copy(mot = "effacer", codeExige = true, code = "123").possible)
        assertTrue(base.copy(mot = "effacer", codeExige = true, code = "1234").possible)
        assertFalse(base.copy(mot = "effacer", enCours = true).possible)
    }

    @Test
    fun `la carte du serveur ne montre jamais le jeton de notification`() {
        val donnees = DonneesServeur(
            membre = "m",
            inscritLe = 0,
            membresEspace = 2,
            appareils = listOf(
                AppareilDonnees(1, 0, actif = false, reveil = TypeReveil.Aucun),
                AppareilDonnees(2, 0, actif = true, reveil = TypeReveil.Ntfy),
            ),
            messagesEnAttente = 1,
        )
        val lignes = TextesDonnees.lignesServeur(donnees, ZoneOffset.UTC).toMap()
        assertEquals("1 janv. 1970", lignes["Compte créé"])
        assertEquals("1", lignes["Téléphones"])
        assertEquals("ntfy", lignes["Réveil"])
        assertEquals("Aucune", lignes["Sauvegarde"])
        assertEquals("1 message", lignes["En attente"])
        assertEquals("Aucun", lignes["Médias envoyés"])
    }

    @Test
    fun `rien ne reste chez l'autre pour le cycle`() {
        assertNull(TextesEffacement.resteChez(Effacement.Cycle, "Yassine"))
        assertEquals("Reste chez Alex", TextesEffacement.resteChez(Effacement.Compte, "Alex"))
        assertNull(TextesEffacement.resteChez(Effacement.Compte, null))
    }
}
