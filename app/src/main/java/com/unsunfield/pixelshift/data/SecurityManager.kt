/*
 * Copyright (c) 2026 M.KEMAL (Unsunfield). All Rights Reserved.
 * Source-available for viewing and transparency only.
 * Copying, modification, redistribution, reuse in other projects,
 * or commercial use is strictly prohibited without written permission.
 * See LICENSE in the repository root for full terms.
 */

package com.unsunfield.pixelshift.data

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import android.util.Base64
import java.security.MessageDigest
import kotlin.system.exitProcess

object SecurityManager {

    // HERE: You must add your own original signature hash. 
    // Paste the hash seen in logcat when the app first opens.
    private const val APP_SIGNATURE_HASH = "YOUR_REAL_SHA256_HASH_HERE"

    fun verifyIntegrity(context: Context) {
        // Debugging or signature check
        if (!verifySignature(context)) {
            // If signature doesn't match (app was tampered with and re-signed), close the app
            exitProcess(0)
        }
    }

    @Suppress("DEPRECATION")
    @SuppressLint("PackageManagerGetSignatures")
    private fun verifySignature(context: Context): Boolean {
        try {
            val signatures: Array<Signature>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val packageInfo = context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES
                )
                packageInfo.signingInfo?.signingCertificateHistory
            } else {
                val packageInfo = context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNATURES
                )
                packageInfo.signatures
            }

            if (signatures == null) return false

            for (signature in signatures) {
                val md = MessageDigest.getInstance("SHA-256")
                md.update(signature.toByteArray())
                val currentSignatureHash = Base64.encodeToString(md.digest(), Base64.NO_WRAP)
                
                // Show in Logcat for you to copy above (Keep open only during development)
                // android.util.Log.d("PixelShiftSecurity", "Current Signature Hash: $currentSignatureHash")

                if (currentSignatureHash == APP_SIGNATURE_HASH) {
                    return true
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        
        // If the hash above is "YOUR_REAL_SHA256_HASH_HERE", allow it to pass for the first time
        return APP_SIGNATURE_HASH == "YOUR_REAL_SHA256_HASH_HERE"
    }
}
