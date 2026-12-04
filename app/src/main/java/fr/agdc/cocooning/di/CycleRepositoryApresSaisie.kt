package fr.agdc.cocooning.di

import fr.agdc.cocooning.core.cycle.domaine.ConfigurationInitiale
import fr.agdc.cocooning.core.cycle.domaine.ParametresCycle
import fr.agdc.cocooning.core.cycle.domaine.PauseSuivi
import fr.agdc.cocooning.core.cycle.donnees.CycleRepository
import fr.agdc.cocooning.core.cycle.donnees.ResultatSaisie
import java.time.LocalDate

/** Le dépôt du cycle, qui appelle [apres] après chaque saisie enregistrée (pour le résumé partagé). */
class CycleRepositoryApresSaisie(
    private val depot: CycleRepository,
    private val apres: () -> Unit,
) : CycleRepository by depot {
    private fun ResultatSaisie.suivi() = also { if (it is ResultatSaisie.Enregistree) apres() }

    override suspend fun configurer(configuration: ConfigurationInitiale, aujourdhui: LocalDate) =
        depot.configurer(configuration, aujourdhui).suivi()

    override suspend fun basculerRegles(aujourdhui: LocalDate) = depot.basculerRegles(aujourdhui).suivi()

    override suspend fun corrigerDebut(cycleId: Long, debut: LocalDate, aujourdhui: LocalDate) =
        depot.corrigerDebut(cycleId, debut, aujourdhui).suivi()

    override suspend fun corrigerFin(cycleId: Long, fin: LocalDate?, aujourdhui: LocalDate) =
        depot.corrigerFin(cycleId, fin, aujourdhui).suivi()

    override suspend fun corriger(cycleId: Long, debut: LocalDate, fin: LocalDate?, aujourdhui: LocalDate) =
        depot.corriger(cycleId, debut, fin, aujourdhui).suivi()

    override suspend fun ajouter(debut: LocalDate, fin: LocalDate?, aujourdhui: LocalDate) =
        depot.ajouter(debut, fin, aujourdhui).suivi()

    override suspend fun supprimer(cycleId: Long) = depot.supprimer(cycleId).suivi()

    override suspend fun enregistrerParametres(parametres: ParametresCycle) = depot.enregistrerParametres(parametres).suivi()

    override suspend fun changerPause(pause: PauseSuivi?) = depot.changerPause(pause).suivi()

    override suspend fun changerProjetBebe(actif: Boolean) = depot.changerProjetBebe(actif).suivi()
}
