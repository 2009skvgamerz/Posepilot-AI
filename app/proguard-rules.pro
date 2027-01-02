# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Keep line number information for readable crash stack traces.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Preserve native JNI methods across libraries (MediaPipe Tasks Vision)
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# MediaPipe Pose Landmarker (JNI + protobuf reflections + task option builders)
-keep class com.google.mediapipe.** { *; }
-keep interface com.google.mediapipe.** { *; }
-dontwarn com.google.mediapipe.**

# Protobuf (used internally by MediaPipe Tasks Vision)
-keep class com.google.protobuf.** { *; }
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite {
    <fields>;
}
-keepclassmembers class * extends com.google.protobuf.MessageLite {
    <fields>;
}
-dontwarn com.google.protobuf.**

# Moshi codegen & reflection (custom pose landmarks)
-keepattributes Signature,RuntimeVisibleAnnotations,AnnotationDefault,*Annotation*,InnerClasses,EnclosingMethod
-keep class com.example.domain.model.PoseLandmark { *; }
-keep class com.example.domain.model.PoseLandmarkJsonAdapter { *; }
-keep @com.squareup.moshi.JsonClass class * { *; }
-keep class * extends com.squareup.moshi.JsonAdapter {
    public <init>(com.squareup.moshi.Moshi);
    public <init>(...);
}
-keep class com.squareup.moshi.** { *; }
-keep class kotlin.Metadata { *; }
-keepclassmembers class kotlin.Metadata {
    public <methods>;
}
-keepclassmembers class * {
    @com.squareup.moshi.FromJson <methods>;
    @com.squareup.moshi.ToJson <methods>;
    @com.squareup.moshi.Json <fields>;
}
-dontwarn com.squareup.moshi.**

# Room entities, DAOs, and generated database implementations
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-keep class * extends androidx.room.RoomDatabase_Impl { *; }
-keep class androidx.room.** { *; }

# CameraX / AndroidX safe warnings
-dontwarn androidx.camera.**
