# ReceiptVault ProGuard / R8 Rules
-keepattributes SourceFile,LineNumberTable
-keepattributes Signature,InnerClasses,EnclosingMethod

# Room Database entities and DAOs
-keep class com.example.data.ReceiptEntity { *; }
-keep interface com.example.data.ReceiptDao { *; }
-keep class com.example.data.VaultDatabase { *; }

# WorkManager Workers instantiated via reflection
-keep class com.example.worker.** { *; }

# Google Play Billing
-keep class com.android.billingclient.api.** { *; }

# Firebase AI & App Check
-keep class com.google.firebase.** { *; }
-dontwarn com.google.firebase.**
