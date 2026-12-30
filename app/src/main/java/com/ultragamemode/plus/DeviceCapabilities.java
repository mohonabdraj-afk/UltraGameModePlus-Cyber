/*
 * Ultra Game Mode+ Ultimate — Hardware Capability Detector
 * Author: Rakibul Islam Rifat / Black Rose
 */
package com.ultragamemode.plus;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

import com.ultragamemode.plus.security.StrVault;

import java.io.File;
import java.lang.reflect.Method;
import java.util.Locale;

/**
 * Runtime hardware capability detector for iQOO & Vivo devices (Qualcomm & MediaTek).
 *
 * Ensures features missing from a phone's physical hardware stay safely disabled
 * unless the user explicitly enables Universal Compatibility Bypass Mode.
 */
public final class DeviceCapabilities {
    public final String socModel;
    public final String platform;
    public final String deviceModel;
    public final String osVersion;
    public final String gpuVendor;
    public final String qChipLabel;

    public final boolean isQualcomm;
    public final boolean isMediaTek;
    public final boolean hasAdrenoGpu;
    public final boolean hasMaliGpu;
    public final boolean hasQChip;
    public final boolean hasSuperRes;
    public final boolean hasVaa;
    public final boolean hasNativeRt;
    public final boolean hasBypassCharge;
    public final boolean hasDirectDriveNode;
    public final boolean hasTouchBoost;
    public final boolean has4DShock;
    public final boolean hasKplSkin;
    public final boolean hasMonsterPlus;

    private static volatile DeviceCapabilities sCached;
    private static final Method SYS_PROP_GET = resolveSysPropGet();

    private DeviceCapabilities(String socModel, String platform, String deviceModel, String osVersion,
                               String gpuVendor, String qChipLabel,
                               boolean isQualcomm, boolean isMediaTek,
                               boolean hasAdrenoGpu, boolean hasMaliGpu,
                               boolean hasQChip, boolean hasSuperRes, boolean hasVaa,
                               boolean hasNativeRt, boolean hasBypassCharge, boolean hasDirectDriveNode,
                               boolean hasTouchBoost, boolean has4DShock,
                               boolean hasKplSkin, boolean hasMonsterPlus) {
        this.socModel = socModel;
        this.platform = platform;
        this.deviceModel = deviceModel;
        this.osVersion = osVersion;
        this.gpuVendor = gpuVendor;
        this.qChipLabel = qChipLabel;
        this.isQualcomm = isQualcomm;
        this.isMediaTek = isMediaTek;
        this.hasAdrenoGpu = hasAdrenoGpu;
        this.hasMaliGpu = hasMaliGpu;
        this.hasQChip = hasQChip;
        this.hasSuperRes = hasSuperRes;
        this.hasVaa = hasVaa;
        this.hasNativeRt = hasNativeRt;
        this.hasBypassCharge = hasBypassCharge;
        this.hasDirectDriveNode = hasDirectDriveNode;
        this.hasTouchBoost = hasTouchBoost;
        this.has4DShock = has4DShock;
        this.hasKplSkin = hasKplSkin;
        this.hasMonsterPlus = hasMonsterPlus;
    }

    public static DeviceCapabilities detect(Context ctx) {
        DeviceCapabilities cur = sCached;
        if (cur != null) return cur;
        synchronized (DeviceCapabilities.class) {
            if (sCached != null) return sCached;
            sCached = probe(ctx);
            return sCached;
        }
    }

    public static void invalidate() {
        sCached = null;
    }

    /**
     * Returns whether a feature is effectively allowed on this device:
     *  - Hardware-strict features (Adreno QGL on MediaTek) ALWAYS require matching silicon.
     *  - Other features require real hardware support OR Universal Bypass Mode enabled.
     */
    public boolean canUseMemc(boolean bypassMode) {
        return hasQChip || bypassMode;
    }

    public boolean canUseSuperRes(boolean bypassMode) {
        return hasSuperRes || hasQChip || bypassMode;
    }

    public boolean canUseVaa(boolean bypassMode) {
        return hasVaa || hasQChip || bypassMode;
    }

    public boolean canUseNativeRt(boolean bypassMode) {
        return hasNativeRt || bypassMode;
    }

    public boolean canUseBypassCharge(boolean bypassMode) {
        return hasBypassCharge || bypassMode;
    }

    public boolean canUseTouchBoost(boolean bypassMode) {
        return hasTouchBoost || bypassMode;
    }

    public boolean canUse4DShock(boolean bypassMode) {
        return has4DShock || bypassMode;
    }

    public boolean canUseAdrenoQgl() {
        // Strictly Qualcomm Adreno silicon only — never inject QCOM QGL overrides on MediaTek!
        return hasAdrenoGpu;
    }

    public boolean canUseGpuPanel(boolean bypassMode) {
        return hasAdrenoGpu || hasMaliGpu || bypassMode;
    }

    public String summaryLine() {
        StringBuilder sb = new StringBuilder();
        sb.append(socModel.isEmpty() ? platform : socModel);
        sb.append(" · ").append(gpuVendor);
        if (hasQChip && !qChipLabel.isEmpty()) {
            sb.append(" · ").append(qChipLabel);
        }
        return sb.toString();
    }

    private static DeviceCapabilities probe(Context ctx) {
        String solution = prop("ro.vivo.product.solution", "").toUpperCase(Locale.US);
        String soc = firstNonEmpty(
                prop("ro.vivo.product.platform", ""),
                prop("ro.soc.model", ""),
                prop("ro.board.platform", ""),
                Build.HARDWARE
        );
        String socUp = soc.toUpperCase(Locale.US);
        String hwUp = prop("ro.boot.hardware", Build.HARDWARE).toUpperCase(Locale.US);
        String model = firstNonEmpty(prop("ro.product.model", ""), Build.MODEL);
        String osVer = firstNonEmpty(
                prop("ro.vivo.os.build.display.id", ""),
                prop("ro.vivo.rom.version", ""),
                "OriginOS"
        );

        boolean kgslExists = new File(StrVault.s(StrVault.SYS_KGSL)).isDirectory();
        boolean mtkGpuExists = new File("/proc/gpufreqv2").isDirectory()
                || new File("/proc/gpufreq").isDirectory()
                || hasDevfreqMatching("mali")
                || hasDevfreqMatching("gpufreq");

        boolean isQcom = "QCOM".equals(solution) || kgslExists
                || socUp.startsWith("SM") || socUp.startsWith("SDM") || socUp.startsWith("QCM")
                || hwUp.contains("QCOM");
        boolean isMtk = !isQcom && ("MTK".equals(solution) || mtkGpuExists
                || socUp.startsWith("MT") || hwUp.startsWith("MT"));

        boolean hasAdreno = isQcom || kgslExists;
        boolean hasMali = isMtk || mtkGpuExists;
        String gpuVendor = hasAdreno ? "Adreno" : (hasMali ? "Mali" : "GPU");

        // Q-Chip / Display IC detection (iQOO Q1, Q2, Q3, Pixelworks Iris, Novatek)
        String dispIc = firstNonEmpty(
                prop("persist.vivo.displayic.ver", ""),
                prop("ro.vivo.displayic.ver", ""),
                prop("ro.vendor.vivo.displayic.ver", ""),
                prop("vendor.display.iris.version", "")
        );
        boolean hasIrisDev = new File("/dev/iris").exists()
                || new File("/dev/pxlw_iris").exists()
                || !prop("init.svc.vendor.pixelworks.hardware.display.iris-service", "").isEmpty()
                || !prop("init.svc.iris_service", "").isEmpty();
        boolean hasQChip = !dispIc.isEmpty() || hasIrisDev
                || "1".equals(prop("ro.vivo.support.memc", ""))
                || "true".equalsIgnoreCase(prop("ro.vivo.support.memc", ""));

        String qChipLabel = "";
        if (hasQChip) {
            String icUp = dispIc.toUpperCase(Locale.US);
            if (icUp.contains("Q3")) qChipLabel = "Q3 Chip";
            else if (icUp.contains("Q2")) qChipLabel = "Q2 Chip";
            else if (icUp.contains("Q1")) qChipLabel = "Q1 Chip";
            else if (icUp.contains("IRIS") || hasIrisDev) qChipLabel = "Iris Chip";
            else qChipLabel = "Display IC";
        }

        // Super Resolution & VAA: available on Q-Chip devices OR flagship Snapdragon 8 / Dimensity 9xxx/8xxx SoCs
        boolean isFlagshipOrUpperSoc = socUp.startsWith("SM8") || socUp.startsWith("SM7")
                || socUp.startsWith("MT69") || socUp.startsWith("MT689");
        boolean hasSuperRes = hasQChip || isFlagshipOrUpperSoc
                || "1".equals(prop("ro.vivo.support_super_resolution", ""));
        boolean hasVaa = hasQChip || hasAdreno || isFlagshipOrUpperSoc;

        // Hardware Ray Tracing (Snapdragon 8 Gen 2/3/Elite = SM8550/SM8650/SM8750/SM8850, Dimensity 9200/9300/9400 = MT6985/MT6989/MT6991)
        boolean hasNativeRt = socUp.contains("SM8550") || socUp.contains("SM8650")
                || socUp.contains("SM8750") || socUp.contains("SM8850")
                || socUp.contains("MT6985") || socUp.contains("MT6989") || socUp.contains("MT6991");

        // Direct Power / Bypass Charging hardware node or vendor prop check
        boolean hasDirectDriveNode = new File(StrVault.s(StrVault.SYS_DISABLE_CHARGE)).exists();
        boolean hasBypassCharge = hasDirectDriveNode
                || new File(StrVault.s(StrVault.SYS_BYPASS_FLAG)).exists()
                || new File("/sys/class/power_supply/battery/input_suspend").exists()
                || new File("/sys/class/power_supply/battery/charging_enabled").exists()
                || new File("/sys/class/power_supply/battery/battery_charging_enabled").exists()
                || "1".equals(prop("ro.vivo.game_bypass_charge_support", ""))
                || "1".equals(prop(StrVault.s(StrVault.PROP_GAME_BYPASS_SUP), ""))
                || "1".equals(prop(StrVault.s(StrVault.PROP_ALL_BYPASS_SUP), ""));

        // High touch sampling rate hardware (Vivo TouchScreenManager / VTS)
        boolean hasTouchBoost = classExists("com.vivo.framework.touchscreen.TouchScreenManager")
                || !prop("ro.boottime.touch_property-set", "").isEmpty()
                || new File("/sys/touchscreen").exists()
                || new File("/proc/touchscreen").exists()
                || isQcom || isMtk;

        // 4D Game Vibration (com.vivo.vibrator4d package or Vivo vibrator HAL)
        boolean has4DShock = isPackageInstalled(ctx, StrVault.s(StrVault.PKG_VIBRATOR4D))
                || "1".equals(prop("persist.vivo.support.sound.vibrate", ""))
                || !prop("init.svc.vendor.vibrator-default", "").isEmpty();

        return new DeviceCapabilities(
                soc, solution.isEmpty() ? (isQcom ? "QCOM" : (isMtk ? "MTK" : "AUTO")) : solution,
                model, osVer, gpuVendor, qChipLabel,
                isQcom, isMtk, hasAdreno, hasMali,
                hasQChip, hasSuperRes, hasVaa, hasNativeRt,
                hasBypassCharge, hasDirectDriveNode, hasTouchBoost, has4DShock,
                true, true
        );
    }

    private static boolean hasDevfreqMatching(String sub) {
        try {
            File dir = new File("/sys/class/devfreq");
            File[] files = dir.listFiles();
            if (files == null) return false;
            for (File f : files) {
                if (f.getName().toLowerCase(Locale.US).contains(sub)) return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static boolean classExists(String name) {
        try {
            Class.forName(name, false, DeviceCapabilities.class.getClassLoader());
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isPackageInstalled(Context ctx, String pkg) {
        if (ctx == null) return false;
        try {
            ctx.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException ignored) {
            return false;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static String firstNonEmpty(String... vals) {
        for (String v : vals) {
            if (v != null && !v.trim().isEmpty()) return v.trim();
        }
        return "";
    }

    private static Method resolveSysPropGet() {
        try {
            return Class.forName("android.os.SystemProperties")
                    .getMethod("get", String.class, String.class);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String prop(String key, String def) {
        if (SYS_PROP_GET == null) return def;
        try {
            String v = (String) SYS_PROP_GET.invoke(null, key, def);
            return (v != null && !v.isEmpty()) ? v : def;
        } catch (Throwable ignored) {
            return def;
        }
    }
}
