# FinanTool ProGuard / R8 release rules

# Preserve line numbers for crash diagnostics without leaking local source file names.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Keep runtime annotations required by Firestore, Moshi, and Retrofit.
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault,Signature,InnerClasses,EnclosingMethod

# Firebase Firestore data models & @Keep annotations
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @com.google.firebase.firestore.DocumentId <fields>;
    @com.google.firebase.firestore.ServerTimestamp <fields>;
    @com.google.firebase.firestore.PropertyName <fields>;
    @com.google.firebase.firestore.PropertyName <methods>;
}
-keep class com.example.data.model.** { *; }

# Moshi generated adapters & network DTOs
-keep class com.example.data.network.** { *; }
-keep class * extends com.squareup.moshi.JsonAdapter { *; }

# Retrofit service interfaces
-keepattributes Exceptions
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}

# Credential Manager & Google ID
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }

# OkHttp optional platform warnings
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
