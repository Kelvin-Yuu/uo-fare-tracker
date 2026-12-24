# Keep Kotlinx Serialization generated classes and annotations
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.kelvinyuu.uofaretracker.**$$serializer { *; }
-keepclassmembers class com.kelvinyuu.uofaretracker.** {
    *** Companion;
}
-keepclasseswithmembers class com.kelvinyuu.uofaretracker.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Retrofit service interfaces and generic signatures
-keepattributes Signature, Exceptions
-keep class retrofit2.** { *; }
-dontwarn retrofit2.**

# Keep Jsoup HTML parsing classes
-dontwarn org.jsoup.**
-keep class org.jsoup.** { *; }

# Keep WorkManager HiltWorker constructors
-keep class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters, ...);
}

# Keep Room entities & POJOs
-keep class com.kelvinyuu.uofaretracker.core.database.** { *; }

# Bundled ML Kit Chinese OCR
-dontwarn com.google.mlkit.**

# NotificationListenerService bound by system
-keep class com.kelvinyuu.uofaretracker.service.UoNotificationListenerService { *; }
