# Finora R8 / ProGuard keep rules

-keepattributes Signature
-keepattributes *Annotation*

# Room entities & generated classes
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }

# App data models serialized via JSON / Gson / Drive / Firebase
-keep class com.example.aiexpensetracker.database.** { *; }
-keep class com.example.aiexpensetracker.network.** { *; }
-keep class com.example.aiexpensetracker.donut.** { *; }
-keep class com.example.aiexpensetracker.viewmodel.AppUpdateInfo { *; }
-keep class com.example.aiexpensetracker.viewmodel.ReceiptItemUI { *; }

# Gson / Retrofit / OkHttp
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
-dontwarn okio.**
-dontwarn javax.annotation.**

# Google Drive API & Play Services
-keep class com.google.api.client.** { *; }
-keep class com.google.api.services.drive.** { *; }
-dontwarn com.google.api.client.**
-dontwarn org.apache.commons.logging.**
-dontwarn java.awt.**
