/*
 * Copyright (c) 2026 M.KEMAL (Unsunfield). All Rights Reserved.
 * Source-available for viewing and transparency only.
 * Copying, modification, redistribution, reuse in other projects,
 * or commercial use is strictly prohibited without written permission.
 * See LICENSE in the repository root for full terms.
 */

package com.unsunfield.pixelshift.utils

/**
 * Utility class for security-related operations and native library interaction.
 */
object SecurityUtils {

    init {
        // Load the native library on initialization
        System.loadLibrary("pixelshift")
    }

    /**
     * Retrieves a sensitive secret from the native layer.
     * This secret is obfuscated in the C++ code and decoded at runtime.
     */
    external fun getNativeSecret(): String
}
