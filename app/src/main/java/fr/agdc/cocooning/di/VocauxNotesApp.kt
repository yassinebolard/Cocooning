package fr.agdc.cocooning.di

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import fr.agdc.cocooning.core.medias.EnregistreurVocal
import fr.agdc.cocooning.core.medias.LecteurMedias
import fr.agdc.cocooning.core.medias.MediaPrepare
import fr.agdc.cocooning.core.medias.PreparateurMedias
import fr.agdc.cocooning.core.medias.transcription.MoteurTranscription
import fr.agdc.cocooning.core.medias.transcription.TranscripteurVocal
import fr.agdc.cocooning.core.messagerie.domaine.EtatPieceJointe
import fr.agdc.cocooning.core.messagerie.domaine.IdConversation
import fr.agdc.cocooning.core.messagerie.domaine.IdMessage
import fr.agdc.cocooning.core.messagerie.domaine.TypeMedia
import fr.agdc.cocooning.core.messagerie.donnees.SourceTranscriptions
import fr.agdc.cocooning.core.notes.domaine.PieceJointe
import fr.agdc.cocooning.core.notes.medias.MediasNotes
import fr.agdc.cocooning.feature.notes.GardeNotes
import fr.agdc.cocooning.feature.notes.VocauxNotes
import fr.agdc.cocooning.feature.verrou.Verrou
import fr.agdc.cocooning.feature.verrou.domaine.ResultatSaisie
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import fr.agdc.cocooning.core.messagerie.domaine.PieceJointe as PieceMessagerie

/**
 * Vocaux des notes : enregistrés comme ceux de la messagerie (Opus, 15 minutes au plus),
 * chiffrés par leur propre clé dans le dossier des médias des notes, puis envoyés à la synchro.
 * La lecture déchiffre au fil de l'eau, rien n'est écrit en clair.
 *
 * Le texte du vocal est tiré sur ce téléphone par le même moteur que la messagerie, quand ce
 * téléphone le permet ; il voyage ensuite dans la note, chiffrée comme le reste.
 */
class VocauxNotesApp(
    private val context: Context,
    dossier: File,
    private val medias: MediasNotes,
    moteur: MoteurTranscription,
    private val transcriptionPossible: () -> Boolean,
    private val demanderSynchro: () -> Unit,
) : VocauxNotes {
    private val enregistreur = EnregistreurVocal(context)
    private val preparateur = PreparateurMedias(context, dossier)
    private val lecteurMedias = LecteurMedias(context, dossier)

    /** Textes attendus, par média : le transcripteur les range ici au lieu d'une base. */
    private val attendus = ConcurrentHashMap<IdMessage, CompletableDeferred<String?>>()

    private val transcripteur = TranscripteurVocal(
        dossier = dossier,
        moteur = moteur,
        source = object : SourceTranscriptions {
            override fun observer(conversation: IdConversation): Flow<Map<IdMessage, String>> = emptyFlow()
            override suspend fun enregistrer(id: IdMessage, texte: String, le: Instant) {
                attendus.remove(id)?.complete(texte)
            }
            override suspend fun effacer(id: IdMessage) = Unit
        },
        estDisponible = transcriptionPossible,
    )

    private val _lecture = MutableStateFlow<String?>(null)
    override val lecture: StateFlow<String?> = _lecture.asStateFlow()

    private var lecteur: ExoPlayer? = null

    override fun demarrer(): Boolean = enregistreur.demarrer()

    override fun niveau(): Float = enregistreur.niveau()

    override val duree: Long get() = enregistreur.duree

    override fun annuler() = enregistreur.annuler()

    override suspend fun terminer(): PieceJointe? {
        val (fichier, dureeMs) = enregistreur.arreter() ?: return null
        val p = (preparateur.preparerVocal(fichier, dureeMs) as? MediaPrepare.Pret)?.piece ?: return null
        medias.aEnvoyer(p.fichier)
        demanderSynchro()
        return PieceJointe(
            media = p.fichier,
            cle = Base64.getEncoder().encodeToString(p.cle),
            empreinte = p.empreinte.joinToString("") { "%02x".format(it) },
            type = p.mime,
            taille = p.taille,
            dureeMs = p.dureeMs,
        )
    }

    override suspend fun transcrire(piece: PieceJointe): String? {
        val possible = withContext(Dispatchers.Default) { runCatching(transcriptionPossible).getOrDefault(false) }
        if (!possible) return null
        val id = IdMessage(piece.media)
        val attente = CompletableDeferred<String?>()
        attendus[id] = attente
        return try {
            transcripteur.lancer(id, versMessagerie(piece)) { attente.complete(null) }
            attente.await()?.trim()?.takeIf { it.isNotEmpty() }
        } finally {
            attendus.remove(id)
        }
    }

    @OptIn(UnstableApi::class)
    override suspend fun lire(piece: PieceJointe) {
        arreter()
        _lecture.value = piece.media
        // Un vocal venu de l'autre téléphone est d'abord téléchargé.
        if (medias.disponible(piece) == null) {
            if (_lecture.value == piece.media) _lecture.value = null
            return
        }
        withContext(Dispatchers.Main) {
            // Arrêté pendant le téléchargement : on ne lance rien.
            if (_lecture.value != piece.media) return@withContext
            val joueur = lecteur ?: creerLecteur().also { lecteur = it }
            joueur.setMediaSource(lecteurMedias.sourceLecture(versMessagerie(piece)))
            joueur.prepare()
            joueur.play()
        }
    }

    override fun arreter() {
        _lecture.value = null
        lecteur?.let {
            it.stop()
            it.clearMediaItems()
        }
    }

    private fun creerLecteur() = ExoPlayer.Builder(context).build().apply {
        setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(),
            true,
        )
        addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) arreter()
            }

            override fun onPlayerError(error: PlaybackException) {
                // Vocal abîmé ou illisible : retour au repos, sans planter.
                arreter()
            }
        })
    }

    /** Le même vocal, décrit comme ceux de la messagerie, pour le lecteur et le transcripteur. */
    private fun versMessagerie(piece: PieceJointe) = PieceMessagerie(
        type = TypeMedia.Vocal,
        mime = piece.type,
        taille = piece.taille,
        cle = Base64.getDecoder().decode(piece.cle),
        empreinte = piece.empreinte.chunked(2).map { it.toInt(16).toByte() }.toByteArray(),
        fichier = piece.media,
        etat = EtatPieceJointe.Prete,
        dureeMs = piece.dureeMs ?: 0,
    )
}

/** Le code du verrou de l'appli ouvre les notes verrouillées. */
class GardeNotesApp(private val verrou: Verrou) : GardeNotes {
    override val disponible: Boolean get() = verrou.etat.value.reglages.temoinCode != null

    override suspend fun essayer(code: String): Boolean = verrou.essayerCode(code) == ResultatSaisie.Bon
}
