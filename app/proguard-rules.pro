# Règles R8 de la version release (revue MASVS, décision D5 : tout le code est obscurci).
# Les bibliothèques ci-dessous sont appelées depuis du code natif (JNI) ou par réflexion : leurs
# noms de classes et de méthodes ne doivent pas changer.

# Piles d'erreurs lisibles avec le fichier mapping.txt (build/outputs/mapping/release), sans
# révéler les noms d'origine dans l'APK.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# libsignal : la partie native appelle des classes Java par leur nom (ADR 0003).
-keep class org.signal.libsignal.** { *; }
-dontwarn org.signal.libsignal.**

# SQLCipher : chargé en natif, rappelle ses classes Java par leur nom (ENF-SEC-04).
-keep class net.zetetic.database.** { *; }
-dontwarn net.zetetic.database.**

# Bouncy Castle (Argon2id de la sauvegarde) : quelques classes chargées par nom.
-keep class org.bouncycastle.crypto.generators.Argon2BytesGenerator { *; }
-keep class org.bouncycastle.crypto.params.Argon2Parameters** { *; }
-dontwarn org.bouncycastle.**

# Ktor (client OkHttp, WebSocket) : classes facultatives jamais présentes sur Android.
-dontwarn io.ktor.**
-dontwarn org.slf4j.**
-dontwarn java.lang.management.**

# osmdroid et ZXing : rien de chargé par nom côté Cocooning, avertissements seulement.
-dontwarn org.osmdroid.**
-dontwarn com.google.zxing.**

# Composants déclarés dans les manifestes (activités, services, récepteurs, fournisseurs) :
# gardés par les règles qu'AGP tire des manifestes, rien à ajouter ici.
