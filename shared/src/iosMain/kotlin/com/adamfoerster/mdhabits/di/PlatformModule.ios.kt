package com.adamfoerster.mdhabits.di

import com.adamfoerster.mdhabits.core.platform.AppInfo
import com.adamfoerster.mdhabits.core.settings.AppSettings
import com.adamfoerster.mdhabits.core.domain.repository.HealthDataSource
import com.adamfoerster.mdhabits.core.domain.repository.ReminderScheduler
import com.adamfoerster.mdhabits.core.domain.repository.UnsupportedHealthDataSource
import com.adamfoerster.mdhabits.core.platform.IosReminderScheduler
import com.adamfoerster.mdhabits.core.platform.IosAppInfo
import com.adamfoerster.mdhabits.core.platform.IosAppSettings
import com.adamfoerster.mdhabits.core.platform.IosNoteCacheStorage
import com.adamfoerster.mdhabits.core.platform.IosVaultFileSystem
import com.adamfoerster.mdhabits.core.platform.IosVaultPicker
import com.adamfoerster.mdhabits.core.data.storage.NoteCacheStorage
import com.adamfoerster.mdhabits.core.data.storage.VaultFileSystem
import com.adamfoerster.mdhabits.core.presentation.VaultPicker
import org.koin.core.module.Module
import org.koin.dsl.module

actual fun platformModule(): Module = module {
    single<AppSettings> { IosAppSettings() }
    single<AppInfo> { IosAppInfo() }
    single<VaultPicker> { IosVaultPicker() }
    single<HealthDataSource> { UnsupportedHealthDataSource }
    single<ReminderScheduler> { IosReminderScheduler() }
    single<VaultFileSystem>(PlatformVault) { IosVaultFileSystem(get()) }
    single<NoteCacheStorage> { IosNoteCacheStorage() }
}
