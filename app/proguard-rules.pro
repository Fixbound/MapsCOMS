# MapsCOMS Phone App ProGuard / R8 Rules

# Keep kotlinx.serialization generated serializers and companions
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.mapscoms.shared.**$$serializer { *; }
-keepclassmembers class com.mapscoms.shared.** {
    *** Companion;
}
-keepclasseswithmembers class com.mapscoms.shared.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.mapscoms.shared.model.** { *; }
-keep class com.mapscoms.shared.protocol.** { *; }

# Keep Wearable Data Layer listeners and services
-keep class com.mapscoms.app.service.** { *; }
-keep class com.mapscoms.app.diagnostic.CrashReportActivity { *; }
