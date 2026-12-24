# Project-specific R8 / ProGuard rules.

# jcifs-ng / BouncyCastle / slf4j are used for SMB and crypto.
-keep class jcifs.** { *; }
-dontwarn jcifs.**
-keep class org.bouncycastle.** { *; }
-dontwarn org.bouncycastle.**
-dontwarn javax.naming.**
-dontwarn org.slf4j.**

# metadata-extractor / xmpcore parse images via reflection-adjacent APIs.
-keep class com.drew.** { *; }
-keep class com.adobe.xmp.** { *; }
-dontwarn com.drew.**
-dontwarn com.adobe.xmp.**

# Room and Compose ship their own consumer rules.
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**
