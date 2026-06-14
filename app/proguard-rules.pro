# PassPort — reglas R8/ProGuard para el build de RELEASE (minifyEnabled + shrinkResources).
#
# El núcleo (:passport-core) y varias dependencias resuelven símbolos POR NOMBRE en runtime
# (Gson por reflexión, LiteRT-LM/Vosk/JNA por JNI). Sin estas keep-rules, R8 los renombraría o
# eliminaría y la app crashearía en release (no en debug). Probar `:app:assembleRelease` y un
# arranque real (login, interpretar, push, voz) antes de publicar.

# --- Modelos del núcleo (conservación precautoria) ---
# El núcleo serializa con la API de árbol de Gson (JsonObject + addProperty), NO por reflexión de
# campos, así que R8 no rompería el (de)serializado actual. Se conservan por precaución ante un futuro
# uso de fromJson/@SerializedName; la regla de Gson realmente crítica es `-keep class com.google.gson.**`.
-keep class com.passport.core.model.** { *; }

# Gson: genéricos (TypeToken), anotaciones y metadatos que necesita la reflexión.
-keepattributes Signature, *Annotation*, EnclosingMethod, InnerClasses
-keep class com.google.gson.** { *; }
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken
-dontwarn com.google.gson.**

# --- LiteRT-LM (Gemma-3n on-device): puente JNI + reflexión ---
-keep class com.google.ai.edge.litertlm.** { *; }
-dontwarn com.google.ai.edge.litertlm.**

# --- Vosk (STT on-device): API JNI org.vosk.* ---
-keep class org.vosk.** { *; }
-keepclassmembers class org.vosk.** { *; }
-dontwarn org.vosk.**

# --- JNA (dependencia nativa de Vosk): mapea estructuras/funciones nativas por nombre ---
-keep class com.sun.jna.** { *; }
-keepclassmembers class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.** { *; }
-dontwarn com.sun.jna.**
-dontwarn java.awt.**

# --- OkHttp / Okio: avisos de plataformas/optionals no presentes en Android ---
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# --- Eliminar TODOS los Log.* del binario público de release ---
# Cierra el hallazgo "logging incondicional": aunque los Log.i ya están gateados por BuildConfig.DEBUG
# (false en release), esto garantiza que ninguna llamada a android.util.Log sobreviva al APK público.
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
    public static *** i(...);
    public static *** w(...);
    public static *** e(...);
    public static *** wtf(...);
}
