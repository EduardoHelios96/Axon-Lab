# AXON-LAB ProGuard / R8 release rules (applied only when minify is enabled on release).
# Keeps entry points, receivers, widget updater, pure data models, and org.json contracts safe.

-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Entry points & system components
-keep class com.example.MainActivity { *; }
-keep class com.example.core.notify.DailyReminderReceiver { *; }
-keep class com.example.core.widget.AxonPulseWidgetProvider { *; }
-keep class com.example.core.widget.AxonWidgetUpdater { *; }
-keep class com.example.core.tile.AxonQuickTileService { *; }

# Keep pure data models & enums intact for backup/migration consistency
-keep class com.example.core.engine.SessionResult { *; }
-keep class com.example.core.engine.SessionContext { *; }
-keep class com.example.core.engine.SleepBucket { *; }
-keep class com.example.core.engine.CalibrationRecord { *; }
-keep class com.example.core.engine.MasteryState { *; }
-keep class com.example.core.engine.ModuleDifficultyState { *; }
-keep class com.example.core.engine.StemExamSessionRecord { *; }
-keep class com.example.core.engine.SanitizedState { *; }
-keep class com.example.core.data.AppLanguage { *; }
-keep class com.example.core.data.UserLabState { *; }
-keep enum com.example.core.engine.** { *; }
-keepclassmembers enum com.example.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# AndroidX DataStore & org.json safety
-keep class org.json.** { *; }
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite {
    <fields>;
}
