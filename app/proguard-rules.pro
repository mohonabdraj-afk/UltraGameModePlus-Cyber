# ==============================================================================
# Ultra Game Mode+ Ultimate — R8 / ProGuard Security Hardening Rules
# Author: Rakibul Islam Rifat / Black Rose
# ==============================================================================

-optimizationpasses 5
-allowaccessmodification
-repackageclasses 'o'
-renamesourcefileattribute BlackRose
-keepattributes SourceFile,LineNumberTable

# 1. Xposed / LSPosed API 102 Entry Point (referenced in META-INF/xposed/java_init.list)
-keep public class com.ultragamemode.plus.UltraGameModeEntry {
    public <init>(...);
    public <methods>;
}

# 2. libxposed API / Interface / Service & hidden framework stubs
-keep class io.github.libxposed.** { *; }
-dontwarn io.github.libxposed.**
-dontwarn de.robv.android.xposed.**
-dontwarn android.os.SystemProperties

# 3. Native JNI Attribution & Anti-Tamper Bridge (libugm_shield.so)
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}
-keep class com.ultragamemode.plus.security.NativeShield {
    public <methods>;
    private static native <methods>;
}

# 4. Android Manifest Components & Broadcast Entry Points
-keep public class com.ultragamemode.plus.UltraApp { public <init>(); }
-keep public class com.ultragamemode.plus.BootReceiver { public <init>(); }
-keep public class com.ultragamemode.plus.EngineTriggerReceiver { public <init>(); }
-keep public class com.ultragamemode.plus.ui.MainActivity { public <init>(); }
-keep public class com.ultragamemode.plus.service.BypassGuardService { public <init>(); }
-keep public class com.ultragamemode.plus.service.ManualTuningService { public <init>(); }
-keep public class com.ultragamemode.plus.service.OverlayHudService { public <init>(); }

# 5. libsu root IPC & Aidl safety
-keep class com.topjohnwu.superuser.** { *; }
-dontwarn com.topjohnwu.superuser.**
-dontwarn kotlin.Metadata
