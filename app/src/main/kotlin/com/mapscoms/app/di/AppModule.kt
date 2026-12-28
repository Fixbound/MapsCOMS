package com.mapscoms.app.di

import android.content.Context
import com.mapscoms.app.data.SettingsRepository
import com.mapscoms.app.data.TransitDataRepository
import com.mapscoms.app.diagnostic.DefaultPhoneDiagnosticProvider
import com.mapscoms.app.diagnostic.PhoneDiagnosticProvider
import com.mapscoms.app.network.PlayServicesWearTransport
import com.mapscoms.app.network.WearDataSender
import com.mapscoms.app.network.WearTransport
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideApplicationScope(): CoroutineScope {
        return CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }

    @Provides
    @Singleton
    fun provideTransitDataRepository(
        applicationScope: CoroutineScope
    ): TransitDataRepository {
        return TransitDataRepository(scope = applicationScope)
    }

    @Provides
    @Singleton
    fun providePhoneDiagnosticProvider(
        impl: DefaultPhoneDiagnosticProvider
    ): PhoneDiagnosticProvider {
        return impl
    }

    @Provides
    @Singleton
    fun provideSettingsRepository(
        @ApplicationContext context: Context,
        applicationScope: CoroutineScope
    ): SettingsRepository {
        return SettingsRepository(context = context, scope = applicationScope)
    }

    @Provides
    @Singleton
    fun provideWearTransport(
        @ApplicationContext context: Context
    ): WearTransport {
        return PlayServicesWearTransport(context)
    }

    @Provides
    @Singleton
    fun provideWearDataSender(
        transport: WearTransport,
        applicationScope: CoroutineScope
    ): WearDataSender {
        return WearDataSender(transport = transport, scope = applicationScope)
    }
}
