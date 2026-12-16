# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# Preserve WebView JavaScript interfaces and debug line numbers in R8 release builds
-keepattributes JavascriptInterface,SourceFile,LineNumberTable,Signature,*Annotation*,InnerClasses,EnclosingMethod
-renamesourcefileattribute SourceFile

-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

-keep class com.example.ui.screens.PickerJsBridge { *; }
-keepclassmembers class com.example.ui.screens.PickerJsBridge { *; }

-keep class com.example.vip.VipNumbersViewModel$WebExtractorJsBridge { *; }
-keepclassmembers class com.example.vip.VipNumbersViewModel$WebExtractorJsBridge { *; }

-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn org.robolectric.**
