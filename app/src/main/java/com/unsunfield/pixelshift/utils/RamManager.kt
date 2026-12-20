/*
 * Copyright (c) 2026 M.KEMAL (Unsunfield). All Rights Reserved.
 * Source-available for viewing and transparency only.
 * Copying, modification, redistribution, reuse in other projects,
 * or commercial use is strictly prohibited without written permission.
 * See LICENSE in the repository root for full terms.
 */

package com.unsunfield.pixelshift.utils

import android.app.ActivityManager
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RamManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager

    fun getAvailableRam(): Long {
        val memoryInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memoryInfo)
        return memoryInfo.availMem
    }

    fun isRamLow(): Boolean {
        val memoryInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memoryInfo)
        // Let's define "low" as less than 1.5GB available, or the system's lowMemory flag
        return memoryInfo.lowMemory || memoryInfo.availMem < 1500 * 1024 * 1024L
    }

    fun killBackgroundProcesses() {
        val runningAppProcesses = activityManager.runningAppProcesses ?: return
        val myPackageName = context.packageName
        
        for (process in runningAppProcesses) {
            if (process.pkgList != null && process.pkgList.isNotEmpty()) {
                for (pkg in process.pkgList) {
                    if (pkg != myPackageName) {
                        activityManager.killBackgroundProcesses(pkg)
                    }
                }
            }
        }
    }
}
