# Preserve source file and line numbers for diagnostics
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Kotlinx Serialization (Navigation routes, JSON backup DTOs, Calendar metadata)
-keepattributes *Annotation*,InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.shiftcalendar.app.navigation.AppRoute** { *; }
-keep,includedescriptorclasses class com.shiftcalendar.data.local.backup.** { *; }
-keep,includedescriptorclasses class com.shiftcalendar.data.local.settings.** { *; }
-keep,includedescriptorclasses class com.shiftcalendar.data.calendarprovider.codec.** { *; }

-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
}
-keepclasseswithmembers class * {
    @kotlinx.serialization.Serializable <methods>;
}

# Room & Hilt safety
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @dagger.hilt.android.AndroidEntryPoint class * { *; }
-keep @dagger.hilt.android.lifecycle.HiltViewModel class * { *; }

# AndroidX DataStore Preferences (Protobuf Lite reflection in GeneratedMessageLite)
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite {
    <fields>;
}
-keep class androidx.datastore.preferences.PreferencesProto** { *; }
