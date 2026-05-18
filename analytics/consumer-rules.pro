# Keep public API surface
-keep class com.raj.analytics.api.** { *; }
-keep class com.raj.analytics.config.** { *; }
-keep class com.raj.analytics.Analytics { *; }

# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.raj.analytics.**$$serializer { *; }
-keepclassmembers class com.raj.analytics.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}