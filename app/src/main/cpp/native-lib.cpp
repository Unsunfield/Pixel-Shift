/*
 * Copyright (c) 2026 M.KEMAL (Unsunfield). All Rights Reserved.
 * Source-available for viewing and transparency only.
 * Copying, modification, redistribution, reuse in other projects,
 * or commercial use is strictly prohibited without written permission.
 * See LICENSE in the repository root for full terms.
 */

#include <jni.h>
#include <string>

// Simple XOR key for obfuscation
static const char XOR_KEY = 0x42;

// Function to de-obfuscate strings in memory
static std::string decode(const std::string &encoded) {
    std::string decoded = encoded;
    for (size_t i = 0; i < encoded.length(); ++i) {
        decoded[i] = encoded[i] ^ XOR_KEY;
    }
    return decoded;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_unsunfield_pixelshift_utils_SecurityUtils_getNativeSecret(
        JNIEnv* env,
        jobject /* this */) {

    // Obfuscated secret (e.g., "PixelShiftSecret" XOR'ed with 0x42)
    // P -> 0x50 ^ 0x42 = 0x12
    // i -> 0x69 ^ 0x42 = 0x2B
    // ...
    // For this example, let's just use a placeholder that will be decoded.
    std::string encoded_secret = "\x32\x2B\x3A\x27\x2E\x11\x2A\x2B\x24\x36\x11\x11\x32\x27\x21\x30\x27\x36"; // "PixelShift_Secret" (mock)

    return env->NewStringUTF(decode(encoded_secret).c_str());
}
