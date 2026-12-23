# Add project specific ProGuard rules here.
# By default, the flags in this file are appended to flags specified
# in C:\Users\...\AppData\Local\Android\sdk/tools/proguard/proguard-android.txt

# R8 8.7.18 (AGP 8.7.3) generó bytecode inválido en PlayerScreen con más de 255
# registros: el verificador ART de Android 13 rechazó la clase con VerifyError al
# abrir el reproductor en release. PlayerScreen se dividió en secciones y estado
# local para bajar el uso de registros; se mantiene -dontoptimize como salvaguarda
# y el recorte/ofuscación normales.
-dontoptimize

# ---- Código de la app ----
# Mantener la fachada del reproductor sin optimizar, fusionar ni ofuscar.
-keep class com.auraplayer.ui.screens.PlayerScreenKt { *; }
# Solo se preservan modelos de datos y diagnósticos (serialización/reflexión indirecta);
# el resto de clases de la app se ofusca y recorta para reducir el APK y la superficie.
-keep class com.auraplayer.data.model.** { *; }
-keep class com.auraplayer.diagnostics.** { *; }
-keepclassmembers class com.auraplayer.data.repository.** {
    public static final ** INSTANCE;
}
-keepclassmembers enum com.auraplayer.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# ---- NewPipeExtractor & Rhino JS Engine (refleccion intensiva) ----
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.tools.**
-dontwarn javax.annotation.**
-keep class org.schabi.newpipe.extractor.** { *; }
-keep class org.schabi.newpipe.extractor.services.** { *; }
-dontwarn org.schabi.newpipe.**

# Rhino referencia APIs de JVM desktop que no existen en Android y nunca se invocan en el dispositivo
-dontwarn javax.script.**
-dontwarn java.beans.**
-dontwarn jdk.dynalink.**

# ---- OkHttp / Okio ----
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**

# ---- Media3 / ExoPlayer ----
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# ---- Coil (carga de imagenes) ----
-dontwarn coil.**
-keep class coil.** { *; }

# ---- ZXing (QR) ----
-keep class com.google.zxing.** { *; }
-dontwarn com.google.zxing.**

# ---- WorkManager / Workers propios (DownloadQueueWorker, UpdateWorker, CloudSyncWorker) ----
-keep class com.auraplayer.worker.** { *; }
-keep class * extends androidx.work.ListenableWorker { *; }

# ---- Coroutines (evita crash de UnitTesting/debugprobes si se activa R8) ----
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }
-dontwarn kotlinx.coroutines.**

# R8 está activo en release (app/build.gradle.kts). Tras cambios en reglas, probar en
# dispositivo real: 1. Arranque + login Firestore  2. Búsqueda YouTube (NewPipeExtractor)
# 3. Carátulas (Coil)  4. QR share (ZXing)  5. Descargas y reproductor en segundo plano.

# ---- Firebase Auth / Firestore / Analytics / Crashlytics ----
-keep class com.google.firebase.** { *; }
-keep class com.google.android.gms.** { *; }
-dontwarn com.google.firebase.**
-dontwarn com.google.android.gms.**
-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*

# Well-known types opcionales de Firestore no usados por la app
-dontwarn com.google.rpc.**
-dontwarn com.google.type.**

# ---- Protobuf (Firestore / gRPC): preservar campos generados (seconds_, nanos_, etc.) ----
-keep class com.google.protobuf.** { *; }
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite { <fields>; }
