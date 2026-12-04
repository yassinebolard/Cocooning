# Moteur de transcription des notes vocales : whisper.cpp (MIT), compilé avec l'appli.
# Les sources sont téléchargées à la compilation, à la version et au SHA-256 de
# core/transcription/transcription.properties, transmis par build.gradle.kts.
cmake_minimum_required(VERSION 3.22.1)
project(cocooning_transcription C CXX)

if (NOT WHISPER_URL OR NOT WHISPER_SHA256)
    message(FATAL_ERROR "WHISPER_URL et WHISPER_SHA256 sont fournis par build.gradle.kts")
endif ()

# Le calcul de Whisper est 5 à 10 fois plus lent sans optimisation : même dans l'APK de debug,
# whisper.cpp, ggml et le pont JNI sont compilés en -O3 (mesuré le 04/12 : 20 s pour 10 s de son).
if (CMAKE_BUILD_TYPE STREQUAL "Debug")
    set(CMAKE_C_FLAGS_DEBUG "-O3 -DNDEBUG")
    set(CMAKE_CXX_FLAGS_DEBUG "-O3 -DNDEBUG")
endif ()

include(FetchContent)

set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(WHISPER_CURL OFF CACHE BOOL "" FORCE)
set(WHISPER_SDL2 OFF CACHE BOOL "" FORCE)
# Pas d'OpenMP : ggml garde son propre groupe de fils, rien de plus à embarquer.
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
# Code générique (pas celui du PC qui compile).
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
if (ANDROID_ABI STREQUAL "arm64-v8a")
    # ARMv8.2 avec demi-précision et produit scalaire (dotprod, produits du modèle quantifié) :
    # S25+, OPPO Reno 8 Lite, Fairphone 5. WhisperLocal vérifie ces instructions avant de
    # charger la bibliothèque.
    set(GGML_CPU_ARM_ARCH "armv8.2-a+fp16+dotprod" CACHE STRING "" FORCE)
endif ()

FetchContent_Declare(
    whisper
    URL ${WHISPER_URL}
    URL_HASH SHA256=${WHISPER_SHA256}
)
FetchContent_MakeAvailable(whisper)

add_library(cocooning_whisper SHARED whisper_jni.cpp)
target_compile_options(cocooning_whisper PRIVATE -O3 -fvisibility=hidden)
target_link_libraries(cocooning_whisper PRIVATE whisper android log)
# Pages de 16 Ko (Android 15 et plus).
target_link_options(cocooning_whisper PRIVATE "-Wl,-z,max-page-size=16384")
