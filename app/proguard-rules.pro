# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# Preserve WebView JavaScript interfaces and required reflection metadata in R8 release builds
-keepattributes JavascriptInterface,Signature,*Annotation*,InnerClasses,EnclosingMethod

-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

-keep class com.example.data.web.BackgroundVipJsBridge { *; }
-keepclassmembers class com.example.data.web.BackgroundVipJsBridge { *; }

-keep class com.example.vip.VipNumbersViewModel$WebExtractorJsBridge { *; }
-keepclassmembers class com.example.vip.VipNumbersViewModel$WebExtractorJsBridge { *; }

-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *

-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
