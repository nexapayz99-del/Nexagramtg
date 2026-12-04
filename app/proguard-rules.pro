# Preserve TDLib JNI & generated DTO classes for release APK builds
-keep class dev.g000sha256.tdl.** { *; }
-keepclassmembers class dev.g000sha256.tdl.** { *; }
-keep class org.drinkless.tdlib.** { *; }
-keepclassmembers class org.drinkless.tdlib.** { *; }
-dontwarn dev.g000sha256.tdl.**
-dontwarn org.drinkless.tdlib.**

# Preserve Room entities, DAOs, and Database implementations
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# Preserve Kotlin Coroutines & DataStore
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }
-dontwarn kotlinx.coroutines.**

# Preserve Firestore models annotated with @Keep for release builds
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class com.example.data.firebase.** { *; }

