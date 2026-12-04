package fr.agdc.cocooning.feature.messages

import fr.agdc.cocooning.core.messagerie.domaine.IdMembre
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** La photo de l'en-tête de la conversation est celle du partenaire, jamais la mienne. */
class ApparencePartenaireTest {

    private val moi = ApparenceMembre(prenom = "Yassine", couleur = 0xFF2F6CA8)
    private val elle = ApparenceMembre(prenom = "Alex", couleur = 0xFF6B4FBB)

    @Test
    fun lePartenaireEstLeMembreQuiNEstPasMoi() {
        assertEquals(elle, apparencePartenaire(mapOf("a" to moi, "b" to elle), IdMembre("a")))
        assertEquals(elle, apparencePartenaire(mapOf("b" to elle, "a" to moi), IdMembre("a")))
    }

    @Test
    fun rienTantQueLeProfilOuMonIdentifiantManque() {
        assertNull(apparencePartenaire(mapOf("a" to moi), IdMembre("a")))
        assertNull(apparencePartenaire(mapOf("a" to moi, "b" to elle), null))
        assertNull(apparencePartenaire(emptyMap(), IdMembre("a")))
    }
}
