# LibVLC is loaded through JNI and reflection; keep its classes intact.
-keep class org.videolan.** { *; }
-dontwarn org.videolan.**

# Keep line numbers so release crash reports stay readable.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
