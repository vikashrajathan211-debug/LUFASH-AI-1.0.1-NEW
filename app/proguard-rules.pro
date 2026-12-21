# Keep Kotlin Serialization generated classes
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.lufash.ai.**$$serializer { *; }
-keepclassmembers class com.lufash.ai.** {
    *** Companion;
}
-keepclasseswithmembers class com.lufash.ai.** {
    kotlinx.serialization.KSerializer serializer(...);
}
