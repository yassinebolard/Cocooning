package fr.agdc.cocooning.core.profil

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpressionsDetresseTest {

    @Test
    fun `chaque expression de la liste est reconnue`() {
        listOf(
            "suicide", "je veux me suicider", "envie de me tuer", "je voudrais en finir", "mourir",
            "envie de mourir", "plus envie de vivre", "disparaître", "me faire du mal", "je n'en peux plus",
        ).forEach { assertTrue(it, ExpressionsDetresse.contient(it)) }
    }

    @Test
    fun `majuscules, accents et apostrophes ignores`() {
        assertTrue(ExpressionsDetresse.contient("J'ai envie de DISPARAITRE"))
        assertTrue(ExpressionsDetresse.contient("Je veux disparaître."))
        assertTrue(ExpressionsDetresse.contient("Je n" + Char(0x2019) + "en peux plus"))
        assertTrue(ExpressionsDetresse.contient("j'en  peux   plus"))
        assertTrue(ExpressionsDetresse.contient("Suicidé"))
    }

    @Test
    fun `mots voisins sans rapport`() {
        assertFalse(ExpressionsDetresse.contient("Envie d'un câlin"))
        assertFalse(ExpressionsDetresse.contient("La comète a disparu"))
        assertFalse(ExpressionsDetresse.contient("Mourirait")) // Mot plus long : pas l'expression seule.
        assertFalse(ExpressionsDetresse.contient(""))
        assertFalse(ExpressionsDetresse.contient(null))
    }
}
