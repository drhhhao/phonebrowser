package com.phonebrowser.app

import android.app.Application
import android.os.Build
import android.os.LocaleList
import com.phonebrowser.app.browser.BrowserSlotManager
import com.phonebrowser.app.browser.GeckoConfigBuilder
import com.phonebrowser.app.data.storage.ProfileRepository
import com.phonebrowser.app.proxy.ProxyManager
import com.phonebrowser.app.proxy.ProxyPrerequisiteMonitor
import com.phonebrowser.app.update.AppUpdateManager
import java.util.Locale

class PhoneBrowserApp : Application() {

    lateinit var repository: ProfileRepository
        private set
    lateinit var proxyManager: ProxyManager
        private set
    lateinit var slotManager: BrowserSlotManager
        private set
    lateinit var prerequisiteMonitor: ProxyPrerequisiteMonitor
        private set
    lateinit var updateManager: AppUpdateManager
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this

        val processName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            getProcessName()
        } else {
            packageName
        }

        // Only initialize DB & Proxy engine inside the main UI process.
        // Isolated :browser* and GeckoView :tab* child processes stay lean and never touch
        // main-process singletons; they only read active_locales.txt before Gecko loads so
        // SpiderMonkey Intl and untagged document langGroups never inherit the host OS locale.
        if (!processName.contains(":")) {
            repository = ProfileRepository(this)
            proxyManager = ProxyManager(repository)
            slotManager = BrowserSlotManager(this, repository, proxyManager)
            prerequisiteMonitor = ProxyPrerequisiteMonitor(this, repository)
            prerequisiteMonitor.onNetworkEnvironmentChanged = {
                proxyManager.bumpNetworkEpoch()
            }
            updateManager = AppUpdateManager(this)
        } else if (processName.contains(":browser") || processName.contains(":tab")) {
            applyActiveProfileLocalesForChildProcess()
        }
    }

    private fun applyActiveProfileLocalesForChildProcess() {
        runCatching {
            val locales = GeckoConfigBuilder.readActiveLocalesFile(filesDir)
            if (locales.isEmpty()) return
            val primary = Locale.forLanguageTag(locales.first())
            Locale.setDefault(primary)
            val list = LocaleList.forLanguageTags(locales.joinToString(","))
            LocaleList.setDefault(list)
            val cfg = resources.configuration
            cfg.setLocales(list)
            @Suppress("DEPRECATION")
            resources.updateConfiguration(cfg, resources.displayMetrics)
        }
    }

    companion object {
        lateinit var instance: PhoneBrowserApp
            private set
    }
}
