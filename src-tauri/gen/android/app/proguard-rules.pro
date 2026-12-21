# Keep rules untuk Tauri v2, youtubedl-android, Apache Commons Compress, dan FFmpegKit
# Kompatibel dengan strictFullModeForKeepRules di AGP 9+ (menyertakan constructor/member eksplisit)

-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,*Annotation*
-keep class kotlin.Metadata { *; }

# Tauri v2 Android Bridge & Plugin
-keep class app.tauri.** { *; }
-keep class com.aleria.mediastudio.** { *; }
-keep @app.tauri.annotation.TauriPlugin class * { *; }
-keep @app.tauri.annotation.InvokeArg class * { *; }
-keepclassmembers class * {
    <init>(...);
    @app.tauri.annotation.Command <methods>;
    @app.tauri.annotation.ActivityCallback <methods>;
}

# youtubedl-android (yt-dlp, Python, FFmpeg helper, Aria2c)
-keep class com.yausername.** { *; }
-keep class org.apache.commons.compress.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-dontwarn org.apache.commons.compress.**
-dontwarn com.fasterxml.jackson.**

# FFmpegKit & SmartException
-keep class com.arthenica.** { *; }
-keep interface com.arthenica.** { *; }
-dontwarn com.arthenica.**