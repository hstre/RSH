# Kotlin Serialization: generierte Serializer nicht entfernen.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**

-keepclassmembers class de.hstre.korrekturspiegel.** {
    *** Companion;
}
-keepclasseswithmembers class de.hstre.korrekturspiegel.** {
    kotlinx.serialization.KSerializer serializer(...);
}
