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

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile
-keep class com.example.data.repository.** { *; }
-keep class com.example.ui.viewmodel.** { *; }

# Gson reads these by field name (backup file) and Room maps them by column name
-keep class com.example.core.** { *; }
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# libVLC (native code calls back into these classes)
-keep class org.videolan.libvlc.** { *; }
-dontwarn org.videolan.**

# NewPipe Extractor (YouTube links)
-keep class org.schabi.newpipe.extractor.** { *; }
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.tools.**
-dontwarn javax.script.**
-dontwarn jdk.dynalink.**
-dontwarn java.beans.**
-dontwarn okhttp3.internal.platform.**
