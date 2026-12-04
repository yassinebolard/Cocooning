package fr.agdc.cocooning.di

import fr.agdc.cocooning.core.agenda.ReglagesAgenda
import fr.agdc.cocooning.core.cycle.domaine.CalculateurCycle
import fr.agdc.cocooning.core.cycle.domaine.CycleSaisi
import fr.agdc.cocooning.core.cycle.domaine.ParametresCycle
import fr.agdc.cocooning.core.messagerie.domaine.IdMembre
import fr.agdc.cocooning.core.messagerie.donnees.EvenementRecu
import fr.agdc.cocooning.core.profil.AlertesCycle
import fr.agdc.cocooning.core.profil.EtatProfils
import fr.agdc.cocooning.core.profil.MagasinProfilsMemoire
import fr.agdc.cocooning.core.profil.MagasinProfilsSurnommes
import fr.agdc.cocooning.core.profil.PeriodePartagee
import fr.agdc.cocooning.core.profil.PhasePartagee
import fr.agdc.cocooning.core.profil.Profil
import fr.agdc.cocooning.core.profil.ReglagesNotifications
import fr.agdc.cocooning.core.profil.ReglagesPartageCycle
import fr.agdc.cocooning.core.profil.ResumeCycle
import fr.agdc.cocooning.core.profil.Sexe
import fr.agdc.cocooning.protocole.contenu.ContenuClair
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class SynchroCycleAppTest {
    private val aujourdhui = LocalDate.of(2026, 11, 29)
    private val horloge = Clock.fixed(Instant.parse("2026-11-29T10:00:00Z"), ZoneOffset.UTC)
    private val zone = { ZoneId.of("UTC") }
    private val historique = listOf(CycleSaisi(1, aujourdhui.minusDays(1)))

    private class Envois {
        val faits = mutableListOf<Pair<Set<String>, ContenuClair.ResumeCycle>>()
        var appareils = setOf("tel-lui")
    }

    private fun chezElle(
        etat: EtatProfils,
        envois: Envois,
        lectures: MutableList<LocalDate> = mutableListOf(),
    ): Pair<SynchroCycleApp, MagasinProfilsMemoire> {
        val magasin = MagasinProfilsMemoire(etat)
        val synchro = SynchroCycleApp(
            envoyer = { membres, resume ->
                envois.faits += membres to resume
                envois.appareils
            },
            appareilsDe = { envois.appareils },
            magasin = magasin,
            etatCycle = { jour ->
                lectures += jour
                CalculateurCycle.etat(historique, ParametresCycle(), jour)
            },
            horloge = horloge,
            zone = zone,
        )
        return synchro to magasin
    }

    private val elle = EtatProfils(
        moi = Profil("Alex", Sexe.Femme),
        autres = mapOf("lui" to Profil("Hugo", Sexe.Homme), "amie" to Profil("Léa", Sexe.Femme)),
    )

    @Test
    fun `rien partage, rien ne part et la base n'est pas lue`() = runBlocking {
        val envois = Envois()
        val lectures = mutableListOf<LocalDate>()
        val (synchro, _) = chezElle(elle, envois, lectures)
        synchro.synchroniser()
        assertTrue(envois.faits.isEmpty())
        assertTrue(lectures.isEmpty())
    }

    @Test
    fun `le resume part aux hommes seulement, une seule fois`() = runBlocking {
        val envois = Envois()
        val (synchro, magasin) = chezElle(elle.copy(partageCycle = ReglagesPartageCycle(phase = true)), envois)
        synchro.synchroniser()
        synchro.synchroniser()
        assertEquals(1, envois.faits.size)
        assertEquals(setOf("lui"), envois.faits.single().first)
        assertEquals(ContenuClair.PhaseCycle.Menstruelle, envois.faits.single().second.phase)
        assertEquals(setOf("tel-lui"), magasin.lire().envoiCycle!!.appareils)
        // Nouveau téléphone de monsieur : il le reçoit aussi.
        envois.appareils = setOf("tel-lui", "tel-neuf")
        synchro.synchroniser()
        assertEquals(2, envois.faits.size)
    }

    @Test
    fun `couper le partage envoie un effacement, une fois`() = runBlocking {
        val envois = Envois()
        val (synchro, magasin) = chezElle(elle.copy(partageCycle = ReglagesPartageCycle(regles = true)), envois)
        synchro.synchroniser()
        magasin.modifier { it.copy(partageCycle = ReglagesPartageCycle()) }
        synchro.synchroniser()
        synchro.synchroniser()
        assertEquals(2, envois.faits.size)
        assertTrue(envois.faits.last().second.coupe)
    }

    @Test
    fun `sans homme dans l'espace, rien ne part`() = runBlocking {
        val envois = Envois()
        val (synchro, _) = chezElle(
            elle.copy(autres = mapOf("amie" to Profil("Léa", Sexe.Femme)), partageCycle = ReglagesPartageCycle(phase = true)),
            envois,
        )
        synchro.synchroniser()
        assertTrue(envois.faits.isEmpty())
    }

    private fun chezLui(
        etat: EtatProfils,
        notifications: MutableList<NotificationCycle>,
        horloge: Clock = this.horloge,
    ): Pair<SynchroCycleApp, MagasinProfilsMemoire> {
        val magasin = MagasinProfilsMemoire(etat)
        val synchro = SynchroCycleApp(
            envoyer = { _, _ -> error("Monsieur n'envoie pas de résumé") },
            appareilsDe = { emptySet() },
            magasin = magasin,
            etatCycle = { error("Jamais de base du cycle chez un homme") },
            horloge = horloge,
            zone = zone,
            notifier = { notifications += it },
        )
        return synchro to magasin
    }

    private val lui = EtatProfils(moi = Profil("Hugo", Sexe.Homme), autres = mapOf("elle" to Profil("Alex", Sexe.Femme)))

    private fun recu(resume: ContenuClair.ResumeCycle) = EvenementRecu.ResumeCycle(IdMembre("elle"), resume, Instant.EPOCH)

    @Test
    fun `notification au changement de phase seulement`() = runBlocking {
        val notifications = mutableListOf<NotificationCycle>()
        val (synchro, magasin) = chezLui(lui, notifications)
        synchro.recevoir(recu(ContenuClair.ResumeCycle(phase = ContenuClair.PhaseCycle.Luteale, conseil = true)))
        synchro.recevoir(recu(ContenuClair.ResumeCycle(phase = ContenuClair.PhaseCycle.Luteale, conseil = true)))
        assertEquals(1, notifications.size)
        assertTrue((notifications.single() as NotificationCycle.Phase).texte.startsWith("Alex entre"))
        assertEquals(PhasePartagee.Luteale, magasin.lire().resumesCycle["elle"]!!.phase)
    }

    @Test
    fun `elle indique ses regles, il est notifie et voit la phase menstruelle`() = runBlocking {
        // Chez elle : cycle commencé il y a 30 jours, phase lutéale, puis « Mes règles ont commencé ».
        var historique = listOf(CycleSaisi(1, aujourdhui.minusDays(30), aujourdhui.minusDays(25)))
        val envois = Envois()
        val magasinElle = MagasinProfilsMemoire(elle.copy(partageCycle = ReglagesPartageCycle(phase = true)))
        val chezElle = SynchroCycleApp(
            envoyer = { membres, resume ->
                envois.faits += membres to resume
                envois.appareils
            },
            appareilsDe = { envois.appareils },
            magasin = magasinElle,
            etatCycle = { jour -> CalculateurCycle.etat(historique, ParametresCycle(), jour) },
            horloge = horloge,
            zone = zone,
        )
        val notifications = mutableListOf<NotificationCycle>()
        val (chezLui, magasinLui) = chezLui(lui, notifications)

        chezElle.synchroniser()
        chezLui.recevoir(recu(envois.faits.last().second))
        assertEquals(PhasePartagee.Luteale, magasinLui.lire().resumesCycle["elle"]!!.phase)
        notifications.clear()

        historique = historique + CycleSaisi(2, aujourdhui)
        chezElle.synchroniser()
        assertEquals(ContenuClair.PhaseCycle.Menstruelle, envois.faits.last().second.phase)
        chezLui.recevoir(recu(envois.faits.last().second))
        assertEquals(PhasePartagee.Menstruelle, magasinLui.lire().resumesCycle["elle"]!!.phase)
        assertTrue((notifications.single() as NotificationCycle.Phase).texte.startsWith("Les règles de Alex ont commencé"))
    }

    @Test
    fun `la notification de phase nomme madame par son surnom`() = runBlocking {
        val notifications = mutableListOf<NotificationCycle>()
        val magasin = MagasinProfilsMemoire(lui.copy(surnoms = mapOf("elle" to "Ma puce")))
        val synchro = SynchroCycleApp(
            envoyer = { _, _ -> error("Monsieur n'envoie pas de résumé") },
            appareilsDe = { emptySet() },
            magasin = MagasinProfilsSurnommes(magasin),
            etatCycle = { error("Jamais de base du cycle chez un homme") },
            horloge = horloge,
            zone = zone,
            notifier = { notifications += it },
        )
        synchro.recevoir(recu(ContenuClair.ResumeCycle(phase = ContenuClair.PhaseCycle.Luteale, conseil = true)))
        assertTrue((notifications.single() as NotificationCycle.Phase).texte.startsWith("Ma puce entre"))
        // Le prénom reçu reste intact dans le magasin.
        assertEquals("Alex", magasin.lire().autres.getValue("elle").prenom)
    }

    @Test
    fun `notification de phase coupee par monsieur`() = runBlocking {
        val notifications = mutableListOf<NotificationCycle>()
        val (synchro, _) = chezLui(lui.copy(alertesCycle = AlertesCycle(changementPhase = false, joursAvantRegles = null)), notifications)
        synchro.recevoir(recu(ContenuClair.ResumeCycle(phase = ContenuClair.PhaseCycle.Menstruelle)))
        assertTrue(notifications.isEmpty())
    }

    @Test
    fun `coupure du partage efface tout chez lui`() = runBlocking {
        val notifications = mutableListOf<NotificationCycle>()
        val (synchro, magasin) = chezLui(lui, notifications)
        synchro.recevoir(recu(ContenuClair.ResumeCycle(phase = ContenuClair.PhaseCycle.Folliculaire)))
        synchro.recevoir(recu(ContenuClair.ResumeCycle(coupe = true)))
        assertNull(magasin.lire().resumesCycle["elle"])
        assertTrue(notifications.last() is NotificationCycle.Effacer)
    }

    @Test
    fun `alerte avant les regles, une fois par fourchette`() = runBlocking {
        val notifications = mutableListOf<NotificationCycle>()
        val (synchro, _) = chezLui(lui, notifications)
        val du = aujourdhui.plusDays(2).toEpochDay()
        synchro.recevoir(recu(ContenuClair.ResumeCycle(reglesDu = du, reglesAu = du + 3)))
        synchro.synchroniser()
        val alertes = notifications.filterIsInstance<NotificationCycle.AvantRegles>()
        assertEquals(1, alertes.size)
        assertEquals("Les règles de Alex sont attendues dans 2 à 5 jours.", alertes.single().texte)
    }

    /** Une horloge que le test avance. */
    private class HorlogeReglable(var maintenant: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant = maintenant
    }

    private fun nuit() = HorlogeReglable(Instant.parse("2026-11-29T00:15:00Z"))

    @Test
    fun `avant l'heure d'envoi les alertes attendent, a l'heure elles partent une fois`() = runBlocking {
        val notifications = mutableListOf<NotificationCycle>()
        val horloge = nuit()
        val (synchro, magasin) = chezLui(lui, notifications, horloge)
        val du = aujourdhui.plusDays(2).toEpochDay()
        synchro.recevoir(recu(ContenuClair.ResumeCycle(phase = ContenuClair.PhaseCycle.Luteale, reglesDu = du, reglesAu = du + 3)))
        synchro.verifierAlertes()
        assertTrue(notifications.isEmpty())
        assertEquals(setOf("elle"), magasin.lire().phasesEnAttente)

        horloge.maintenant = Instant.parse("2026-11-29T06:00:00Z")
        synchro.verifierAlertes()
        synchro.verifierAlertes()
        assertEquals(1, notifications.filterIsInstance<NotificationCycle.Phase>().size)
        assertEquals(1, notifications.filterIsInstance<NotificationCycle.AvantRegles>().size)
        assertTrue(magasin.lire().phasesEnAttente.isEmpty())
    }

    @Test
    fun `l'heure d'envoi choisie est suivie`() = runBlocking {
        val notifications = mutableListOf<NotificationCycle>()
        val reglages = lui.copy(notifications = ReglagesNotifications(heureCycle = 0))
        val (synchro, _) = chezLui(reglages, notifications, nuit())
        synchro.recevoir(recu(ContenuClair.ResumeCycle(phase = ContenuClair.PhaseCycle.Menstruelle)))
        assertEquals(1, notifications.size)
    }

    @Test
    fun `une alerte coupee ou retiree pendant l'attente ne part pas`() = runBlocking {
        val notifications = mutableListOf<NotificationCycle>()
        val horloge = nuit()
        val (synchro, magasin) = chezLui(lui, notifications, horloge)
        synchro.recevoir(recu(ContenuClair.ResumeCycle(phase = ContenuClair.PhaseCycle.Luteale)))
        magasin.modifier { it.copy(alertesCycle = AlertesCycle(changementPhase = false)) }
        horloge.maintenant = Instant.parse("2026-11-29T06:00:00Z")
        synchro.verifierAlertes()
        assertTrue(notifications.isEmpty())

        // Partage coupé pendant l'attente : seul l'effacement passe.
        magasin.modifier { it.copy(alertesCycle = AlertesCycle()) }
        horloge.maintenant = Instant.parse("2026-11-29T00:15:00Z")
        synchro.recevoir(recu(ContenuClair.ResumeCycle(phase = ContenuClair.PhaseCycle.Ovulatoire)))
        synchro.recevoir(recu(ContenuClair.ResumeCycle(coupe = true)))
        horloge.maintenant = Instant.parse("2026-11-29T06:00:00Z")
        synchro.verifierAlertes()
        assertTrue(notifications.single() is NotificationCycle.Effacer)
    }

    @Test
    fun `une femme ignore un resume recu`() = runBlocking {
        val (synchro, magasin) = chezLui(EtatProfils(moi = Profil("Léa", Sexe.Femme)), mutableListOf())
        synchro.recevoir(recu(ContenuClair.ResumeCycle(phase = ContenuClair.PhaseCycle.Luteale)))
        assertTrue(magasin.lire().resumesCycle.isEmpty())
    }

    @Test
    fun `une fourchette incoherente est ignoree`() {
        assertNull(ContenuClair.ResumeCycle(reglesDu = 100, reglesAu = 50).versDomaine().fourchette)
        assertFalse(ContenuClair.ResumeCycle(conseil = true).versDomaine().conseil)
        assertEquals(
            ResumeCycle(PhasePartagee.Ovulatoire),
            ContenuClair.ResumeCycle(phase = ContenuClair.PhaseCycle.Ovulatoire).versDomaine(),
        )
    }

    @Test
    fun `fenetre fertile recue, bornee et aller retour`() {
        val resume = ResumeCycle(fertileDu = 100, fertileAu = 105, favorableDu = 103, favorableAu = 105)
        assertEquals(resume, resume.versProtocole().versDomaine())
        // Fenêtre trop longue ou jours favorables hors de la fenêtre : ignorés.
        assertNull(ContenuClair.ResumeCycle(fertileDu = 100, fertileAu = 140).versDomaine().fenetreFertile)
        assertNull(ContenuClair.ResumeCycle(fertileDu = 100, fertileAu = 105, favorableDu = 98, favorableAu = 100).versDomaine().joursFavorables)
    }

    @Test
    fun `sans l'accord pour son agenda, aucune date de regles prevues ne part`() = runBlocking {
        val envois = Envois()
        val (synchro, _) = chezElle(elle.copy(partageCycle = ReglagesPartageCycle(phase = true, regles = true)), envois)
        synchro.synchroniser()
        assertTrue(envois.faits.single().second.reglesPrevues.isEmpty())
    }

    @Test
    fun `avec l'accord, les regles prevues partent puis sont retirees chez lui a la coupure`() = runBlocking {
        val envois = Envois()
        val (chezMadame, magasinElle) = chezElle(elle.copy(partageCycle = ReglagesPartageCycle(reglesAgenda = true)), envois)
        chezMadame.synchroniser()
        val parti = envois.faits.single().second
        assertEquals(3, parti.reglesPrevues.size)
        assertTrue(parti.reglesPrevues.all { it.du > aujourdhui.toEpochDay() })
        assertNull(parti.phase)

        // Chez monsieur : rangées, puis dans son agenda si la copie vers le téléphone est active.
        val (chezMonsieur, magasinLui) = chezLui(lui, mutableListOf())
        chezMonsieur.recevoir(recu(parti))
        val recues = ReglesAgendaPartagees.recues(magasinLui.lire())
        assertEquals(3, recues.size)
        val copie = ReglesAgendaPartagees.aCopier(ReglagesAgenda(copieTelephone = true), false, emptyList(), recues, ZoneOffset.UTC)
        assertEquals(3, copie.size)
        assertTrue(copie.all { it.titre == "Cycle" && it.prive })

        // Madame coupe seulement l'agenda : le résumé repart sans les dates, elles quittent son agenda.
        magasinElle.modifier { it.copy(partageCycle = ReglagesPartageCycle(phase = true)) }
        chezMadame.synchroniser()
        chezMonsieur.recevoir(recu(envois.faits.last().second))
        assertTrue(ReglesAgendaPartagees.recues(magasinLui.lire()).isEmpty())

        // Elle le remet, puis coupe tout : même chose.
        magasinElle.modifier { it.copy(partageCycle = ReglagesPartageCycle(reglesAgenda = true)) }
        chezMadame.synchroniser()
        chezMonsieur.recevoir(recu(envois.faits.last().second))
        assertEquals(3, ReglesAgendaPartagees.recues(magasinLui.lire()).size)
        magasinElle.modifier { it.copy(partageCycle = ReglagesPartageCycle()) }
        chezMadame.synchroniser()
        assertTrue(envois.faits.last().second.coupe)
        chezMonsieur.recevoir(recu(envois.faits.last().second))
        val apres = ReglesAgendaPartagees.recues(magasinLui.lire())
        assertTrue(apres.isEmpty())
        assertTrue(ReglesAgendaPartagees.aCopier(ReglagesAgenda(copieTelephone = true), false, emptyList(), apres, ZoneOffset.UTC).isEmpty())
    }

    @Test
    fun `regles prevues recues, bornees`() {
        val recu = ContenuClair.ResumeCycle(
            reglesPrevues = listOf(
                ContenuClair.PeriodeRegles(100, 104),
                ContenuClair.PeriodeRegles(140, 120),
                ContenuClair.PeriodeRegles(150, 190),
            ) + List(10) { ContenuClair.PeriodeRegles(200L + it * 28, 204L + it * 28) },
        ).versDomaine()
        assertEquals(PeriodePartagee(100, 104), recu.reglesPrevues.first())
        assertEquals(6, recu.reglesPrevues.size)
        val resume = ResumeCycle(reglesPrevues = listOf(PeriodePartagee(100, 104)))
        assertEquals(resume, resume.versProtocole().versDomaine())
    }
}
