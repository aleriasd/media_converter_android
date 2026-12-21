-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Tauri plugin & @InvokeArg classes
-keep class app.tauri.** { *; }
-keep @app.tauri.annotation.TauriPlugin class * { *; }
-keep @app.tauri.annotation.InvokeArg class * { *; }
-keep class com.aleria.mediastudio.** { *; }

# youtubedl-android & FFmpegKit
-keep class com.yausername.** { *; }
-keep class com.arthenica.** { *; }
-dontwarn com.yausername.**
-dontwarn com.arthenica.**
-dontwarn javax.**