package fr.agdc.cocooning.core.messagerie.donnees

import fr.agdc.cocooning.core.messagerie.domaine.IdConversation
import fr.agdc.cocooning.core.messagerie.domaine.IdMembre
import fr.agdc.cocooning.core.messagerie.domaine.IdMessage
import fr.agdc.cocooning.protocole.contenu.ContenuClair
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

/** Couleur et photo de profil dans le message de profil (EF-CPT-05). */
class ProfilFormatTest {
    private val alex = IdMembre("alex")
    private val le = Instant.parse("2026-12-01T08:00:00Z")
    private val jpeg = byteArrayOf(-1, -40, -1, -32) + ByteArray(40_000) { it.toByte() }

    private fun aller(couleur: String?, photo: ByteArray?) = FormatMessages.lire(
        FormatMessages.profil(IdMessage("p1"), IdConversation("couple"), "Alex", ContenuClair.Sexe.Femme, le, couleur, photo),
        alex,
    ) as EvenementRecu.Profil

    @Test
    fun `couleur et photo arrivent telles quelles`() {
        val recu = aller("rose", jpeg)
        assertEquals("Alex", recu.prenom)
        assertEquals("rose", recu.couleur)
        assertArrayEquals(jpeg, recu.photo)
    }

    @Test
    fun `un profil sans photo reste valable`() {
        val recu = aller(null, null)
        assertNull(recu.couleur)
        assertNull(recu.photo)
    }

    @Test
    fun `ce qui n'est pas un JPEG est ignore`() {
        assertNull(aller("rose", byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 1)).photo)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `une photo trop lourde n'est pas envoyee`() {
        aller(null, byteArrayOf(-1, -40, -1) + ByteArray(FormatMessages.PHOTO_MAX))
    }
}
