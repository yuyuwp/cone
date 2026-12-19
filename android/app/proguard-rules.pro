# Keep kotlinx.serialization models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class dev.yuyuwp.cone.data.**$$serializer { *; }
-keepclassmembers class dev.yuyuwp.cone.data.** {
    *** Companion;
}
-keepclasseswithmembers class dev.yuyuwp.cone.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
