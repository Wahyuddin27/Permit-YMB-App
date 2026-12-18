# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.kts.

# Preserve kotlinx.serialization @Serializable classes and serializers under R8 obfuscation
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod
-dontnote kotlinx.serialization.SerializationKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers class com.example.data.model.** { *; }
-keepclassmembers class com.example.data.remote.** { *; }
-keep,includedescriptorclasses class com.example.data.model.**$$serializer { *; }
-keep,includedescriptorclasses class com.example.data.remote.**$$serializer { *; }

# Keep Kotlin Metadata & runtime annotations needed by Ktor / Room KMP
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keep class kotlin.Metadata { *; }

# Keep Room KMP database, constructor, and entity classes used by generated Room code
-keep class * extends androidx.room.RoomDatabase
-keep class com.example.data.local.AppDatabaseConstructor { *; }
-keep class com.example.data.local.AppDatabaseConstructor* { *; }
-keep @androidx.room.Entity class * { *; }
