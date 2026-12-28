package com.mapscoms.wear.di

import android.content.Context
import com.mapscoms.wear.data.TransitDataRepository
import com.mapscoms.wear.haptics.AndroidHapticsDriver
import com.mapscoms.wear.haptics.HapticsDriver
import com.mapscoms.wear.haptics.VibrationAlertManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object WearModule {

    @Provides
    @Singleton
    fun provideTransitDataRepository(): TransitDataRepository {
        return TransitDataRepository()
    }

    @Provides
    @Singleton
    fun provideHapticsDriver(
        @ApplicationContext context: Context
    ): HapticsDriver {
        return AndroidHapticsDriver(context)
    }

    @Provides
    @Singleton
    fun provideVibrationAlertManager(
        driver: HapticsDriver
    ): VibrationAlertManager {
        return VibrationAlertManager(driver)
    }
}
