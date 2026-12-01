package com.phonebrowser.app

import android.app.Application
import android.os.Build
import com.phonebrowser.app.browser.BrowserSlotManager
import com.phonebrowser.app.data.storage.ProfileRepository
import com.phonebrowser.app.proxy.ProxyManager
import com.phonebrowser.app.proxy.ProxyPrerequisiteMonitor

class PhoneBrowserApp : Application() {

    lateinit var repository: ProfileRepository
        private set
    lateinit var proxyManager: ProxyManager
        private set
    lateinit var slotManager: BrowserSlotManager
        private set
    lateinit var prerequisiteMonitor: ProxyPrerequisiteMonitor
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
        // Isolated :browser0/:browser1/:browser2 processes stay lean for GeckoView.
        if (!processName.contains(":")) {
            repository = ProfileRepository(this)
            proxyManager = ProxyManager(repository)
            slotManager = BrowserSlotManager(this, repository, proxyManager)
            prerequisiteMonitor = ProxyPrerequisiteMonitor(this, repository)
        }
    }

    companion object {
        lateinit var instance: PhoneBrowserApp
            private set
    }
}
