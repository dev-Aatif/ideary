# Proguard / R8 rules for Ideary Release Build

# Room Database, DAOs & Entities
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# Room KSP generated code
-keep class com.ideary.app.core.database.** { *; }

# Kotlinx Coroutines & Flow Dispatchers
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}

# DataStore Preferences
-keepclassmembers class * extends androidx.datastore.preferences.core.Preferences { *; }

# Compose Tooling (Safely strip tooling in release builds)
-dontwarn androidx.compose.ui.tooling.**
