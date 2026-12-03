-keep class org.cef.** { *; }

# ProGuard 7.9.1 emits unverifiable bytecode for Kotlin when specializing methods or merging classes
# (seen in kotlinx.coroutines flow operators). Verify the release jar after changing these.
-optimizations !method/specialization/**,!class/merging/**,*
-optimizationpasses 5
-allowaccessmodification

# Readable stack traces in logs; class and member names are still obfuscated.
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod
-renamesourcefileattribute SourceFile

# Service providers listed in META-INF/services are generated into service-providers.pro.

# JNA maps interfaces, structures and callbacks by reflection.
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.Library { *; }
-keep class * implements com.sun.jna.Callback { *; }
-keep class * extends com.sun.jna.Structure { *; }

# kotlinx.coroutines and atomicfu update these fields through field updaters.
-keepclassmembers class kotlinx.** { volatile <fields>; }
-keepclassmembers class io.ktor.** { volatile <fields>; }
-keepclassmembers class okhttp3.** { volatile <fields>; }

# kotlinx.serialization looks up generated serializers through companions.
-keepclassmembers @kotlinx.serialization.Serializable class ** {
    *** Companion;
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1>$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    public static <1> INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers class **$$serializer { *; }

-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# The embedded WebView bridges JavaScript calls by name.
-keep class dev.datlag.kcef.** { *; }
-keep class com.multiplatform.webview.** { *; }

# JNA resolves these native window bridge methods and fields by their names.
-keep interface com.lings.venera.desktop.WindowsDwmApi { *; }
-keep class com.lings.venera.desktop.WindowsMargins { *; }
-keep class com.lings.venera.desktop.WindowsBlurBehind { *; }
-keep interface com.lings.venera.desktop.MacDispatchCallback { *; }

# QuickJS creates these objects and resolves members from JNI.
-keep class com.dokar.quickjs.** { *; }

# The JDBC driver is loaded through META-INF/services and binds native methods by class name.
-keep class org.sqlite.** { *; }

# Optional UI and native-image integrations that are not packaged by Venera.
# JBRSDK exposes its bundled JCEF and JOGL modules to ProGuard as library jars,
# while the distributable runtime image does not include those optional modules.
-dontwarn com.jetbrains.cef.remote.thrift_codegen.**
-dontwarn com.jogamp.**
-dontwarn jogamp.**
-dontwarn com.jogamp.nativewindow.javafx.**
-dontwarn com.jogamp.nativewindow.swt.**
-dontwarn com.jogamp.newt.javafx.**
-dontwarn com.jogamp.newt.swt.**
-dontwarn com.jogamp.opengl.swt.**
-dontwarn jogamp.newt.javafx.**
-dontwarn jogamp.newt.swt.**
-dontwarn okhttp3.internal.graal.**
-dontwarn okhttp3.internal.platform.BouncyCastlePlatform**
-dontwarn okhttp3.internal.platform.ConscryptPlatform**
-dontwarn okhttp3.internal.platform.OpenJSSEPlatform**

# Optional codecs and regex engines discovered through service loading.
-dontwarn org.apache.commons.compress.**
-dontwarn org.jsoup.helper.Re2jRegex**
