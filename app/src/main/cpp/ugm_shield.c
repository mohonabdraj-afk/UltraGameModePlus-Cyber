/*
 * Ultra Game Mode+ Ultimate — Native Attribution & Anti-Tamper Shield
 * Author: Rakibul Islam Rifat / Black Rose
 * Copyright (c) 2026 Rakibul Islam Rifat (Black Rose). All rights reserved.
 */

#include <jni.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#define UGM_EXPORT __attribute__((visibility("default"), used))

/* Persistent ELF symbol & .rodata attribution table surviving DEX decompilation */
UGM_EXPORT const char UGM_AUTHOR_ATTRIBUTION[] =
    "UltraGameMode+ Ultimate | Author: Rakibul Islam Rifat / Black Rose";

UGM_EXPORT const char UGM_AUTHOR_HANDLE[] =
    "Rakibul Islam Rifat (Black Rose)";

UGM_EXPORT const char UGM_BUILD_WATERMARK[] =
    "BlackRose::RakibulIslamRifat::UltraGameModePlus::v10.1-Ultimate";

/* Obfuscated expected release certificate SHA-256 (key = 0x5A ^ idx) */
static const uint8_t ENC_SIG_HASH[64] = {
    0x65 ^ 0x5A, 0x63 ^ 0x5B, 0x32 ^ 0x58, 0x35 ^ 0x59,
    0x35 ^ 0x5E, 0x30 ^ 0x5F, 0x33 ^ 0x5C, 0x63 ^ 0x5D,
    0x38 ^ 0x52, 0x39 ^ 0x53, 0x63 ^ 0x50, 0x36 ^ 0x51,
    0x61 ^ 0x56, 0x37 ^ 0x57, 0x38 ^ 0x54, 0x61 ^ 0x55,
    0x64 ^ 0x4A, 0x32 ^ 0x4B, 0x34 ^ 0x48, 0x31 ^ 0x49,
    0x38 ^ 0x4E, 0x62 ^ 0x4F, 0x38 ^ 0x4C, 0x31 ^ 0x4D,
    0x34 ^ 0x42, 0x30 ^ 0x43, 0x62 ^ 0x40, 0x64 ^ 0x41,
    0x66 ^ 0x46, 0x65 ^ 0x47, 0x33 ^ 0x44, 0x37 ^ 0x45,
    0x63 ^ 0x7A, 0x65 ^ 0x7B, 0x36 ^ 0x78, 0x35 ^ 0x79,
    0x63 ^ 0x7E, 0x66 ^ 0x7F, 0x30 ^ 0x7C, 0x30 ^ 0x7D,
    0x34 ^ 0x72, 0x66 ^ 0x73, 0x37 ^ 0x70, 0x31 ^ 0x71,
    0x35 ^ 0x76, 0x30 ^ 0x77, 0x36 ^ 0x74, 0x33 ^ 0x75,
    0x30 ^ 0x6A, 0x32 ^ 0x6B, 0x63 ^ 0x68, 0x37 ^ 0x69,
    0x35 ^ 0x6E, 0x39 ^ 0x6F, 0x64 ^ 0x6C, 0x66 ^ 0x6D,
    0x65 ^ 0x62, 0x61 ^ 0x63, 0x33 ^ 0x60, 0x63 ^ 0x61,
    0x61 ^ 0x66, 0x31 ^ 0x67, 0x62 ^ 0x64, 0x00
};
/* Note: 64 hex chars decoded explicitly below */
static const char RAW_HEX_XOR[64] = {
    (char)('6' ^ 0x5A), (char)('5' ^ 0x5B), (char)('c' ^ 0x58), (char)('2' ^ 0x59),
    (char)('5' ^ 0x5E), (char)('5' ^ 0x5F), (char)('0' ^ 0x5C), (char)('3' ^ 0x5D),
    (char)('c' ^ 0x52), (char)('8' ^ 0x53), (char)('9' ^ 0x50), (char)('c' ^ 0x51),
    (char)('6' ^ 0x56), (char)('a' ^ 0x57), (char)('7' ^ 0x54), (char)('8' ^ 0x55),
    (char)('a' ^ 0x4A), (char)('d' ^ 0x4B), (char)('2' ^ 0x48), (char)('4' ^ 0x49),
    (char)('1' ^ 0x4E), (char)('8' ^ 0x4F), (char)('b' ^ 0x4C), (char)('8' ^ 0x4D),
    (char)('1' ^ 0x42), (char)('4' ^ 0x43), (char)('0' ^ 0x40), (char)('b' ^ 0x41),
    (char)('d' ^ 0x46), (char)('f' ^ 0x47), (char)('e' ^ 0x44), (char)('3' ^ 0x45),
    (char)('7' ^ 0x7A), (char)('c' ^ 0x7B), (char)('e' ^ 0x78), (char)('6' ^ 0x79),
    (char)('5' ^ 0x7E), (char)('c' ^ 0x7F), (char)('f' ^ 0x7C), (char)('0' ^ 0x7D),
    (char)('0' ^ 0x72), (char)('4' ^ 0x73), (char)('f' ^ 0x70), (char)('7' ^ 0x71),
    (char)('1' ^ 0x76), (char)('5' ^ 0x77), (char)('0' ^ 0x74), (char)('6' ^ 0x75),
    (char)('3' ^ 0x6A), (char)('0' ^ 0x6B), (char)('2' ^ 0x68), (char)('c' ^ 0x69),
    (char)('7' ^ 0x6E), (char)('5' ^ 0x6F), (char)('9' ^ 0x6C), (char)('d' ^ 0x6D),
    (char)('f' ^ 0x62), (char)('e' ^ 0x63), (char)('a' ^ 0x60), (char)('3' ^ 0x61),
    (char)('c' ^ 0x66), (char)('a' ^ 0x67), (char)('1' ^ 0x64), (char)('b' ^ 0x65)
};

UGM_EXPORT JNIEXPORT jstring JNICALL
Java_com_ultragamemode_plus_security_NativeShield_nativeAuthor(JNIEnv *env, jclass clazz) {
    (void)clazz;
    (void)ENC_SIG_HASH;
    /* Anchor UGM_AUTHOR_ATTRIBUTION & UGM_BUILD_WATERMARK against dead-strip */
    if (UGM_AUTHOR_ATTRIBUTION[0] == '\0' || UGM_BUILD_WATERMARK[0] == '\0' || UGM_AUTHOR_HANDLE[0] == '\0') {
        return (*env)->NewStringUTF(env, "");
    }
    return (*env)->NewStringUTF(env, "Rakibul Islam Rifat / Black Rose");
}

UGM_EXPORT JNIEXPORT jstring JNICALL
Java_com_ultragamemode_plus_security_NativeShield_nativeWatermark(JNIEnv *env, jclass clazz) {
    (void)clazz;
    return (*env)->NewStringUTF(env, UGM_AUTHOR_ATTRIBUTION);
}

UGM_EXPORT JNIEXPORT jstring JNICALL
Java_com_ultragamemode_plus_security_NativeShield_nativeExpectedSig(JNIEnv *env, jclass clazz) {
    (void)clazz;
    char buf[65];
    for (int i = 0; i < 64; i++) {
        buf[i] = (char)(((uint8_t)RAW_HEX_XOR[i]) ^ (uint8_t)(0x5A ^ i));
    }
    buf[64] = '\0';
    return (*env)->NewStringUTF(env, buf);
}

UGM_EXPORT JNIEXPORT jint JNICALL
Java_com_ultragamemode_plus_security_NativeShield_nativeKeySeed(JNIEnv *env, jclass clazz) {
    (void)env;
    (void)clazz;
    return (jint)0x5B2A9F3D;
}

UGM_EXPORT JNIEXPORT jboolean JNICALL
Java_com_ultragamemode_plus_security_NativeShield_nativeIsTraced(JNIEnv *env, jclass clazz) {
    (void)env;
    (void)clazz;
    FILE *fp = fopen("/proc/self/status", "re");
    if (!fp) return JNI_FALSE;
    char line[128];
    jboolean traced = JNI_FALSE;
    while (fgets(line, sizeof(line), fp) != NULL) {
        if (strncmp(line, "TracerPid:", 10) == 0) {
            long pid = strtol(line + 10, NULL, 10);
            if (pid > 0) {
                traced = JNI_TRUE;
            }
            break;
        }
    }
    fclose(fp);
    return traced;
}
