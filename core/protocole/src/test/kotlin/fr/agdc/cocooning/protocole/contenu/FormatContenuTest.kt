package fr.agdc.cocooning.protocole.contenu

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToByteArray
import kotlinx.serialization.protobuf.ProtoBuf
import kotlinx.serialization.protobuf.ProtoNumber
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalSerializationApi::class)
class FormatContenuTest {

    private fun base() = ContenuClair(id = "m1", conversation = "couple", creeLe = 1_795_000_000_123)

    @Test
    fun `aller-retour de chaque type`() {
        val contenus = listOf(
            base().copy(texte = ContenuClair.Texte("Bonsoir ❤️\nÀ tout à l'heure"), reponseA = "m0"),
            base().copy(reaction = ContenuClair.Reaction("m0", "😂")),
            base().copy(reaction = ContenuClair.Reaction("m0", null)),
            base().copy(suppression = ContenuClair.Suppression("m0")),
            base().copy(modification = ContenuClair.Modification("m0", "Nouveau texte ✨")),
            base().copy(accuse = ContenuClair.Accuse(ContenuClair.TypeAccuse.Lu, listOf("a", "b"))),
            base().copy(accuse = ContenuClair.Accuse(ContenuClair.TypeAccuse.Recu, listOf("a"))),
            base().copy(ecriture = ContenuClair.Ecriture(enCours = true)),
            base().copy(profil = ContenuClair.Profil("Alex", ContenuClair.Sexe.Femme)),
            base().copy(profil = ContenuClair.Profil("Yassine", ContenuClair.Sexe.Homme)),
            base().copy(humeur = ContenuClair.Humeur(listOf("calme", "fatigue"), "Longue journée")),
            base().copy(humeur = ContenuClair.Humeur(efface = true)),
            base().copy(resumeCycle = ContenuClair.ResumeCycle(phase = ContenuClair.PhaseCycle.Menstruelle, conseil = true)),
            base().copy(resumeCycle = ContenuClair.ResumeCycle(reglesDu = 20_800, reglesAu = 20_803)),
            base().copy(resumeCycle = ContenuClair.ResumeCycle(phase = ContenuClair.PhaseCycle.Luteale, reglesImminentes = true)),
            base().copy(resumeCycle = ContenuClair.ResumeCycle(coupe = true)),
        )
        contenus.forEach { assertEquals(it, FormatContenu.decoder(FormatContenu.encoder(it)).clair) }
    }

    @Test
    fun `le type decode correspond au champ rempli`() {
        val texte = FormatContenu.decoder(FormatContenu.encoder(base().copy(texte = ContenuClair.Texte("Coucou"))))
        assertEquals("Coucou", (texte as Contenu.Texte).corps)
        val accuse = FormatContenu.decoder(
            FormatContenu.encoder(base().copy(accuse = ContenuClair.Accuse(ContenuClair.TypeAccuse.Lu, listOf("x")))),
        )
        assertEquals(listOf("x"), (accuse as Contenu.Accuse).cibles)
        assertEquals(ContenuClair.TypeAccuse.Lu, accuse.type)
        val profil = FormatContenu.decoder(FormatContenu.encoder(base().copy(profil = ContenuClair.Profil("Alex", ContenuClair.Sexe.Femme))))
        assertEquals(ContenuClair.Sexe.Femme, (profil as Contenu.Profil).sexe)
        val humeur = FormatContenu.decoder(FormatContenu.encoder(base().copy(humeur = ContenuClair.Humeur(efface = true))))
        assertTrue((humeur as Contenu.Humeur).humeur.efface)
        // Menstruelle vaut 0 en Protocol Buffers : elle doit quand même revenir, pas devenir nulle.
        val resume = FormatContenu.decoder(
            FormatContenu.encoder(base().copy(resumeCycle = ContenuClair.ResumeCycle(phase = ContenuClair.PhaseCycle.Menstruelle))),
        )
        assertEquals(ContenuClair.PhaseCycle.Menstruelle, (resume as Contenu.ResumeCycle).resume.phase)
        // Un résumé vide (rien encore saisi) reste un résumé, pas un contenu inconnu.
        val vide = FormatContenu.decoder(FormatContenu.encoder(base().copy(resumeCycle = ContenuClair.ResumeCycle())))
        assertTrue(vide is Contenu.ResumeCycle)
        val modification = FormatContenu.decoder(FormatContenu.encoder(base().copy(modification = ContenuClair.Modification("m0", "Corrigé"))))
        assertEquals(Contenu.Modification(modification.clair, "m0", "Corrigé"), modification)
    }

    @Test
    fun `zero ou deux types a la fois sont refuses a l'encodage`() {
        assertThrows(IllegalArgumentException::class.java) { FormatContenu.encoder(base()) }
        assertThrows(IllegalArgumentException::class.java) {
            FormatContenu.encoder(base().copy(texte = ContenuClair.Texte("a"), suppression = ContenuClair.Suppression("b")))
        }
    }

    @Test
    fun `deux types a la fois sont refuses au decodage`() {
        val double = ProtoBuf.encodeToByteArray(
            base().copy(texte = ContenuClair.Texte("a"), suppression = ContenuClair.Suppression("b")),
        )
        assertThrows(ContenuInvalide::class.java) { FormatContenu.decoder(double) }
    }

    @Test
    fun `des octets qui ne sont pas un contenu sont refuses`() {
        assertThrows(ContenuInvalide::class.java) { FormatContenu.decoder(byteArrayOf(0x7f, 0x01, 0x02)) }
        assertThrows(ContenuInvalide::class.java) { FormatContenu.decoder(ByteArray(0)) }
    }

    /** Ce qu'une version future de l'appli pourrait envoyer : un champ 19 inconnu aujourd'hui. */
    @Serializable
    data class ContenuFutur(
        @ProtoNumber(1) val version: Int,
        @ProtoNumber(2) val id: String,
        @ProtoNumber(3) val conversation: String,
        @ProtoNumber(4) val creeLe: Long,
        @ProtoNumber(19) val sondage: Sondage,
    ) {
        @Serializable
        data class Sondage(@ProtoNumber(1) val question: String)
    }

    @Test
    fun `un type venu d'une version future est reconnu comme inconnu, sans erreur`() {
        val futur = ProtoBuf.encodeToByteArray(ContenuFutur(2, "m9", "couple", 1, ContenuFutur.Sondage("Pizza ?")))
        val contenu = FormatContenu.decoder(futur)
        assertTrue(contenu is Contenu.Inconnu)
        assertEquals("m9", contenu.clair.id)
        assertEquals(2, contenu.clair.version)
    }

    /** Le résumé du cycle tel que l'envoyait une version d'avant les règles prévues (champs 1 à 10). */
    @Serializable
    data class ResumeAncien(
        @ProtoNumber(1) val phase: ContenuClair.PhaseCycle? = null,
        @ProtoNumber(3) val reglesDu: Long? = null,
        @ProtoNumber(4) val reglesAu: Long? = null,
    )

    @Serializable
    data class ContenuAncien(
        @ProtoNumber(1) val version: Int = 1,
        @ProtoNumber(2) val id: String,
        @ProtoNumber(3) val conversation: String,
        @ProtoNumber(4) val creeLe: Long = 0,
        @ProtoNumber(23) val resumeCycle: ResumeAncien? = null,
    )

    @Test
    fun `regles prevues pour l'agenda, aller-retour et ancien format lisible`() {
        val avecAgenda = base().copy(
            resumeCycle = ContenuClair.ResumeCycle(
                reglesPrevues = listOf(ContenuClair.PeriodeRegles(20_800, 20_804), ContenuClair.PeriodeRegles(20_828, 20_832)),
            ),
        )
        assertEquals(avecAgenda, FormatContenu.decoder(FormatContenu.encoder(avecAgenda)).clair)

        // Résumé d'une ancienne version : lisible, sans règles prévues.
        val ancien = ProtoBuf.encodeToByteArray(ContenuAncien(1, "m1", "couple", 5, ResumeAncien(ContenuClair.PhaseCycle.Luteale, 20_800, 20_803)))
        val lu = FormatContenu.decoder(ancien) as Contenu.ResumeCycle
        assertEquals(ContenuClair.PhaseCycle.Luteale, lu.resume.phase)
        assertEquals(20_803L, lu.resume.reglesAu)
        assertTrue(lu.resume.reglesPrevues.isEmpty())

        // Une ancienne version qui reçoit le nouveau champ l'ignore sans erreur.
        val relu = ProtoBuf.decodeFromByteArray(ContenuAncien.serializer(), FormatContenu.encoder(avecAgenda))
        assertEquals("m1", relu.id)
    }

    @Test
    fun `un texte court reste compact`() {
        val octets = FormatContenu.encoder(base().copy(texte = ContenuClair.Texte("Oui")))
        assertTrue("${octets.size} octets", octets.size < 40)
    }
}

class FormatPieceJointeTest {
    @Test
    fun `aller-retour d'une piece jointe`() {
        val piece = ContenuClair.PieceJointe(
            type = ContenuClair.TypeMedia.Vocal,
            media = "b1",
            cle = ByteArray(32) { it.toByte() },
            empreinte = ByteArray(32) { 7 },
            mime = "audio/ogg",
            taille = 12_345,
            dureeMs = 4_200,
            vignette = byteArrayOf(1, 2, 3),
        )
        val octets = FormatContenu.encoder(ContenuClair(id = "m1", conversation = "c", creeLe = 5, reponseA = "m0", pieceJointe = piece))
        val lu = FormatContenu.decoder(octets) as Contenu.PieceJointe
        assertEquals("m0", lu.clair.reponseA)
        assertEquals(ContenuClair.TypeMedia.Vocal, lu.piece.type)
        assertEquals("b1", lu.piece.media)
        assertTrue(lu.piece.cle.contentEquals(piece.cle))
        assertTrue(lu.piece.empreinte.contentEquals(piece.empreinte))
        assertEquals(4_200L, lu.piece.dureeMs)
        assertTrue(lu.piece.vignette!!.contentEquals(byteArrayOf(1, 2, 3)))
    }
}
