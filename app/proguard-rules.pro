# Keep Room database, entities, and query result POJOs
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep class com.mrebrahimi.peygir.data.PurchaseWithTags { *; }
-keep class com.mrebrahimi.peygir.data.ItemSuggestion { *; }

# Keep WorkManager Worker instantiated via reflection
-keep class com.mrebrahimi.peygir.reminder.WatchdogWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Strip debug/verbose logs in release builds
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
}