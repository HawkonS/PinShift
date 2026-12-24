# Baidu Map SDK is closed source; keep its API and runtime classes intact.
-keep class com.baidu.** { *; }
-keep class vi.com.** { *; }
-keep class com.baidu.vi.** { *; }
-dontwarn com.baidu.**

# kotlinx.serialization generates serializers at compile time; keep the
# generated companions of our persisted models.
-keepattributes *Annotation*, InnerClasses, Signature, RuntimeVisibleAnnotations
-keepclassmembers class tech.hawkon.pinshift.core.model.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
