package com.phonebrowser.app.browser

import java.util.UUID

/**
 * Pure state coordinator for `:browser0` cookie startup import, manual import confirmation,
 * and premature-sync protection in [BrowserActivity].
 */
internal class BrowserCookieSyncCoordinator(
    rawInitialSavedCookies: String,
    private val idGenerator: () -> String = { UUID.randomUUID().toString() }
) {
    private val initialSavedCookies: String = rawInitialSavedCookies.trim().let { trimmed ->
        if (trimmed.isEmpty() || trimmed == "[]") "" else trimmed
    }

    var startupImportInitiated: Boolean = false
        private set

    var pendingStartupCookieImport: Boolean = false
        private set

    var startupCookieImportRequestId: String? = null
        private set

    private val pendingManualCookieImports = LinkedHashMap<String, String>()

    sealed interface ConfigAppliedAction {
        data object OpenTabsImmediately : ConfigAppliedAction
        data class SendStartupImport(val requestId: String, val cookiesJson: String) : ConfigAppliedAction
        data object DeferStartupImportUntilPortConnect : ConfigAppliedAction
        data object Ignore : ConfigAppliedAction
    }

    sealed interface StartupImportResult {
        data class Completed(val ok: Boolean, val cookiesJson: String) : StartupImportResult
        data object Ignored : StartupImportResult
    }

    data class ManualImportResult(
        val matched: Boolean,
        val payloadToPersist: String?
    )

    fun onConfigApplied(hasPort: Boolean, initialTabsAlreadyStarted: Boolean): ConfigAppliedAction {
        if (initialTabsAlreadyStarted) return ConfigAppliedAction.Ignore
        if (initialSavedCookies.isEmpty()) {
            return ConfigAppliedAction.OpenTabsImmediately
        }
        if (startupImportInitiated) {
            return ConfigAppliedAction.Ignore
        }
        startupImportInitiated = true
        return if (hasPort) {
            val reqId = idGenerator()
            startupCookieImportRequestId = reqId
            pendingStartupCookieImport = false
            ConfigAppliedAction.SendStartupImport(reqId, initialSavedCookies)
        } else {
            pendingStartupCookieImport = true
            ConfigAppliedAction.DeferStartupImportUntilPortConnect
        }
    }

    fun onPortConnected(shuttingDown: Boolean): ConfigAppliedAction.SendStartupImport? {
        if (shuttingDown || !pendingStartupCookieImport || initialSavedCookies.isEmpty()) {
            return null
        }
        pendingStartupCookieImport = false
        val reqId = idGenerator()
        startupCookieImportRequestId = reqId
        return ConfigAppliedAction.SendStartupImport(reqId, initialSavedCookies)
    }

    fun onStartupImportSendFailed(requestId: String) {
        if (startupCookieImportRequestId == requestId) {
            startupCookieImportRequestId = null
            pendingStartupCookieImport = true
        }
    }

    fun onStartupImportResponse(requestId: String, ok: Boolean): StartupImportResult {
        if (requestId.isBlank() || requestId != startupCookieImportRequestId) {
            return StartupImportResult.Ignored
        }
        startupCookieImportRequestId = null
        pendingStartupCookieImport = false
        return StartupImportResult.Completed(ok = ok, cookiesJson = initialSavedCookies)
    }

    fun registerManualImport(cookiesJson: String): String {
        val reqId = idGenerator()
        if (pendingManualCookieImports.size >= MAX_PENDING_MANUAL_IMPORTS) {
            val oldestKey = pendingManualCookieImports.keys.firstOrNull()
            if (oldestKey != null) pendingManualCookieImports.remove(oldestKey)
        }
        pendingManualCookieImports[reqId] = cookiesJson
        return reqId
    }

    fun onManualImportSendFailed(requestId: String) {
        pendingManualCookieImports.remove(requestId)
    }

    fun onManualImportResponse(requestId: String, ok: Boolean): ManualImportResult {
        if (requestId.isBlank()) return ManualImportResult(matched = false, payloadToPersist = null)
        val payload = pendingManualCookieImports.remove(requestId)
            ?: return ManualImportResult(matched = false, payloadToPersist = null)
        return ManualImportResult(
            matched = true,
            payloadToPersist = if (ok && payload.isNotBlank()) payload else null
        )
    }

    fun onPortDisconnected() {
        pendingManualCookieImports.clear()
        if (startupCookieImportRequestId != null) {
            startupCookieImportRequestId = null
            pendingStartupCookieImport = true
        }
    }

    fun canSafelySyncCookiesToMainProcess(
        extensionApplied: Boolean,
        hasPort: Boolean,
        initialTabsReady: Boolean
    ): Boolean {
        return extensionApplied &&
            hasPort &&
            initialTabsReady &&
            startupCookieImportRequestId == null &&
            !pendingStartupCookieImport
    }

    companion object {
        private const val MAX_PENDING_MANUAL_IMPORTS = 16
    }
}
