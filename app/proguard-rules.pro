# LibVLC is loaded through JNI and reflection.
-keep class org.videolan.** { *; }
-dontwarn org.videolan.**

# Keep line numbers so release crash reports stay readable.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# FFmpegKit is called back from native code.
-keep class com.arthenica.** { *; }
