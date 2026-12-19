# Mehar Jarvis AI release keep rules.
# Project reuses the original JARVIS architecture by Tech GPTx
# (https://github.com/techgptx/Playlist) under TAMCL v1.0.

-keepattributes Signature
-keepattributes *Annotation*

# Keep central security/session and Gemini model/config classes.
-keep class com.mehar.jarvis.core.security.** { *; }
-keep class com.mehar.jarvis.ai.gemini.** { *; }

# Keep Vosk and JNA native libraries & models
-keep class org.vosk.** { *; }
-keep class com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.** { *; }
-keep class net.java.dev.jna.** { *; }
# JNA ships optional desktop AWT bridges that are not present on Android; app code does not use them.
-dontwarn java.awt.**

# Keep Room database models
-keep class androidx.room.** { *; }
-keep class * extends androidx.room.RoomDatabase

# Obfuscate everything else
-optimizationpasses 5
-allowaccessmodification
-repackageclasses 'mehar'

# Remove Log calls in release builds (security: do not leak internals)
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
    public static int i(...);
}
