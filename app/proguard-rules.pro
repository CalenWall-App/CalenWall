# Proguard rules for CalenWall
-keepattributes *Annotation*
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
}
-keepclassmembers class com.rishu.therishuapp.model.** { *; }
-dontwarn com.google.android.gms.**
