# Add project specific ProGuard rules here.
# By default, the flags in this file are appended to flags specified
# in /usr/local/google/home/cartland/android-sdk/tools/proguard/proguard-android.txt
# You can edit the include path and order by changing the proguardFiles
# directive in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# Add any project specific keep options here:

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Begin Enable minification

#-ignorewarnings
-dontobfuscate

-keepattributes SourceFile,LineNumberTable
-keepattributes Signature
-keepattributes *Annotation*
#-keepattributes InnerClasses

#-keep public class com.liskovsoft.youtubeapi.** { *; }
#-keep class okhttp3.**{*;}
#-keep interface okhttp3.** { *; }

-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
-dontwarn com.jayway.jsonpath.**
-dontwarn retrofit2.**
-dontwarn org.slf4j.**

# End Enable minification

# COOPER(perf): R8 shrink keeps. Renaming is off, so these only stop the shrinker from
# deleting entry points that are reached by name rather than by a direct call.
# J2V8: the native side and the JS bridge reach Java through JNI signatures.
-keep class com.eclipsesource.v8.** { *; }
-keepclasseswithmembernames class * { native <methods>; }
# WebView JS interfaces (@JavascriptInterface methods are looked up by name from JS).
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
# Gson: fields are read reflectively; annotations are the contract, names must survive.
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
# Protocol buffers: generated message classes are looked up by name from descriptors.
-keep class * extends com.google.protobuf.GeneratedMessageLite { *; }

# COOPER(perf): dnsjava. It arrives transitively and is live at runtime - it is the
# resolver behind the DNS-over-HTTPS path - and its resolver-config providers for desktop
# JVMs point at classes Android does not have: JNA for the Windows registry, javax.naming
# for JNDI, and lombok's @Generated annotation. Only those three packages are silenced;
# the rest of the app is untouched.
-dontwarn com.sun.jna.**
-dontwarn javax.naming.**
-dontwarn lombok.**

# ResolverConfig chooses its provider by class name from a string table, so the shrinker
# cannot see the reference and deletes the Android one. That is not a build failure: the
# chain then walks past Android to whatever is left and the app resolves DNS a different
# way. Keep the Android provider, and the property fallback that ends the chain. The JNA
# and JNDI providers are deliberately NOT kept - they can never work on Android, and
# keeping them would put the missing-class crash back into the APK.
-keep class org.xbill.DNS.config.AndroidResolverConfigProvider { *; }
-keep class org.xbill.DNS.config.FallbackPropertyResolverConfigProvider { *; }
