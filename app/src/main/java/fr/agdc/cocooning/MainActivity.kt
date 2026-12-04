package fr.agdc.cocooning

import android.content.ComponentName
import android.content.Intent
import fr.agdc.cocooning.feature.notes.CreationRapide
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.agdc.cocooning.core.cycle.rappel.RappelQuestionnaire
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.feature.sos.CanauxSos
import fr.agdc.cocooning.feature.verrou.EcranVerrouRoute
import fr.agdc.cocooning.feature.verrou.GardienVerrou
import fr.agdc.cocooning.ui.RacineCocooning
import fr.agdc.cocooning.ui.SosDuVerrou

class MainActivity : ComponentActivity() {
    private val conteneur get() = (application as CocooningApplication).conteneur

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Barres système transparentes ; leurs icônes suivent le thème clair ou sombre du système.
        enableEdgeToEdge()
        val conteneur = conteneur
        // Verrou de l'appli (EF-CPT-07) : seulement cet écran. Les écrans du S.O.S sont d'autres activités.
        GardienVerrou.attacher(this, conteneur.verrou)
        lireDemande(intent)
        setContent {
            CocooningTheme {
                val verrou by conteneur.verrou.etat.collectAsStateWithLifecycle()
                // L'appli sort de la composition pendant le verrou (rien dessous, ni fenêtre ouverte, ni
                // lecture par TalkBack) ; son état est gardé ici et revient tel quel à l'ouverture.
                val etats = rememberSaveableStateHolder()
                when {
                    !verrou.charge -> Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {}
                    verrou.verrouille -> EcranVerrouRoute(conteneur.verrou, sos = { SosDuVerrou(conteneur) })
                    else -> etats.SaveableStateProvider(CLE_APPLI) {
                        RacineCocooning(conteneur, onRedemarrer = ::redemarrer)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        lireDemande(intent)
    }

    /** Notification du rappel du questionnaire : l'appli l'ouvre (après le verrou, s'il est actif). */
    private fun lireDemande(intent: Intent?) {
        // Un fichier .ics ouvert depuis une autre appli (EF-CAL-07) : rien n'est ajouté sans l'aperçu.
        if (intent?.action == Intent.ACTION_VIEW && intent.data != null) {
            conteneur.ouvrirIcs.value = intent.data.toString()
            intent.data = null
        }
        if (intent?.getStringExtra(RappelQuestionnaire.EXTRA_OUVRIR) == RappelQuestionnaire.OUVRIR_QUESTIONNAIRE) {
            intent.removeExtra(RappelQuestionnaire.EXTRA_OUVRIR)
            conteneur.ouvrirQuestionnaire.value = true
        }
        // Raccourcis de l'icône (res/xml/raccourcis.xml).
        when (intent?.getStringExtra(EXTRA_NOUVELLE_NOTE)) {
            "note" -> conteneur.creationRapideNote.value = CreationRapide.Note
            "liste" -> conteneur.creationRapideNote.value = CreationRapide.Liste
            else -> return
        }
        intent.removeExtra(EXTRA_NOUVELLE_NOTE)
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        conteneur.verrou.interaction()
    }

    override fun onResume() {
        super.onResume()
        // L'accès Ne pas déranger vient peut-être d'être accordé : le canal d'alerte est recréé pour le passer (ADR 0001).
        CanauxSos.verifier(this)
    }

    /**
     * Relance l'appli dans un nouveau processus, après une restauration : Room et les préférences
     * doivent rouvrir les fichiers remis en place.
     */
    private fun redemarrer() {
        startActivity(Intent.makeRestartActivityTask(ComponentName(this, MainActivity::class.java)))
        Runtime.getRuntime().exit(0)
    }

    private companion object {
        const val CLE_APPLI = "appli"
        const val EXTRA_NOUVELLE_NOTE = "fr.agdc.cocooning.NOUVELLE_NOTE"
    }
}
