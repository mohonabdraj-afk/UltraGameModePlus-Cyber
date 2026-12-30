/*
 * Ultra Game Mode+ Ultimate — Native JNI Attribution & Anti-Tamper Bridge
 * Author: Rakibul Islam Rifat / Black Rose
 * Copyright (c) 2026 Rakibul Islam Rifat (Black Rose). All rights reserved.
 */
package com.ultragamemode.plus.security;

import java.io.BufferedReader;
import java.io.FileReader;
import java.nio.charset.StandardCharsets;

/**
 * Bridges to libugm_shield.so (compiled arm64-v8a ELF with persistent author symbols)
 * with zero-crash fallback when invoked inside foreign hooked processes (e.g. GameCube).
 */
public final class NativeShield {
    private static final int FALLBACK_SEED = 0x5B2A9F3D;
    private static final boolean NATIVE_LOADED;

    /* XOR-encoded expected SHA-256 (0x5A ^ idx) — matches ugm_shield.c RAW_HEX_XOR */
    private static final byte[] FALLBACK_SIG_XOR = new byte[]{
            0x6c, 0x6e, 0x3b, 0x6b, 0x6b, 0x6a, 0x6c, 0x6e,
            0x31, 0x6b, 0x69, 0x32, 0x60, 0x36, 0x63, 0x6d,
            0x2b, 0x2f, 0x7a, 0x7d, 0x7f, 0x77, 0x2e, 0x75,
            0x73, 0x77, 0x70, 0x23, 0x22, 0x21, 0x21, 0x76,
            0x4d, 0x18, 0x1d, 0x4f, 0x4b, 0x1c, 0x1a, 0x4d,
            0x42, 0x47, 0x16, 0x46, 0x47, 0x42, 0x44, 0x43,
            0x59, 0x5b, 0x5a, 0x0a, 0x59, 0x5a, 0x55, 0x09,
            0x04, 0x06, 0x01, 0x52, 0x05, 0x06, 0x55, 0x07
    };

    static {
        boolean ok = false;
        try {
            System.loadLibrary("ugm_shield");
            ok = true;
        } catch (Throwable ignored) {
        }
        NATIVE_LOADED = ok;
    }

    private NativeShield() {}

    public static boolean isNativeLoaded() {
        return NATIVE_LOADED;
    }

    public static String author() {
        if (NATIVE_LOADED) {
            try {
                String a = nativeAuthor();
                if (a != null && !a.isEmpty()) return a;
            } catch (Throwable ignored) {}
        }
        return "Rakibul Islam Rifat / Black Rose";
    }

    public static String watermark() {
        if (NATIVE_LOADED) {
            try {
                String w = nativeWatermark();
                if (w != null && !w.isEmpty()) return w;
            } catch (Throwable ignored) {}
        }
        return "UltraGameMode+ Ultimate | Author: Rakibul Islam Rifat / Black Rose";
    }

    public static String expectedSig() {
        String buildHash = com.ultragamemode.plus.BuildConfig.APP_SIGNATURE_HASH;
        if (buildHash != null && buildHash.length() == 64) {
            return buildHash;
        }
        byte[] out = new byte[64];
        for (int i = 0; i < 64; i++) {
            out[i] = (byte) ((FALLBACK_SIG_XOR[i] & 0xFF) ^ (0x5A ^ i));
        }
        return new String(out, StandardCharsets.US_ASCII);
    }

    public static int keySeed() {
        if (NATIVE_LOADED) {
            try {
                return nativeKeySeed();
            } catch (Throwable ignored) {}
        }
        return FALLBACK_SEED;
    }

    public static boolean isTraced() {
        if (NATIVE_LOADED) {
            try {
                return nativeIsTraced();
            } catch (Throwable ignored) {}
        }
        try (BufferedReader br = new BufferedReader(new FileReader("/proc/self/status"))) {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.startsWith("TracerPid:")) {
                    String val = line.substring(10).trim();
                    return !val.isEmpty() && !"0".equals(val);
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static native String nativeAuthor();
    private static native String nativeWatermark();
    private static native String nativeExpectedSig();
    private static native int nativeKeySeed();
    private static native boolean nativeIsTraced();
}
