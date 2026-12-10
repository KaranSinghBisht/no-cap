# Release shrinks with R8. These rules keep what the app reaches by reflection.
# TDLib (org.drinkless.tdlib) is kept by :telegram's consumer rules.

-keepattributes SourceFile,LineNumberTable,RuntimeVisibleAnnotations,AnnotationDefault,InnerClasses,Signature,EnclosingMethod
-renamesourcefileattribute SourceFile

# kotlinx.serialization looks up Companion.serializer() and Foo$$serializer by name.
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}

-if @kotlinx.serialization.Serializable class ** {
    static **$* *;
}
-keepclassmembers class <2>$<3> {
    kotlinx.serialization.KSerializer serializer(...);
}

-if @kotlinx.serialization.Serializable class ** {
    public static ** INSTANCE;
}
-keepclassmembers class <1> {
    public static <1> INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}

-keep class com.no_cap.**$$serializer { *; }
-keepclassmembers class com.no_cap.** {
    *** Companion;
}
-keepclasseswithmembers class com.no_cap.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-dontnote kotlinx.serialization.**

# WorkManager constructs workers from the class name stored in its database.
-keep class com.no_cap.alerts.AlertWorker {
    <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Seeker Connect and Mobile Wallet Adapter resolve session and association types by name.
-keep class com.solanamobile.seekerconnect.** { *; }
-keep class com.solana.mobilewalletadapter.** { *; }
