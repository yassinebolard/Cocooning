package fr.agdc.cocooning.feature.sos

import fr.agdc.cocooning.feature.sos.domaine.AlerteEmise
import fr.agdc.cocooning.feature.sos.domaine.DureesSos
import fr.agdc.cocooning.feature.sos.domaine.EffetSos
import fr.agdc.cocooning.feature.sos.domaine.EtatSos
import fr.agdc.cocooning.feature.sos.domaine.PointSos
import fr.agdc.cocooning.feature.sos.domaine.RaisonFin
import fr.agdc.cocooning.feature.sos.domaine.RythmeSos
import fr.agdc.cocooning.feature.sos.domaine.ReglagesSos
import fr.agdc.cocooning.feature.sos.domaine.ReglesSos
import fr.agdc.cocooning.feature.sos.domaine.TextesSos
import fr.agdc.cocooning.protocole.contenu.ContenuClair
import fr.agdc.cocooning.protocole.contenu.ContenuClair.TypeSos
import fr.agdc.cocooning.protocole.contenu.FormatContenu
import fr.agdc.cocooning.protocole.contenu.Contenu
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class ReglesSosTest {
    private val t0 = 1_800_000_000_000L
    private val point = ContenuClair.PositionSos(45.7578, 4.832, 14f, t0)

    private fun sos(type: TypeSos, alerte: String = "a1", position: ContenuClair.PositionSos? = null, test: Boolean = false) =
        ContenuClair.Sos(alerte = alerte, type = type, test = test, declencheeLe = t0, position = position, batterie = 40)

    @Test
    fun `une alerte recue sonne, accuse reception et cherche l'adresse`() {
        val (etat, effets) = ReglesSos.recevoir(EtatSos(), "alex", sos(TypeSos.Debut, position = point), t0 + 800)
        val alerte = etat.recue("a1")!!
        assertTrue(alerte.sonne)
        assertEquals(PointSos.depuis(point), alerte.derniere)
        assertEquals(
            listOf(
                EffetSos.Sonner("a1"),
                EffetSos.Accuser("a1", "alex", TypeSos.Recue, false, t0),
                EffetSos.ChercherAdresse("a1"),
            ),
            effets,
        )
    }

    @Test
    fun `reception coupee - notification sans son, mais l'accuse part quand meme`() {
        val depart = EtatSos(reglages = ReglagesSos(receptionActive = false))
        val (etat, effets) = ReglesSos.recevoir(depart, "alex", sos(TypeSos.Debut), t0)
        assertFalse(etat.recue("a1")!!.sonne)
        assertEquals(EffetSos.NotifierSansSon("a1"), effets.first())
        assertTrue(effets.any { it is EffetSos.Accuser && it.type == TypeSos.Recue })
    }

    @Test
    fun `un doublon ne resonne pas, une position plus recente remplace l'ancienne`() {
        val (premier, _) = ReglesSos.recevoir(EtatSos(), "alex", sos(TypeSos.Debut, position = point), t0)
        val (doublon, effetsDoublon) = ReglesSos.recevoir(premier, "alex", sos(TypeSos.Debut, position = point).copy(batterie = null), t0 + 1)
        assertTrue(effetsDoublon.isEmpty())
        val plusTard = point.copy(latitude = 45.76, mesureeLe = t0 + 10_000)
        val (deplace, effets) = ReglesSos.recevoir(doublon, "alex", sos(TypeSos.Position, position = plusTard), t0 + 10_500)
        assertEquals(45.76, deplace.recue("a1")!!.derniere!!.latitude, 0.0)
        assertEquals(listOf(EffetSos.ChercherAdresse("a1")), effets)
        // Une position plus ancienne arrivée en retard ne revient pas en arrière.
        val (retard, _) = ReglesSos.recevoir(deplace, "alex", sos(TypeSos.Position, position = point), t0 + 11_000)
        assertEquals(45.76, retard.recue("a1")!!.derniere!!.latitude, 0.0)
    }

    @Test
    fun `j'ai vu coupe le son et previent l'emetteur, l'alerte reste affichee`() {
        val (recue, _) = ReglesSos.recevoir(EtatSos(), "alex", sos(TypeSos.Debut), t0)
        val (vue, effets) = ReglesSos.jaiVu(recue, "a1", t0 + 5_000)
        assertEquals(t0 + 5_000, vue.recue("a1")!!.vueLe)
        assertFalse(vue.recue("a1")!!.terminee(t0 + 6_000))
        assertEquals(listOf(EffetSos.CouperSon("a1"), EffetSos.Accuser("a1", "alex", TypeSos.Vue, false, t0)), effets)
    }

    @Test
    fun `la fin de l'alerte coupe le son et la termine`() {
        val (recue, _) = ReglesSos.recevoir(EtatSos(), "alex", sos(TypeSos.Debut), t0)
        val (fin, effets) = ReglesSos.recevoir(recue, "alex", sos(TypeSos.Fin), t0 + 60_000)
        assertTrue(fin.recue("a1")!!.terminee(t0 + 60_000))
        assertEquals(listOf(EffetSos.CouperSon("a1")), effets)
    }

    @Test
    fun `une alerte rattrapee apres 72 h ne sonne pas`() {
        val (etat, effets) = ReglesSos.recevoir(EtatSos(), "alex", sos(TypeSos.Debut), t0 + DureesSos.DUREE_MAX_MS + 1)
        assertTrue(etat.recues.isEmpty())
        assertTrue(effets.isEmpty())
    }

    @Test
    fun `une fin seule, ou une position d'un autre auteur, ne cree rien`() {
        assertTrue(ReglesSos.recevoir(EtatSos(), "alex", sos(TypeSos.Fin), t0).first.recues.isEmpty())
        val (recue, _) = ReglesSos.recevoir(EtatSos(), "alex", sos(TypeSos.Debut), t0)
        val (intrus, effets) = ReglesSos.recevoir(recue, "autre", sos(TypeSos.Position, position = point.copy(mesureeLe = t0 + 9)), t0 + 10)
        assertNull(intrus.recue("a1")!!.derniere)
        assertTrue(effets.isEmpty())
    }

    @Test
    fun `cote emetteur - accuses recue puis vue, secours propose a 60 s seulement sans vue`() {
        val depart = ReglesSos.envoiReussi(ReglesSos.declencher(EtatSos(), "a1", false, t0, 50), "a1", t0 + 500)
        assertFalse(depart.emise!!.secoursPropose(t0 + 59_000))
        assertTrue(depart.emise!!.secoursPropose(t0 + 60_000))
        val (recue, _) = ReglesSos.recevoir(depart, "alex", sos(TypeSos.Recue), t0 + 900)
        assertEquals(t0 + 900, recue.emise!!.recueLe)
        assertTrue(recue.emise!!.secoursPropose(t0 + 61_000))
        val (vue, _) = ReglesSos.recevoir(recue, "alex", sos(TypeSos.Vue), t0 + 4_000)
        assertEquals(t0 + 4_000, vue.emise!!.vueLe)
        assertFalse(vue.emise!!.secoursPropose(t0 + 61_000))
        // L'accusé d'une autre alerte ne compte pas.
        val (autre, _) = ReglesSos.recevoir(depart, "alex", sos(TypeSos.Vue, alerte = "a2"), t0 + 4_000)
        assertNull(autre.emise!!.vueLe)
    }

    @Test
    fun `alerte jamais partie - secours propose tout de suite, une seule alerte a la fois`() {
        val etat = ReglesSos.envoiEchoue(ReglesSos.declencher(EtatSos(), "a1", false, t0, null), "a1")
        assertTrue(etat.emise!!.secoursPropose(t0 + 1_000))
        assertEquals("a1", ReglesSos.declencher(etat, "a2", false, t0 + 2_000, null).emise!!.id)
        val arretee = ReglesSos.arreter(etat, t0 + 3_000, RaisonFin.Partenaire)
        assertFalse(arretee.emise!!.enCours)
        assertFalse(arretee.emise!!.secoursPropose(t0 + 90_000))
    }

    @Test
    fun `le contenu S O S passe par Protobuf sans perte`() {
        val clair = ContenuClair(id = "m", conversation = "c", creeLe = t0, sos = sos(TypeSos.Position, position = point, test = true))
        val lu = FormatContenu.decoder(FormatContenu.encoder(clair)) as Contenu.Sos
        assertEquals(clair.sos, lu.sos)
    }

    @Test
    fun `le SMS de secours dit qui, ou, a quelle precision, et marque l'essai`() {
        val alerte = AlerteEmise("a1", test = true, declencheeLe = t0, derniere = PointSos(45.7578, 4.832, 14.4f, t0))
        val texte = TextesSos.sms("Yassine", alerte, ZoneOffset.UTC)
        assertTrue(texte, texte.startsWith("[TEST"))
        assertTrue(texte, texte.contains("S.O.S de Yassine"))
        assertTrue(texte, texte.contains("Position : https://www.google.com/maps?q=45.757800,4.832000 (à"))
        assertFalse(texte, texte.contains("openstreetmap"))
        assertTrue(texte, texte.contains("à 14 m près"))
        assertEquals("+33612345678", TextesSos.numeroNettoye(" +33 6 12-34-56-78 "))
        assertEquals("", TextesSos.numeroNettoye("ab"))
    }

    @Test
    fun `le lien Google Maps du SMS garde le signe et le point decimal, quelle que soit la langue`() {
        val defaut = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale.FRANCE)
            assertEquals(
                "https://www.google.com/maps?q=-33.868820,151.209295",
                TextesSos.lienSms(PointSos(-33.86882, 151.209295, 5f, t0)),
            )
        } finally {
            java.util.Locale.setDefault(defaut)
        }
    }

    // Cahier 6.6 : une vraie alerte ne s'arrête jamais par un geste de la victime.

    private fun emiseEnCours(test: Boolean = false, reglages: ReglagesSos = ReglagesSos(temoinCode = "temoin")) =
        ReglesSos.envoiReussi(ReglesSos.declencher(EtatSos(reglages = reglages), "a1", test, t0, 50), "a1", t0 + 500)

    @Test
    fun `arreter cache une vraie alerte sans la finir, et le partenaire le voit`() {
        val cachee = ReglesSos.arretDemande(emiseEnCours(), t0 + 10_000)
        val emise = cachee.emise!!
        assertTrue(emise.enCours)
        assertFalse(emise.visible)
        assertTrue(cachee.emissionEnCours)
        assertFalse(cachee.emissionVisible)
        assertFalse("rien ne se propose plus a l'ecran", emise.secoursPropose(t0 + 120_000))
        assertTrue(emise.versProtocole(TypeSos.Position).arretDemande)
        assertEquals("temoin", emise.versProtocole(TypeSos.Position).temoinCode)
        // Un nouveau S.O.S la remontre.
        assertTrue(ReglesSos.reafficher(cachee).emissionVisible)
    }

    @Test
    fun `une alerte d'essai s'arrete vraiment et n'emporte pas de code`() {
        val essai = emiseEnCours(test = true)
        assertNull(essai.emise!!.temoinCode)
        val finie = ReglesSos.arretDemande(essai, t0 + 1_000).emise!!
        assertFalse(finie.enCours)
        assertEquals(RaisonFin.Essai, finie.raisonFin)
    }

    @Test
    fun `plus de limite de 30 min, repli a 72 h sauf si l'emetteur l'a coupe`() {
        val emise = emiseEnCours().emise!!
        assertEquals(t0 + 72 * 3_600_000L, emise.finPrevue)
        assertEquals(RaisonFin.Repli, emise.raisonFinPrevue)
        val sansRepli = emiseEnCours(reglages = ReglagesSos(sansRepli = true)).emise!!
        assertEquals(Long.MAX_VALUE, sansRepli.finPrevue)
        assertTrue(sansRepli.versProtocole(TypeSos.Position).sansRepli)
        // Chez le partenaire, une alerte sans repli ne se termine pas seule.
        val (recue, _) = ReglesSos.recevoir(EtatSos(), "alex", sos(TypeSos.Debut).copy(sansRepli = true), t0)
        assertFalse(recue.recue("a1")!!.terminee(t0 + 100 * 3_600_000L))
        val (normale, _) = ReglesSos.recevoir(EtatSos(), "alex", sos(TypeSos.Debut), t0)
        assertTrue(normale.recue("a1")!!.terminee(t0 + 73 * 3_600_000L))
    }

    @Test
    fun `la phrase programme la fin dans 1 h, le partenaire peut la refuser une fois pour toutes`() {
        val programmee = ReglesSos.finParPhrase(emiseEnCours(), t0 + 1_000)
        assertEquals(t0 + 1_000 + DureesSos.DELAI_PHRASE_MS, programmee.emise!!.finPrevue)
        assertEquals(RaisonFin.Phrase, programmee.emise!!.raisonFinPrevue)
        assertTrue(programmee.emise!!.enCours)
        val (refusee, _) = ReglesSos.recevoir(programmee, "alex", sos(TypeSos.Maintenue), t0 + 5_000)
        assertNull(refusee.emise!!.finProgrammeeLe)
        assertTrue(refusee.emise!!.phraseRefusee)
        // La phrase ne sert plus pour cette alerte.
        assertNull(ReglesSos.finParPhrase(refusee, t0 + 9_000).emise!!.finProgrammeeLe)
    }

    @Test
    fun `cote partenaire - fin programmee resonne, maintenir la refuse et le refus repart`() {
        val (recue, _) = ReglesSos.recevoir(EtatSos(), "alex", sos(TypeSos.Debut), t0)
        val (vue, _) = ReglesSos.jaiVu(recue, "a1", t0 + 2_000)
        val fin = t0 + 3_600_000L
        val (annoncee, effets) = ReglesSos.recevoir(vue, "alex", sos(TypeSos.Position).copy(finProgrammeeLe = fin), t0 + 10_000)
        assertEquals(fin, annoncee.recue("a1")!!.finProgrammeeActive)
        assertNull("elle se remet a sonner", annoncee.recue("a1")!!.vueLe)
        assertTrue(effets.contains(EffetSos.Sonner("a1")))
        val (maintenue, effetsMaintien) = ReglesSos.maintenir(annoncee, "a1", t0 + 20_000)
        assertNull(maintenue.recue("a1")!!.finProgrammeeActive)
        assertTrue(effetsMaintien.contains(EffetSos.Accuser("a1", "alex", TypeSos.Maintenue, false, t0)))
        // L'émetteur n'a pas encore reçu le refus : il repart.
        val (_, encore) = ReglesSos.recevoir(maintenue, "alex", sos(TypeSos.Position).copy(finProgrammeeLe = fin), t0 + 30_000)
        assertTrue(encore.contains(EffetSos.Accuser("a1", "alex", TypeSos.Maintenue, false, t0)))
    }

    @Test
    fun `arret demande chez l'emetteur - le partenaire est informe, sans sonnerie`() {
        val (recue, _) = ReglesSos.recevoir(EtatSos(), "alex", sos(TypeSos.Debut), t0)
        val (informe, effets) = ReglesSos.recevoir(recue, "alex", sos(TypeSos.Position).copy(arretDemande = true), t0 + 10_000)
        assertEquals(t0 + 10_000, informe.recue("a1")!!.arretDemandeLe)
        assertEquals(listOf(EffetSos.Informer("a1")), effets)
        assertFalse(informe.recue("a1")!!.terminee(t0 + 11_000))
    }

    @Test
    fun `clore chez le partenaire finit l'alerte chez l'emetteur, et la cloture repart tant qu'il envoie`() {
        val (recue, _) = ReglesSos.recevoir(EtatSos(), "alex", sos(TypeSos.Debut).copy(temoinCode = "t"), t0)
        assertEquals("t", recue.recue("a1")!!.temoinCode)
        val (close, effets) = ReglesSos.clore(recue, "a1", t0 + 60_000)
        assertTrue(close.recue("a1")!!.terminee(t0 + 60_000))
        assertEquals(listOf(EffetSos.CouperSon("a1"), EffetSos.Accuser("a1", "alex", TypeSos.Close, false, t0)), effets)
        val (_, encore) = ReglesSos.recevoir(close, "alex", sos(TypeSos.Position), t0 + 70_000)
        assertEquals(listOf(EffetSos.Accuser("a1", "alex", TypeSos.Close, false, t0)), encore)
        // Chez l'émetteur, même cachée, la clôture la finit pour de bon.
        val cachee = ReglesSos.arretDemande(emiseEnCours(), t0 + 10_000)
        val (finie, effetsEmetteur) = ReglesSos.recevoir(cachee, "alex", sos(TypeSos.Close), t0 + 61_000)
        assertFalse(finie.emise!!.enCours)
        assertEquals(RaisonFin.Partenaire, finie.emise!!.raisonFin)
        assertEquals(listOf(EffetSos.FinirEmission(RaisonFin.Partenaire)), effetsEmetteur)
        // Une clôture pour une autre alerte ne fait rien.
        assertTrue(ReglesSos.recevoir(cachee, "alex", sos(TypeSos.Close, alerte = "a2"), t0).first.emise!!.enCours)
    }

    @Test
    fun `rythme selon la batterie`() {
        assertEquals(10_000L, RythmeSos.intervalle(80, false))
        assertEquals(10_000L, RythmeSos.intervalle(null, false))
        assertEquals(10_000L, RythmeSos.intervalle(10, true))
        assertEquals(60_000L, RythmeSos.intervalle(15, false))
        assertEquals(300_000L, RythmeSos.intervalle(5, false))
        assertTrue(RythmeSos.economie(12, false))
        assertFalse(RythmeSos.economie(16, false))
    }

    @Test
    fun `les nouveaux champs passent par Protobuf`() {
        val s = sos(TypeSos.Position, position = point).copy(temoinCode = "a2id-1", arretDemande = true, finProgrammeeLe = t0 + 1, sansRepli = true)
        val clair = ContenuClair(id = "m", conversation = "c", creeLe = t0, sos = s)
        assertEquals(s, (FormatContenu.decoder(FormatContenu.encoder(clair)) as Contenu.Sos).sos)
        val close = ContenuClair(id = "m", conversation = "c", creeLe = t0, sos = sos(TypeSos.Close))
        assertEquals(TypeSos.Close, (FormatContenu.decoder(FormatContenu.encoder(close)) as Contenu.Sos).sos.type)
    }
}
