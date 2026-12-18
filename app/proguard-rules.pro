# LNConnect R8 / ProGuard Rules
-keepattributes Signature,InnerClasses,EnclosingMethod
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations

# Kotlinx Serialization
-keepclassmembers class kotlinx.serialization.json.** { *; }
-keepattributes *Annotation*
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}

# Retrofit
-dontwarn retrofit2.**
-keep class retrofit2.** { *; }

# WebRTC
-dontwarn org.webrtc.**
-keep class org.webrtc.** { *; }

# PdfBox-Android (koreksi dokumen LN AI)
-dontwarn com.gemalto.jp2.**
-dontwarn com.tom_roush.pdfbox.**
-keep class com.tom_roush.pdfbox.** { *; }
