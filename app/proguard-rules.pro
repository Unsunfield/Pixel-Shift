# Pixel Shift ProGuard Rules

# Keep Kotlin Serialization
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class ** {
    @kotlinx.serialization.Serializable *;
}
-keep class kotlinx.serialization.json.** { *; }

# Keep Navigation Routes (since they are Serializable)
-keep class com.unsunfield.pixelshift.NavRoute { *; }
-keep class com.unsunfield.pixelshift.CameraRoute { *; }
-keep class com.unsunfield.pixelshift.SettingsRoute { *; }
-keep class com.unsunfield.pixelshift.GalleryRoute { *; }

# Keep Enums for DataStore valueOf
-keepclassmembers enum com.unsunfield.pixelshift.domain.** { *; }

# Room
-keep class androidx.room.RoomDatabase { *; }
-keep class * extends androidx.room.RoomDatabase { *; }

# Retrofit & OkHttp
-keepattributes Signature, RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-keep class retrofit2.** { *; }
-keep class okhttp3.** { *; }
-dontwarn retrofit2.**
-dontwarn okhttp3.**

# Moshi
-keep class com.squareup.moshi.** { *; }
-keepclassmembers class * {
    @com.squareup.moshi.Json *;
}

# Remove Logcat messages in release
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
    public static *** i(...);
    public static *** w(...);
}

# More aggressive obfuscation
-flattenpackagehierarchy 'com.unsunfield.pixelshift.o'
-repackageclasses 'com.unsunfield.pixelshift.o'
-allowaccessmodification
-overloadaggressively

# Keep SecurityUtils native methods
-keepclassmembers class com.unsunfield.pixelshift.utils.SecurityUtils {
    native <methods>;
}

# CameraX & Camera2 Interop (Essential for R8 Full Mode)
-keep class androidx.camera.** { *; }
-keep class androidx.camera.camera2.** { *; }
-dontwarn androidx.camera.**

# General optimizations
-allowaccessmodification
-overloadaggressively
