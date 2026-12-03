# Keep debugging & annotation metadata needed by kotlinx.serialization, Compose, and JNI
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod, SourceFile, LineNumberTable

# ==============================================================================
# kotlinx.serialization (all @Serializable data models across packages)
# ==============================================================================
-keep,includedescriptorclasses class com.phonebrowser.app.data.model.** { *; }
-keep,includedescriptorclasses class com.phonebrowser.app.proxy.ControlStatusResponse { *; }
-keep,includedescriptorclasses class com.phonebrowser.app.proxy.ControlStatusResponse$* { *; }
-keep,includedescriptorclasses class com.phonebrowser.app.data.storage.CookieSyncState { *; }
-keep,includedescriptorclasses class com.phonebrowser.app.data.storage.CookieSyncState$* { *; }
-keep,includedescriptorclasses class com.phonebrowser.app.data.storage.ProfileBrowserDataStore$** { *; }

-keepattributes RuntimeVisibleAnnotations, AnnotationDefault
-dontnote kotlinx.serialization.AnnotationsKt

# Preserve generated Companion.serializer() and $$serializer for every @Serializable class
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.phonebrowser.app.**$$serializer { *; }
-keepclassmembers class com.phonebrowser.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.phonebrowser.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses @kotlinx.serialization.Serializable class com.phonebrowser.app.** { *; }

# Keep enum values()/valueOf() for persisted enum names & Intent extras
-keepclassmembers enum com.phonebrowser.app.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# ==============================================================================
# Mozilla GeckoView 153 & Native JNI Entrypoints
# ==============================================================================
-keep class org.mozilla.geckoview.** { *; }
-keep class org.mozilla.gecko.** { *; }
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}
-keep @interface org.mozilla.gecko.annotation.WrapForJNI
-keep @interface org.mozilla.gecko.annotation.JNITarget
-keep @interface org.mozilla.gecko.annotation.WebRTCJNITarget
-keep @interface org.mozilla.gecko.annotation.ReflectionTarget
-keep,includedescriptorclasses @org.mozilla.gecko.annotation.WrapForJNI class * { *; }
-keepclassmembers,includedescriptorclasses class * {
    @org.mozilla.gecko.annotation.WrapForJNI *;
    @org.mozilla.gecko.annotation.JNITarget *;
    @org.mozilla.gecko.annotation.WebRTCJNITarget *;
    @org.mozilla.gecko.annotation.ReflectionTarget *;
}

# ==============================================================================
# OkHttp 4 / Okio / Optional Platform TLS Backends
# ==============================================================================
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**
-dontwarn java.beans.**

# ==============================================================================
# AndroidX / Jetpack Compose / Manifest Components
# ==============================================================================
-keep class com.phonebrowser.app.PhoneBrowserApp { *; }
-keep class com.phonebrowser.app.MainActivity { *; }
-keep class com.phonebrowser.app.browser.BrowserActivity { *; }
-keep class com.phonebrowser.app.browser.BrowserSlot0Activity { *; }
-keep class com.phonebrowser.app.browser.BrowserSlot1Activity { *; }
-keep class com.phonebrowser.app.browser.BrowserSlot2Activity { *; }
-keep class com.phonebrowser.app.browser.ContainerSwitchActivity { *; }
-keep class com.phonebrowser.app.proxy.ProxyEngineService { *; }
