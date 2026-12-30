/*
 * Ultra Game Mode+ Ultimate — Runtime APK Signature, Debugger & Anti-Tamper Verifier
 * Author: Rakibul Islam Rifat / Black Rose
 * Copyright (c) 2026 Rakibul Islam Rifat (Black Rose). All rights reserved.
 */
package com.ultragamemode.plus.security;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.InstallSourceInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.os.Build;
import android.os.Debug;
import android.util.Log;

import com.ultragamemode.plus.UltraConf;
import com.ultragamemode.plus.UltraGameModeEntry;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.security.CodeSource;
import java.security.MessageDigest;
import java.util.Locale;

/**
 * Verifies APK signing certificate SHA-256, package identity, debugger/ptrace status,
 * installer patchers, and runtime instrumentation hooks.
 *
 * When tampering is detected, privileged root commands and Q2/GameCube hooks are gracefully
 * disabled and the UI alerts the user rather than silently executing modified privileged code.
 */
public final class IntegrityGuard {

    public enum Status {
        OK,
        SIGNATURE_MISMATCH,
        PACKAGE_RENAMED,
        DEBUGGER_ATTACHED,
        HOOK_TAMPER_DETECTED,
        PATCHER_INSTALLER
    }

    public static final class Report {
        public final Status status;
        public final String actualSha256;
        public final String installerPkg;
        public final boolean nativeShieldActive;

        Report(Status status, String actualSha256, String installerPkg, boolean nativeShieldActive) {
            this.status = status;
            this.actualSha256 = actualSha256 != null ? actualSha256 : "";
            this.installerPkg = installerPkg != null ? installerPkg : "";
            this.nativeShieldActive = nativeShieldActive;
        }

        public boolean isUntampered() {
            return status == Status.OK;
        }
    }

    private static volatile Report sCachedReport;

    private IntegrityGuard() {}

    public static boolean isUntampered(Context ctx) {
        return verify(ctx).isUntampered();
    }

    public static boolean isTampered(Context ctx) {
        return !verify(ctx).isUntampered();
    }

    public static Report verify(Context ctx) {
        Report cur = sCachedReport;
        if (cur != null) return cur;

        if (ctx == null) {
            // Early Xposed module load before Context exists: check non-Context tamper signals without caching final sig check
            if (hasSuspiciousInstrumentation(false)) {
                return new Report(Status.HOOK_TAMPER_DETECTED, "", "", NativeShield.isNativeLoaded());
            }
            return new Report(Status.OK, "", "", NativeShield.isNativeLoaded());
        }

        synchronized (IntegrityGuard.class) {
            if (sCachedReport != null) return sCachedReport;
            Report computed = computeReport(ctx);
            // Only cache once signature has been definitively evaluated (or a tamper signal triggered)
            if (!computed.actualSha256.isEmpty() || computed.status != Status.OK) {
                sCachedReport = computed;
            }
            if (!computed.isUntampered()) {
                Log.e(UltraConf.TAG, "Security alert: integrity check failed (" + computed.status + ") — privileged hooks/root disabled.");
            }
            return computed;
        }
    }

    @SuppressWarnings("deprecation")
    private static Report computeReport(Context ctx) {
        final String expectedPkg = StrVault.s(StrVault.PKG_SELF);
        final String hostPkg = ctx.getPackageName();
        final boolean inOwnProcess = expectedPkg.equals(hostPkg);
        final boolean nativeOk = NativeShield.isNativeLoaded();

        // 1. If running inside our own UI/Service process (identified by UltraApp Application class), verify applicationId wasn't cloned
        String appClassName = ctx.getApplicationInfo() != null ? ctx.getApplicationInfo().className : "";
        if (appClassName != null && appClassName.endsWith(".UltraApp") && !inOwnProcess) {
            return new Report(Status.PACKAGE_RENAMED, "", "", nativeOk);
        }

        // 2. Debugger / ptrace check inside our own release process
        if (inOwnProcess) {
            boolean debuggableFlag = (ctx.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
            if (!debuggableFlag && (Debug.isDebuggerConnected() || Debug.waitingForDebugger() || NativeShield.isTraced())) {
                return new Report(Status.DEBUGGER_ATTACHED, "", "", nativeOk);
            }
        }

        // 3. Frida / Substrate / self-hook instrumentation check
        if (hasSuspiciousInstrumentation(inOwnProcess)) {
            return new Report(Status.HOOK_TAMPER_DETECTED, "", "", nativeOk);
        }

        // 4. Resolve PackageInfo & SigningInfo for com.ultragamemode.plus (works in own app AND hooked GameCube!)
        PackageManager pm = ctx.getPackageManager();
        String installer = resolveInstaller(pm, expectedPkg);
        if (isKnownPiratePatcher(installer)) {
            return new Report(Status.PATCHER_INSTALLER, "", installer, nativeOk);
        }

        PackageInfo pi = null;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pi = pm.getPackageInfo(expectedPkg, PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES));
            } else {
                pi = pm.getPackageInfo(expectedPkg, PackageManager.GET_SIGNING_CERTIFICATES);
            }
        } catch (Throwable ignored) {
        }

        if (pi == null) {
            // Fallback inside hooked target app when Android 11+ package visibility hides our package
            File apk = resolveModuleApk();
            if (apk != null && apk.isFile()) {
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        pi = pm.getPackageArchiveInfo(apk.getAbsolutePath(),
                                PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES));
                    } else {
                        pi = pm.getPackageArchiveInfo(apk.getAbsolutePath(), PackageManager.GET_SIGNING_CERTIFICATES);
                    }
                } catch (Throwable ignored) {
                }
            }
        }

        if (pi == null) {
            // Cannot query package archive in restricted sandbox yet; allow until own process or readable context verifies
            return new Report(Status.OK, "", installer, nativeOk);
        }

        String actualSha = extractSha256(pi);
        String expectedSha = NativeShield.expectedSig();
        if (!actualSha.isEmpty() && !constantTimeEquals(actualSha, expectedSha)) {
            return new Report(Status.SIGNATURE_MISMATCH, actualSha, installer, nativeOk);
        }

        return new Report(Status.OK, actualSha, installer, nativeOk);
    }

    private static String extractSha256(PackageInfo pi) {
        try {
            SigningInfo si = pi.signingInfo;
            if (si == null) return "";
            Signature[] sigs = si.hasMultipleSigners()
                    ? si.getApkContentsSigners()
                    : si.getSigningCertificateHistory();
            if (sigs == null || sigs.length == 0 || sigs[0] == null) return "";
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(sigs[0].toByteArray());
            char[] hex = new char[digest.length * 2];
            final char[] digits = "0123456789abcdef".toCharArray();
            for (int i = 0; i < digest.length; i++) {
                int v = digest[i] & 0xFF;
                hex[i * 2] = digits[v >>> 4];
                hex[i * 2 + 1] = digits[v & 0x0F];
            }
            return new String(hex);
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null || a.length() != b.length()) return false;
        int diff = 0;
        for (int i = 0; i < a.length(); i++) {
            diff |= (Character.toLowerCase(a.charAt(i)) ^ Character.toLowerCase(b.charAt(i)));
        }
        return diff == 0;
    }

    private static String resolveInstaller(PackageManager pm, String pkg) {
        try {
            InstallSourceInfo info = pm.getInstallSourceInfo(pkg);
            String src = info.getInstallingPackageName();
            if (src == null || src.isEmpty()) src = info.getInitiatingPackageName();
            return src != null ? src : "";
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static boolean isKnownPiratePatcher(String pkg) {
        if (pkg == null || pkg.isEmpty()) return false;
        String low = pkg.toLowerCase(Locale.US);
        return low.startsWith("com.chelpus.")
                || low.startsWith("com.dimonvideo.luckypatcher")
                || low.startsWith("com.forpda.lp")
                || low.startsWith("ru.aaaaa");
    }

    private static boolean hasSuspiciousInstrumentation(boolean inOwnProcess) {
        // Check if IntegrityGuard itself is being intercepted on the call stack by an external hooker
        try {
            StackTraceElement[] stack = Thread.currentThread().getStackTrace();
            int selfFrames = 0;
            for (StackTraceElement el : stack) {
                String cn = el.getClassName();
                if (cn.contains("com.saurik.substrate") || cn.contains("re.frida")) {
                    return true;
                }
                if (IntegrityGuard.class.getName().equals(cn)) {
                    selfFrames++;
                }
                // Inside our own app process (which should NEVER be in any Xposed module's scope!),
                // an Xposed bridge frame above IntegrityGuard indicates someone hooked our security check!
                if (inOwnProcess && selfFrames > 0 && (cn.contains("LspHooker") || cn.contains("EdHooker")
                        || cn.startsWith("de.robv.android.xposed.XposedBridge"))) {
                    return true;
                }
            }
        } catch (Throwable ignored) {}

        if (inOwnProcess) {
            try (BufferedReader br = new BufferedReader(new FileReader("/proc/self/maps"))) {
                String line;
                while ((line = br.readLine()) != null) {
                    String low = line.toLowerCase(Locale.US);
                    if (low.contains("frida-agent") || low.contains("frida-gadget") || low.contains("libsubstrate.so")) {
                        return true;
                    }
                }
            } catch (Throwable ignored) {}
        }
        return false;
    }

    private static File resolveModuleApk() {
        try {
            CodeSource cs = UltraGameModeEntry.class.getProtectionDomain().getCodeSource();
            if (cs != null && cs.getLocation() != null) {
                return new File(cs.getLocation().toURI());
            }
        } catch (Throwable ignored) {}
        return null;
    }
}
