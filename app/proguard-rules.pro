# ProGuard / R8 rules for Inventory Watermark Camera
-keepattributes SourceFile,LineNumberTable

# Preserve enum names & valueOf() used by JSON / SharedPreferences persistence
-keep enum com.inventory.watermarkcamera.model.** { *; }
-keepclassmembers enum com.inventory.watermarkcamera.model.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Preserve AndroidViewModel constructors
-keepclassmembers class * extends androidx.lifecycle.AndroidViewModel {
    public <init>(android.app.Application);
}
