package com.adamfoerster.mdhabits.di

import com.adamfoerster.mdhabits.core.platform.AppInfo
import com.adamfoerster.mdhabits.core.settings.AppSettings
import com.adamfoerster.mdhabits.core.domain.repository.HealthDataSource
import com.adamfoerster.mdhabits.core.domain.repository.ReminderScheduler
import com.adamfoerster.mdhabits.core.domain.repository.UnsupportedHealthDataSource
import com.adamfoerster.mdhabits.core.domain.repository.UnsupportedReminderScheduler
import com.adamfoerster.mdhabits.core.platform.DesktopAppInfo
import com.adamfoerster.mdhabits.core.platform.DesktopAppSettings
import com.adamfoerster.mdhabits.core.platform.DesktopNoteCacheStorage
import com.adamfoerster.mdhabits.core.platform.DesktopVaultFileSystem
import com.adamfoerster.mdhabits.core.platform.DesktopVaultPicker
import com.adamfoerster.mdhabits.core.data.storage.NoteCacheStorage
import com.adamfoerster.mdhabits.core.data.storage.VaultFileSystem
import com.adamfoerster.mdhabits.core.presentation.VaultPicker
import org.koin.core.module.Module
import org.koin.dsl.module

actual fun platformModule(): Module = module {
    single<AppSettings> { DesktopAppSettings() }
    single<AppInfo> { DesktopAppInfo() }
    single<VaultPicker> { DesktopVaultPicker() }
    single<HealthDataSource> { UnsupportedHealthDataSource }
    single<ReminderScheduler> { UnsupportedReminderScheduler }
    single<VaultFileSystem>(PlatformVault) { DesktopVaultFileSystem(get()) }
    single<NoteCacheStorage> { DesktopNoteCacheStorage() }
}
