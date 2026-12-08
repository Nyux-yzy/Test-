# Nexora Space ProGuard / R8 Keep Rules

-keep class com.example.shizuku.NexoraTouchMotorBridge {
    *;
    native <methods>;
}

-keep class com.example.shizuku.NexoraGraphicsMotorBridge {
    *;
    native <methods>;
}

# Shizuku UserService & AIDL IPC (instantiated by Shizuku app_process via class name)
-keep class com.example.shizuku.NexoraPrivilegedService { *; }
-keep class com.example.shizuku.INexoraPrivilegedService { *; }
-keep class com.example.shizuku.INexoraPrivilegedService$** { *; }
-keep class rikka.shizuku.** { *; }
-dontwarn rikka.shizuku.**
-dontwarn moe.shizuku.**

# Kotlinx Serialization (Navigation destinations + JSON persistence)
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.example.ui.navigation.**$$serializer { *; }
-keepclassmembers class com.example.ui.navigation.** {
    *** Companion;
}
-keep,includedescriptorclasses class com.example.data.model.**$$serializer { *; }
-keepclassmembers class com.example.data.model.** {
    *** Companion;
}
-keep class com.example.ui.navigation.NexoraDestination { *; }
-keep class com.example.ui.navigation.NexoraDestination$** { *; }

# Room entities and database
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
