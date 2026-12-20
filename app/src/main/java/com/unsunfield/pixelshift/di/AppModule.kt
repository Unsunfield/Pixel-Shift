/*
 * Copyright (c) 2026 M.KEMAL (Unsunfield). All Rights Reserved.
 * Source-available for viewing and transparency only.
 * Copying, modification, redistribution, reuse in other projects,
 * or commercial use is strictly prohibited without written permission.
 * See LICENSE in the repository root for full terms.
 */

package com.unsunfield.pixelshift.di

import android.content.Context
import com.unsunfield.pixelshift.data.GpuPixelShiftEngine
import com.unsunfield.pixelshift.data.MediaRepository
import com.unsunfield.pixelshift.data.SettingsRepository
import com.unsunfield.pixelshift.data.StabilityManager
import com.unsunfield.pixelshift.domain.ImageProcessor
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideGpuPixelShiftEngine(): GpuPixelShiftEngine = GpuPixelShiftEngine()

    @Provides
    @Singleton
    fun provideSettingsRepository(@ApplicationContext context: Context): SettingsRepository =
        SettingsRepository(context)

    @Provides
    @Singleton
    fun provideStabilityManager(@ApplicationContext context: Context): StabilityManager =
        StabilityManager(context)

    @Provides
    @Singleton
    fun provideMediaRepository(@ApplicationContext context: Context): MediaRepository =
        MediaRepository(context)

    @Provides
    @Singleton
    fun provideImageProcessor(
        @ApplicationContext context: Context,
        gpuEngine: GpuPixelShiftEngine
    ): ImageProcessor = ImageProcessor(context, gpuEngine)
}
