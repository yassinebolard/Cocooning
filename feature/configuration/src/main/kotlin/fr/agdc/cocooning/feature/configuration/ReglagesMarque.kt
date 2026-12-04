package fr.agdc.cocooning.feature.configuration

/*
 * Les réglages propres à chaque fabricant pour que le S.O.S sonne et s'affiche (ADR 0001, point 4).
 * Seulement ce que les vérifications lisibles ([VerificationSos]) ne couvrent pas : la dérogation
 * batterie d'Android ne règle ni le démarrage auto, ni le verrou dans les récentes, ni les
 * exceptions du Ne pas déranger.
 * One UI n'a ici aucune ligne (décision de la MOA du 03/12/2026, ADR 0001) : « Non restreinte »
 * couvre la batterie, le canal d'alerte passe le Ne pas déranger dès que l'accès est donné, et
 * les Alarmes sont autorisées par défaut ; l'essai TEST en reste la preuve.
 * Android ne laisse pas l'appli les lire : l'utilisateur les coche lui-même, et l'essai TEST en
 * reste la seule preuve. Les chemins des menus viennent de la documentation publique et de
 * dontkillmyapp.com ; ceux d'OPPO sont à confirmer sur le téléphone de Alex (docs/prototype-sos.md).
 *
 * Tout ici est pur Kotlin, sans Android : la détection et le catalogue se testent sur la JVM.
 */

/** Les familles de surcouches qui demandent des réglages en plus. */
enum class FamilleTelephone {
    /** One UI : aucun réglage en plus, les vérifications lisibles et l'essai TEST suffisent. */
    Samsung,

    /** ColorOS : OPPO, OnePlus (OxygenOS 12 et plus) et realme (realme UI). */
    Oppo,

    /** MIUI et HyperOS : Xiaomi, Redmi, POCO. */
    Xiaomi,

    /** EMUI et MagicOS : Huawei, Honor. */
    Huawei,

    /** Funtouch OS et OriginOS : vivo, iQOO. */
    Vivo,

    /** Pixel, Fairphone, /e/OS et Android d'origine : seulement les exceptions Ne pas déranger. */
    Autre,
}

/** La marque du téléphone, avec le nom qu'on montre (« Réglages OnePlus »). */
data class MarqueTelephone(val famille: FamilleTelephone, val nom: String) {
    companion object {
        val Autre = MarqueTelephone(FamilleTelephone.Autre, "Android")

        /** À partir de `Build.MANUFACTURER` et `Build.BRAND`, qui varient en casse selon les fabricants. */
        fun depuis(fabricant: String?, marque: String?): MarqueTelephone {
            val noms = listOfNotNull(fabricant, marque).map { it.trim().lowercase() }
            fun un(vararg cles: String) = noms.any { it in cles }
            return when {
                un("samsung") -> MarqueTelephone(FamilleTelephone.Samsung, "Samsung")
                un("oneplus") -> MarqueTelephone(FamilleTelephone.Oppo, "OnePlus")
                un("realme") -> MarqueTelephone(FamilleTelephone.Oppo, "realme")
                un("oppo") -> MarqueTelephone(FamilleTelephone.Oppo, "OPPO")
                un("xiaomi", "redmi", "poco") -> MarqueTelephone(FamilleTelephone.Xiaomi, "Xiaomi")
                un("honor") -> MarqueTelephone(FamilleTelephone.Huawei, "Honor")
                un("huawei") -> MarqueTelephone(FamilleTelephone.Huawei, "Huawei")
                un("vivo", "iqoo") -> MarqueTelephone(FamilleTelephone.Vivo, "vivo")
                else -> Autre
            }
        }
    }
}

/** L'icône d'une ligne, traduite en image par l'écran. */
enum class IconeReglage { Batterie, Demarrage, Cloche, Alarme, Cadenas, Ecran }

/**
 * Un écran de réglages à essayer, du plus précis au plus large. Les écrans des fabricants changent
 * d'une version à l'autre : l'écran suivant est essayé quand l'un manque ou refuse de s'ouvrir.
 */
sealed interface CibleReglage {
    /** Écran d'un fabricant, désigné par son paquet et sa classe ; [extraPaquet] reçoit le nom de Cocooning. */
    data class Composant(val paquet: String, val classe: String, val extraPaquet: String? = null) : CibleReglage

    /** Action publique d'Android ; [avecPaquet] ajoute `package:` de Cocooning. */
    data class Action(val action: String, val avecPaquet: Boolean = false) : CibleReglage

    /** Les notifications de Cocooning. */
    data object Notifications : CibleReglage

    /** La fiche de Cocooning dans les réglages, toujours là : le dernier recours. */
    data object FicheAppli : CibleReglage
}

/**
 * Une ligne de l'assistant.
 *
 * @param id stable : c'est la clé de la case cochée sur ce téléphone.
 * @param libelle 1 à 4 mots.
 * @param etapes le chemin dans les menus, une étape par paragraphe de l'aide.
 * @param cibles vides quand aucun écran n'existe (verrouiller l'appli dans les récentes).
 */
data class ReglageMarque(
    val id: String,
    val libelle: String,
    val icone: IconeReglage,
    val etapes: List<String>,
    val cibles: List<CibleReglage>,
)

object CatalogueReglagesMarque {
    private const val ZEN_PRIORITE = "android.settings.ZEN_MODE_PRIORITY_SETTINGS"
    private const val ZEN = "android.settings.ZEN_MODE_SETTINGS"
    private const val SON = "android.settings.SOUND_SETTINGS"

    private val cheminsNePasDeranger = listOf(
        CibleReglage.Action(ZEN_PRIORITE),
        CibleReglage.Action(ZEN),
        CibleReglage.Action(SON),
    )

    /**
     * Ce que la marque demande, dans l'ordre de l'écran : les réglages du fabricant, puis le Ne pas
     * déranger. Vide sur Samsung : la section ne s'affiche pas.
     */
    fun pour(marque: MarqueTelephone): List<ReglageMarque> =
        if (marque.famille == FamilleTelephone.Samsung) emptyList() else propres(marque.famille) + nePasDeranger(marque.famille)

    private fun propres(famille: FamilleTelephone): List<ReglageMarque> = when (famille) {
        FamilleTelephone.Oppo -> listOf(
            ReglageMarque(
                id = "oppo_demarrage_auto",
                libelle = "Démarrage auto",
                icone = IconeReglage.Demarrage,
                etapes = listOf(
                    "Démarrage automatique : active Cocooning.",
                    "Sinon : fiche de Cocooning > Utilisation de la batterie > « Autoriser le démarrage automatique ».",
                ),
                cibles = listOf(
                    CibleReglage.Composant("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"),
                    CibleReglage.Composant("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
                    CibleReglage.Composant("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"),
                    CibleReglage.FicheAppli,
                ),
            ),
            ReglageMarque(
                id = "oppo_arriere_plan",
                libelle = "Activité en arrière-plan",
                icone = IconeReglage.Batterie,
                etapes = listOf(
                    "Fiche de Cocooning > Utilisation de la batterie.",
                    "Active « Autoriser l'activité en arrière-plan ».",
                ),
                cibles = listOf(CibleReglage.FicheAppli),
            ),
            verrouRecentes(),
            ReglageMarque(
                id = "oppo_ecran_verrouille",
                libelle = "Écran verrouillé",
                icone = IconeReglage.Ecran,
                etapes = listOf(
                    "Notifications de Cocooning.",
                    "Active l'écran verrouillé et les bannières.",
                ),
                cibles = listOf(CibleReglage.Notifications, CibleReglage.FicheAppli),
            ),
        )
        FamilleTelephone.Xiaomi -> listOf(
            ReglageMarque(
                id = "xiaomi_demarrage_auto",
                libelle = "Démarrage auto",
                icone = IconeReglage.Demarrage,
                etapes = listOf(
                    "Sécurité > Autorisations > Démarrage automatique.",
                    "Active Cocooning.",
                ),
                cibles = listOf(
                    CibleReglage.Composant("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
                    CibleReglage.FicheAppli,
                ),
            ),
            ReglageMarque(
                id = "xiaomi_batterie",
                libelle = "Batterie sans restriction",
                icone = IconeReglage.Batterie,
                etapes = listOf(
                    "Fiche de Cocooning > Économiseur de batterie.",
                    "Choisis « Aucune restriction ».",
                ),
                cibles = listOf(
                    CibleReglage.Composant("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity", extraPaquet = "package_name"),
                    CibleReglage.FicheAppli,
                ),
            ),
            ReglageMarque(
                id = "xiaomi_ecran_verrouille",
                libelle = "Écran verrouillé",
                icone = IconeReglage.Ecran,
                etapes = listOf(
                    "Fiche de Cocooning > Autres autorisations.",
                    "Autorise « Afficher sur l'écran de verrouillage ».",
                    "Autorise « Fenêtres en arrière-plan ».",
                ),
                cibles = listOf(
                    CibleReglage.Composant("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity", extraPaquet = "extra_pkgname"),
                    CibleReglage.FicheAppli,
                ),
            ),
            verrouRecentes(),
        )
        FamilleTelephone.Huawei -> listOf(
            ReglageMarque(
                id = "huawei_lancement",
                libelle = "Lancement d'applis",
                icone = IconeReglage.Demarrage,
                etapes = listOf(
                    "Batterie > Lancement d'applis.",
                    "Cocooning : gestion manuelle, les trois interrupteurs activés.",
                ),
                cibles = listOf(
                    CibleReglage.Composant("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
                    CibleReglage.Composant("com.hihonor.systemmanager", "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
                    CibleReglage.Composant("com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity"),
                    CibleReglage.FicheAppli,
                ),
            ),
            verrouRecentes(),
        )
        FamilleTelephone.Vivo -> listOf(
            ReglageMarque(
                id = "vivo_arriere_plan",
                libelle = "Activité en arrière-plan",
                icone = IconeReglage.Batterie,
                etapes = listOf(
                    "Batterie > Consommation élevée en arrière-plan.",
                    "Active Cocooning.",
                ),
                cibles = listOf(
                    CibleReglage.Composant("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
                    CibleReglage.Composant("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"),
                    CibleReglage.FicheAppli,
                ),
            ),
            verrouRecentes(),
        )
        // One UI : « Non restreinte » (vérification Batterie) suffit. Ces applis ne sont jamais mises
        // en veille et Samsung les masque de la liste « Applis jamais en veille ».
        FamilleTelephone.Samsung, FamilleTelephone.Autre -> emptyList()
    }

    /** Sans écran à ouvrir : le geste se fait dans les applis récentes. */
    private fun verrouRecentes() = ReglageMarque(
        id = "verrou_recentes",
        libelle = "Verrouillée dans les récentes",
        icone = IconeReglage.Cadenas,
        etapes = listOf(
            "Ouvre les applis récentes.",
            "Appuie longuement sur Cocooning, ou sur son menu, puis Verrouiller.",
        ),
        cibles = emptyList(),
    )

    /**
     * Les deux exceptions que l'ADR 0001 exige, même quand le téléphone laisse Cocooning lever le
     * Ne pas déranger (option A en bonus) : sans elles, le silence total gagne. Sauf sur Samsung.
     */
    private fun nePasDeranger(famille: FamilleTelephone): List<ReglageMarque> {
        val ouvrir = when (famille) {
            FamilleTelephone.Oppo -> "Notifications et barre d'état > Ne pas déranger."
            FamilleTelephone.Autre -> "Modes > Ne pas déranger, ou Son > Ne pas déranger."
            else -> "Son ou Notifications > Ne pas déranger."
        }
        return listOf(
            ReglageMarque(
                id = "dnd_cocooning",
                libelle = "Cocooning autorisé",
                icone = IconeReglage.Cloche,
                etapes = listOf(ouvrir, "Applis : ajoute Cocooning."),
                cibles = cheminsNePasDeranger,
            ),
            ReglageMarque(
                id = "dnd_alarmes",
                libelle = "Alarmes autorisées",
                icone = IconeReglage.Alarme,
                etapes = listOf(ouvrir, "Alarmes et autres interruptions : active Alarmes."),
                cibles = cheminsNePasDeranger,
            ),
        )
    }
}
