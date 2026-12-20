# Keep Kotlinx Serialization models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.bfailab.antigravity.model.**$$serializer { *; }
-keepclassmembers class com.bfailab.antigravity.model.** { *** Companion; }
-keepclasseswithmembers class com.bfailab.antigravity.model.** { kotlinx.serialization.KSerializer serializer(...); }
