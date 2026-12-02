# Finora R8 / ProGuard keep rules

-keepattributes Signature
-keepattributes *Annotation*
-keepattributes EnclosingMethod,InnerClasses

# Room entities & generated classes
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }

# App data models serialized via JSON / Gson / Drive / Firebase
-keep class com.example.aiexpensetracker.database.** { *; }
-keep class com.example.aiexpensetracker.network.** { *; }
-keep class com.example.aiexpensetracker.donut.** { *; }
-keep class com.example.aiexpensetracker.viewmodel.AppUpdateInfo { *; }
-keep class com.example.aiexpensetracker.viewmodel.ReceiptItemUI { *; }
-keep class com.example.aiexpensetracker.service.BootReceiver { *; }
-keep class com.example.aiexpensetracker.service.SubscriptionReminderReceiver { *; }

# Gson / Retrofit / OkHttp
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Google Drive API & Play Services & Credential Manager
-keep class com.google.api.client.** { *; }
-keep class com.google.api.services.drive.** { *; }
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-dontwarn com.google.api.client.**
-dontwarn org.apache.commons.logging.**
-dontwarn java.awt.**
-dontwarn com.google.common.**
-dontwarn org.eclipse.jetty.**
-dontwarn javax.servlet.**

# Generative AI / Firebase / Serialization
-keep class com.google.ai.client.generativeai.** { *; }
-keep class kotlinx.serialization.** { *; }
-dontwarn kotlinx.serialization.**
-keepclassmembers class * {
    @com.google.firebase.database.PropertyName <fields>;
    @com.google.firebase.firestore.PropertyName <fields>;
}
