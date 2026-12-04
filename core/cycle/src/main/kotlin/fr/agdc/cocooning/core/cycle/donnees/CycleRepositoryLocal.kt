package fr.agdc.cocooning.core.cycle.donnees

import fr.agdc.cocooning.core.cycle.domaine.ConfigurationInitiale
import fr.agdc.cocooning.core.cycle.domaine.CycleSaisi
import fr.agdc.cocooning.core.cycle.domaine.ErreurSaisie
import fr.agdc.cocooning.core.cycle.domaine.OperationCycle
import fr.agdc.cocooning.core.cycle.domaine.ParametresCycle
import fr.agdc.cocooning.core.cycle.domaine.PauseSuivi
import fr.agdc.cocooning.core.cycle.domaine.SaisiesCycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

/** Dépôt du cycle sur le téléphone : valide chaque saisie puis l'écrit dans [source]. */
class CycleRepositoryLocal(private val source: SourceCycles) : CycleRepository {

    override fun historique(): Flow<List<CycleSaisi>> = source.observerCycles()

    override fun parametres(): Flow<ParametresCycle> = source.observerParametres().map { it ?: ParametresCycle() }

    override fun parametresDeclares(): Flow<ParametresCycle?> = source.observerParametres()

    override suspend fun configurer(configuration: ConfigurationInitiale, aujourdhui: LocalDate): ResultatSaisie =
        protege {
            val cycles = source.cycles()
            val erreur = SaisiesCycle.validerConfiguration(cycles, configuration, aujourdhui)
            if (erreur != null) return@protege ResultatSaisie.Refusee(erreur)
            source.enregistrerParametres(configuration.parametres.gardant(source.parametres()))
            configuration.dernieresRegles?.let { debut -> ajouterCycle(debut, configuration.finDernieresRegles) }
            ResultatSaisie.Enregistree(null)
        }

    override suspend fun corriger(cycleId: Long, debut: LocalDate, fin: LocalDate?, aujourdhui: LocalDate): ResultatSaisie =
        protege {
            val cycles = source.cycles()
            val erreur = SaisiesCycle.validerCorrection(cycles, cycleId, debut, fin, aujourdhui)
            if (erreur != null) {
                ResultatSaisie.Refusee(erreur)
            } else {
                source.modifier(CycleSaisi(cycleId, debut, fin))
                ResultatSaisie.Enregistree(null)
            }
        }

    override suspend fun ajouter(debut: LocalDate, fin: LocalDate?, aujourdhui: LocalDate): ResultatSaisie = protege {
        val erreur = SaisiesCycle.validerNouveauDebut(source.cycles(), debut, aujourdhui, fin)
        if (erreur != null) {
            ResultatSaisie.Refusee(erreur)
        } else {
            ajouterCycle(debut, fin)
            ResultatSaisie.Enregistree(null)
        }
    }

    private suspend fun ajouterCycle(debut: LocalDate, fin: LocalDate?) {
        val id = source.ajouter(debut)
        if (fin != null) source.modifier(CycleSaisi(id, debut, fin))
    }

    override suspend fun basculerRegles(aujourdhui: LocalDate): ResultatSaisie = protege {
        val cycles = source.cycles()
        val parametres = source.parametres() ?: ParametresCycle()
        when (val operation = SaisiesCycle.basculer(cycles, parametres, aujourdhui)) {
            is OperationCycle.Commencer -> {
                val erreur = SaisiesCycle.validerNouveauDebut(cycles, operation.debut, aujourdhui)
                if (erreur != null) {
                    ResultatSaisie.Refusee(erreur)
                } else {
                    source.ajouter(operation.debut)
                    ResultatSaisie.Enregistree(operation)
                }
            }
            is OperationCycle.Terminer -> {
                source.modifier(cycles.first { it.id == operation.cycleId }.copy(finRegles = operation.fin))
                ResultatSaisie.Enregistree(operation)
            }
            is OperationCycle.Rouvrir -> {
                source.modifier(cycles.first { it.id == operation.cycleId }.copy(finRegles = null))
                ResultatSaisie.Enregistree(operation)
            }
        }
    }

    override suspend fun corrigerDebut(cycleId: Long, debut: LocalDate, aujourdhui: LocalDate): ResultatSaisie =
        protege {
            val cycles = source.cycles()
            val erreur = SaisiesCycle.validerDebut(cycles, cycleId, debut, aujourdhui)
            if (erreur != null) {
                ResultatSaisie.Refusee(erreur)
            } else {
                source.modifier(cycles.first { it.id == cycleId }.copy(debut = debut))
                ResultatSaisie.Enregistree(null)
            }
        }

    override suspend fun corrigerFin(cycleId: Long, fin: LocalDate?, aujourdhui: LocalDate): ResultatSaisie =
        protege {
            val cycles = source.cycles()
            val erreur = SaisiesCycle.validerFin(cycles, cycleId, fin, aujourdhui)
            if (erreur != null) {
                ResultatSaisie.Refusee(erreur)
            } else {
                source.modifier(cycles.first { it.id == cycleId }.copy(finRegles = fin))
                ResultatSaisie.Enregistree(null)
            }
        }

    override suspend fun supprimer(cycleId: Long): ResultatSaisie = protege {
        if (source.cycles().none { it.id == cycleId }) {
            ResultatSaisie.Refusee(ErreurSaisie.CycleInconnu)
        } else {
            source.supprimer(cycleId)
            ResultatSaisie.Enregistree(null)
        }
    }

    override suspend fun enregistrerParametres(parametres: ParametresCycle): ResultatSaisie = protege {
        source.enregistrerParametres(parametres.gardant(source.parametres()))
        ResultatSaisie.Enregistree(null)
    }

    override suspend fun changerPause(pause: PauseSuivi?): ResultatSaisie = protege {
        source.enregistrerParametres((source.parametres() ?: ParametresCycle()).copy(pause = pause))
        ResultatSaisie.Enregistree(null)
    }

    override suspend fun changerProjetBebe(actif: Boolean): ResultatSaisie = protege {
        source.enregistrerParametres((source.parametres() ?: ParametresCycle()).copy(projetBebe = actif))
        ResultatSaisie.Enregistree(null)
    }

    /** Les réglages saisis à l'écran des durées ne touchent ni à la pause ni au projet bébé. */
    private fun ParametresCycle.gardant(avant: ParametresCycle?) =
        copy(pause = avant?.pause, projetBebe = avant?.projetBebe ?: false)

    /** Frontière d'erreur : une exception du stockage devient un [ResultatSaisie.Echec]. */
    private suspend fun protege(bloc: suspend () -> ResultatSaisie): ResultatSaisie = try {
        source.enTransaction { bloc() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        ResultatSaisie.Echec(e)
    }
}
