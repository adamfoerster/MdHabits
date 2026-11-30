package com.adamfoerster.mdhabits.di

import com.adamfoerster.mdhabits.core.platform.AppInfo
import com.adamfoerster.mdhabits.core.settings.AppSettings
import com.adamfoerster.mdhabits.domain.repository.HealthDataSource
import com.adamfoerster.mdhabits.domain.repository.ReminderScheduler
import com.adamfoerster.mdhabits.platform.AndroidReminderScheduler
import com.adamfoerster.mdhabits.platform.AndroidAppInfo
import com.adamfoerster.mdhabits.platform.AndroidAppSettings
import com.adamfoerster.mdhabits.platform.AndroidHealthConnectSource
import com.adamfoerster.mdhabits.platform.AndroidVaultBridge
import com.adamfoerster.mdhabits.platform.AndroidNoteCacheStorage
import com.adamfoerster.mdhabits.platform.AndroidVaultFileSystem
import com.adamfoerster.mdhabits.platform.AndroidVaultPicker
import com.adamfoerster.mdhabits.core.data.storage.NoteCacheStorage
import com.adamfoerster.mdhabits.core.data.storage.VaultFileSystem
import com.adamfoerster.mdhabits.core.data.storage.VaultPicker
import org.koin.core.module.Module
import org.koin.dsl.module

actual fun platformModule(): Module = module {
    single<AppSettings> {
        AndroidAppSettings(
            requireNotNull(AndroidVaultBridge.appContext) { "AndroidVaultBridge.appContext not set" },
        )
    }
    single<AppInfo> {
        AndroidAppInfo(
            requireNotNull(AndroidVaultBridge.appContext) { "AndroidVaultBridge.appContext not set" },
        )
    }
    single<VaultPicker> { AndroidVaultPicker() }
    single<HealthDataSource> {
        AndroidHealthConnectSource(
            requireNotNull(AndroidVaultBridge.appContext) { "AndroidVaultBridge.appContext not set" },
        )
    }
    single<ReminderScheduler> {
        AndroidReminderScheduler(
            requireNotNull(AndroidVaultBridge.appContext) { "AndroidVaultBridge.appContext not set" },
        )
    }
    single<VaultFileSystem>(PlatformVault) {
        AndroidVaultFileSystem(
            requireNotNull(AndroidVaultBridge.appContext) { "AndroidVaultBridge.appContext not set" },
            get(),
        )
    }
    single<NoteCacheStorage> {
        AndroidNoteCacheStorage(
            requireNotNull(AndroidVaultBridge.appContext) { "AndroidVaultBridge.appContext not set" },
        )
    }
}
