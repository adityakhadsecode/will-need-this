# JNI bridge to whisper.cpp: native code looks these up by name.
-keep class com.willneedthis.app.core.whisper.WhisperLib { *; }

# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers @kotlinx.serialization.Serializable class ** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}

# Jsoup optional re2j dependency
-dontwarn com.google.re2j.**
