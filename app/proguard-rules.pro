# Keep Room generated implementations.
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *

# Keep kotlinx.serialization generated serializers for navigation routes.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.savings.tracker.**$$serializer { *; }
-keepclassmembers class com.savings.tracker.** {
    *** Companion;
}
-keepclasseswithmembers class com.savings.tracker.** {
    kotlinx.serialization.KSerializer serializer(...);
}
