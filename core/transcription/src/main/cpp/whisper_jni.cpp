// Pont JNI entre WhisperLocal (Kotlin) et whisper.cpp. Tout se passe en mémoire, sur le
// téléphone : le modèle est lu dans les ressources de l'APK, le son arrive déjà décodé.
#include <jni.h>
#include <android/asset_manager.h>
#include <android/asset_manager_jni.h>
#include <android/log.h>
#include <atomic>
#include <string>
#include "whisper.h"

#define ETIQUETTE "CocooningWhisper"

namespace {

std::atomic<bool> arret{false};

size_t lire(void *ctx, void *sortie, size_t taille) {
    int lu = AAsset_read(static_cast<AAsset *>(ctx), sortie, taille);
    return lu > 0 ? static_cast<size_t>(lu) : 0;
}

bool fin(void *ctx) {
    return AAsset_getRemainingLength64(static_cast<AAsset *>(ctx)) <= 0;
}

void fermer(void *ctx) {
    AAsset_close(static_cast<AAsset *>(ctx));
}

bool interrompre(void *) {
    return arret.load();
}

// Les journaux de whisper.cpp contiennent parfois le texte reconnu : rien n'est écrit.
void silence(enum ggml_log_level, const char *, void *) {}

}  // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_fr_agdc_cocooning_core_transcription_WhisperNatif_ouvrir(
        JNIEnv *env, jclass, jobject gestionnaire, jstring cheminModele) {
    whisper_log_set(silence, nullptr);
    AAssetManager *ressources = AAssetManager_fromJava(env, gestionnaire);
    const char *chemin = env->GetStringUTFChars(cheminModele, nullptr);
    AAsset *modele = AAssetManager_open(ressources, chemin, AASSET_MODE_STREAMING);
    env->ReleaseStringUTFChars(cheminModele, chemin);
    if (modele == nullptr) {
        __android_log_print(ANDROID_LOG_WARN, ETIQUETTE, "Modèle absent de l'APK");
        return 0;
    }
    whisper_model_loader chargeur = {modele, lire, fin, fermer};
    whisper_context_params cparams = whisper_context_default_params();
    cparams.use_gpu = false;
    cparams.flash_attn = true;
    whisper_context *ctx = whisper_init_with_params(&chargeur, cparams);
    if (ctx == nullptr) {
        __android_log_print(ANDROID_LOG_WARN, ETIQUETTE, "Modèle illisible");
    }
    return reinterpret_cast<jlong>(ctx);
}

extern "C" JNIEXPORT void JNICALL
Java_fr_agdc_cocooning_core_transcription_WhisperNatif_liberer(JNIEnv *, jclass, jlong contexte) {
    if (contexte != 0) whisper_free(reinterpret_cast<whisper_context *>(contexte));
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_fr_agdc_cocooning_core_transcription_WhisperNatif_transcrire(
        JNIEnv *env, jclass, jlong contexte, jfloatArray son, jstring langue, jstring consigne, jint fils) {
    arret.store(false);
    auto *ctx = reinterpret_cast<whisper_context *>(contexte);
    if (ctx == nullptr) return nullptr;

    const char *code = env->GetStringUTFChars(langue, nullptr);
    std::string codeLangue(code);
    env->ReleaseStringUTFChars(langue, code);
    const char *debut = env->GetStringUTFChars(consigne, nullptr);
    std::string texteConsigne(debut);
    env->ReleaseStringUTFChars(consigne, debut);

    // Recherche en faisceau (choix du 04/12) : 5 phrases candidates comparées au lieu d'une,
    // plus juste sur les mots ambigus, environ 30 à 50 % plus lent que le décodage glouton.
    whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_BEAM_SEARCH);
    params.beam_search.beam_size = 5;
    params.n_threads = fils;
    params.language = codeLangue.c_str();
    params.detect_language = false;
    params.translate = false;
    params.no_context = true;
    params.no_timestamps = true;
    params.single_segment = false;
    params.print_special = false;
    params.print_progress = false;
    params.print_realtime = false;
    params.print_timestamps = false;
    params.suppress_blank = true;
    params.suppress_nst = true;
    params.abort_callback = interrompre;
    // Texte « déjà entendu » : donne le style attendu (français, ponctuation, chiffres).
    params.initial_prompt = texteConsigne.empty() ? nullptr : texteConsigne.c_str();

    jsize nombre = env->GetArrayLength(son);
    jfloat *echantillons = env->GetFloatArrayElements(son, nullptr);
    int resultat = whisper_full(ctx, params, echantillons, nombre);
    env->ReleaseFloatArrayElements(son, echantillons, JNI_ABORT);
    if (resultat != 0) return nullptr;

    std::string tout;
    int segments = whisper_full_n_segments(ctx);
    for (int i = 0; i < segments; ++i) {
        tout += whisper_full_get_segment_text(ctx, i);
    }
    // Octets UTF-8 bruts : Kotlin les décode en remplaçant une éventuelle coupure invalide.
    jbyteArray texte = env->NewByteArray(static_cast<jsize>(tout.size()));
    if (texte != nullptr) {
        env->SetByteArrayRegion(texte, 0, static_cast<jsize>(tout.size()),
                                reinterpret_cast<const jbyte *>(tout.data()));
    }
    return texte;
}

extern "C" JNIEXPORT void JNICALL
Java_fr_agdc_cocooning_core_transcription_WhisperNatif_interrompre(JNIEnv *, jclass) {
    arret.store(true);
}
