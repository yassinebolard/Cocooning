package fr.agdc.cocooning.feature.configuration

import android.content.Intent
import fr.agdc.cocooning.core.profil.AlertesCycle
import fr.agdc.cocooning.core.profil.EtapeConfiguration
import fr.agdc.cocooning.core.profil.EtatConfiguration
import fr.agdc.cocooning.core.profil.EtatProfils
import fr.agdc.cocooning.core.profil.MagasinProfilsMemoire
import fr.agdc.cocooning.core.profil.Profil
import fr.agdc.cocooning.core.profil.ReglagesNotifications
import fr.agdc.cocooning.core.profil.ReglagesPartageCycle
import fr.agdc.cocooning.core.profil.Sexe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConfigurationGuideeViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun avant() = Dispatchers.setMain(dispatcher)

    @After fun apres() = Dispatchers.resetMain()

    private class FauxVerificateur(
        var manquantes: Set<VerificationSos>,
        override val marque: MarqueTelephone = MarqueTelephone.Autre,
    ) : VerificateurSos {
        val faits = mutableSetOf<String>()
        override val applicables = VerificationSos.entries
        override fun manquantes() = manquantes
        override fun reglage(verification: VerificationSos): Intent? = null
        override fun confirmes(): Set<String> = faits.toSet()
        override fun confirmer(id: String, fait: Boolean) {
            if (fait) faits += id else faits -= id
        }
    }

    private val myla = Profil("Myla", Sexe.Femme)
    private val yassine = Profil("Yassine", Sexe.Homme)

    private fun TestScope.creer(
        etat: EtatProfils = EtatProfils(moi = myla, autres = mapOf("y" to yassine)),
        sauvegarde: Boolean = false,
        depuisDebut: Boolean = false,
        apresParcours: Boolean = false,
        sos: Set<VerificationSos> = setOf(VerificationSos.Batterie),
    ): Pair<ConfigurationGuideeViewModel, MagasinProfilsMemoire> {
        val profils = MagasinProfilsMemoire(etat)
        val dependances = DependancesConfiguration(profils, MutableStateFlow(sauvegarde), FauxVerificateur(sos), backgroundScope)
        val vm = ConfigurationGuideeViewModel(dependances, depuisDebut, apresParcours)
        advanceUntilIdle()
        return vm to profils
    }

    @Test
    fun `continuer sans rien toucher mene au recapitulatif avec les valeurs par defaut, EF-ONB-11`() = runTest(dispatcher) {
        val (vm, profils) = creer()
        assertEquals(EtapeConfiguration.Notifications, vm.etat.value.ecran)
        assertEquals(1, vm.etat.value.numero)
        assertEquals(5, vm.etat.value.total)
        repeat(5) {
            vm.continuer()
            advanceUntilIdle()
        }
        assertTrue(vm.etat.value.recapitulatif)
        val lu = profils.lire()
        assertEquals(ReglagesNotifications(), lu.notifications)
        assertEquals(ReglagesPartageCycle(), lu.partageCycle)
        assertEquals(5, lu.configuration!!.faites.size)
    }

    @Test
    fun `un homme a les alertes a la place du partage (EF-ONB-12)`() = runTest(dispatcher) {
        val (vm, _) = creer(EtatProfils(moi = yassine, autres = mapOf("m" to myla)))
        assertEquals(
            listOf(EtapeConfiguration.Notifications, EtapeConfiguration.AlertesCycle, EtapeConfiguration.Sos, EtapeConfiguration.Verrou, EtapeConfiguration.Sauvegarde),
            vm.etat.value.etapes,
        )
    }

    @Test
    fun `sauvegarde deja faite donne 4 etapes`() = runTest(dispatcher) {
        val (vm, _) = creer(sauvegarde = true)
        assertEquals(4, vm.etat.value.total)
    }

    @Test
    fun `couper les notes de l'humeur est enregistre au meme endroit que les Reglages (EF-ONB-13)`() = runTest(dispatcher) {
        val (vm, profils) = creer()
        vm.notifierHumeur(false)
        advanceUntilIdle()
        assertFalse(profils.lire().notifications.humeur)
        assertTrue(profils.lire().notifications.messages)
        assertFalse(vm.etat.value.notifications.humeur)
    }

    @Test
    fun `plus tard a l'etape 2 garde les choix et laisse 3 etapes pour la carte, EF-ONB-17`() = runTest(dispatcher) {
        val (vm, profils) = creer()
        vm.continuer()
        advanceUntilIdle()
        vm.plusTard()
        advanceUntilIdle()
        assertEquals(FinConfiguration.PlusTard, vm.etat.value.fin)
        val config = profils.lire().configuration!!
        assertFalse(config.ouverte)
        assertEquals(setOf(EtapeConfiguration.Notifications.name), config.faites)

        // Reprise depuis la carte : la première étape non faite.
        val (reprise, _) = creer(profils.lire())
        assertEquals(EtapeConfiguration.PartageCycle, reprise.etat.value.ecran)
    }

    @Test
    fun `appli fermee a l etape 3, elle reprend a l'etape 3`() = runTest(dispatcher) {
        val etat = EtatProfils(
            moi = myla,
            autres = mapOf("y" to yassine),
            configuration = EtatConfiguration(faites = setOf("Notifications"), ouverte = true, etape = "Sos"),
        )
        val (vm, _) = creer(etat)
        assertEquals(EtapeConfiguration.Sos, vm.etat.value.ecran)
        assertEquals(3, vm.etat.value.numero)
    }

    @Test
    fun `modifier depuis le recapitulatif y ramene (EF-ONB-18)`() = runTest(dispatcher) {
        val (vm, _) = creer(sauvegarde = true)
        repeat(4) {
            vm.continuer()
            advanceUntilIdle()
        }
        assertTrue(vm.etat.value.recapitulatif)
        vm.modifier(EtapeConfiguration.Notifications)
        advanceUntilIdle()
        assertEquals(EtapeConfiguration.Notifications, vm.etat.value.ecran)
        assertTrue(vm.etat.value.depuisRecap)
        vm.continuer()
        advanceUntilIdle()
        assertTrue(vm.etat.value.recapitulatif)
        assertFalse(vm.etat.value.depuisRecap)
    }

    @Test
    fun `retour revient a l'etape precedente, pas avant la premiere`() = runTest(dispatcher) {
        val (vm, _) = creer()
        assertFalse(vm.retour())
        vm.continuer()
        advanceUntilIdle()
        assertTrue(vm.retour())
        assertEquals(EtapeConfiguration.Notifications, vm.etat.value.ecran)
    }

    @Test
    fun `terminer apres le parcours propose le cycle a une femme seulement`() = runTest(dispatcher) {
        val (vm, profils) = creer(apresParcours = true)
        assertTrue(vm.etat.value.proposerCycle)
        vm.terminer(ouvrirCycle = true)
        advanceUntilIdle()
        assertEquals(FinConfiguration.Terminee(ouvrirCycle = true), vm.etat.value.fin)
        assertTrue(profils.lire().configuration!!.terminee)

        val (lui, _) = creer(EtatProfils(moi = yassine, autres = mapOf("m" to myla)), apresParcours = true)
        assertFalse(lui.etat.value.proposerCycle)
        lui.terminer(ouvrirCycle = true)
        advanceUntilIdle()
        assertEquals(FinConfiguration.Terminee(ouvrirCycle = false), lui.etat.value.fin)
    }

    @Test
    fun `l'etat du S O S est relu au retour d'Android (EF-ONB-16)`() = runTest(dispatcher) {
        val profils = MagasinProfilsMemoire(EtatProfils(moi = myla))
        val verificateur = FauxVerificateur(setOf(VerificationSos.Batterie))
        val vm = ConfigurationGuideeViewModel(
            DependancesConfiguration(profils, MutableStateFlow(false), verificateur, backgroundScope),
            depuisDebut = false,
            apresParcours = false,
        )
        advanceUntilIdle()
        assertEquals(setOf(VerificationSos.Batterie), vm.etat.value.sosManquantes)
        verificateur.manquantes = emptySet()
        vm.relireSos()
        assertTrue(vm.etat.value.sosManquantes.isEmpty())
    }

    @Test
    fun `les reglages du fabricant coches sortent du compte du S O S`() = runTest(dispatcher) {
        val profils = MagasinProfilsMemoire(EtatProfils(moi = myla))
        val oppo = MarqueTelephone.depuis("OPPO", "OPPO")
        val verificateur = FauxVerificateur(emptySet(), oppo)
        val vm = ConfigurationGuideeViewModel(
            DependancesConfiguration(profils, MutableStateFlow(false), verificateur, backgroundScope),
            depuisDebut = false,
            apresParcours = false,
        )
        advanceUntilIdle()
        val total = CatalogueReglagesMarque.pour(oppo).size
        assertEquals(total, vm.etat.value.sosMarqueRestants)
        verificateur.confirmer("oppo_demarrage_auto", true)
        vm.relireSos()
        assertEquals(total - 1, vm.etat.value.sosMarqueRestants)
        verificateur.confirmer("oppo_demarrage_auto", false)
        vm.relireSos()
        assertEquals(total, vm.etat.value.sosMarqueRestants)
    }

    @Test
    fun `refaire depuis le debut repart de la premiere etape`() = runTest(dispatcher) {
        val etat = EtatProfils(moi = myla, configuration = EtatConfiguration(faites = setOf("Notifications", "PartageCycle"), terminee = true))
        val (vm, _) = creer(etat, depuisDebut = true)
        assertEquals(EtapeConfiguration.Notifications, vm.etat.value.ecran)
        assertTrue(vm.etat.value.faites.isEmpty())
        assertNull(vm.etat.value.fin)
    }
}

class TextesConfigurationTest {
    @Test
    fun `le recapitulatif parle en mots simples (EF-ONB-18)`() {
        assertEquals(
            "Yassine voit : ta phase et tes prochaines règles.",
            TextesConfiguration.partage(ReglagesPartageCycle(phase = true, regles = true), "Yassine"),
        )
        assertEquals("Yassine ne voit rien de ton cycle.", TextesConfiguration.partage(ReglagesPartageCycle(), "Yassine"))
        assertEquals("Quand sa phase change, et 2 jours avant ses règles", TextesConfiguration.alertes(AlertesCycle()))
        assertEquals("Aucune alerte", TextesConfiguration.alertes(AlertesCycle(changementPhase = false, joursAvantRegles = null)))
        assertEquals("Messages, calendrier", TextesConfiguration.notifications(ReglagesNotifications(humeur = false, notes = false)))
        assertEquals("Messages, humeur, calendrier, notes", TextesConfiguration.notifications(ReglagesNotifications()))
        assertEquals(
            "Aucune, sauf le S.O.S",
            TextesConfiguration.notifications(ReglagesNotifications(messages = false, humeur = false, calendrier = false, notes = false)),
        )
        assertEquals("Étape 2 sur 4, Notifications", TextesConfiguration.annonce(2, 4, EtapeConfiguration.Notifications))
    }
}
