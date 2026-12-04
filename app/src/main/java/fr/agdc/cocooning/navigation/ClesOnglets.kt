package fr.agdc.cocooning.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/*
 * Clés des onglets qui n'ont pas encore leur module. Chacune partira dans son module
 * `:feature:…` quand l'onglet sera écrit, comme `AccueilCle` dans `:feature:accueil`
 * `CycleCle` dans `:feature:cycle`, `NotesCle` dans `:feature:notes` et `CalendrierCle` dans
 * `:feature:calendrier`.
 */

@Serializable
data object MessagesCle : NavKey
