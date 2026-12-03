# Preserve source file & line numbers in stack traces while hiding raw filenames
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Room Database Entities, DAOs, and TypeConverters
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keep class com.example.data.local.RoomConverters { *; }
-keepclassmembers class * {
    @androidx.room.* <methods>;
}

# Preserve persisted Enum constant names & fields for Room, DataStore, and JSON Backups under R8 full mode
-keepclassmembers enum com.example.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
    <fields>;
}

# OkHttp & Moshi Streaming Rules
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Keep Kotlin Coroutines & DataStore internals safe under R8 full mode
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
