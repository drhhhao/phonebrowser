package com.phonebrowser.app.browser

import com.phonebrowser.app.data.model.SavedTabRecord
import java.util.concurrent.atomic.AtomicReference

/**
 * Pure-Kotlin state tracker for [BrowserActivity]'s hot-relay persistence optimizations:
 * 1. Atomic tab-snapshot deduplication across `launchContainerSwitch()`, `onPause()`, `onStop()`,
 *    `persistTabsAsync()`, and `shutdownProfileProcess()` (eliminating 5x synchronous disk writes).
 * 2. Pre-switch session-flush and cookie-export overlap decisions, including strict invalidation
 *    on `onResume()` (after a failed/blocked container switch) and fallback retry when an in-flight
 *    pre-switch cookie export completes without persisting to main-process SQLite.
 */
internal class BrowserSwitchStateTracker(
    private val clockMs: () -> Long,
    private val freshPreSwitchCookieTtlMs: Long = 5_000L,
    private val recentSessionFlushTtlMs: Long = 3_000L,
    private val recentPauseFlushTtlMs: Long = 1_000L
) {
    sealed class PersistedTabState {
        data object Unknown : PersistedTabState()
        data object Cleared : PersistedTabState()
        data class Saved(
            val records: List<SavedTabRecord>,
            val activeIndex: Int
        ) : PersistedTabState()
    }

    enum class ShutdownCookieAction {
        SKIP_FRESH,
        JOIN_IN_FLIGHT,
        EXPORT_NOW
    }

    private val persistedTabState = AtomicReference<PersistedTabState>(PersistedTabState.Unknown)

    var lastNavigationAtMs: Long = 0L
        private set
    var lastSessionFlushAtMs: Long = 0L
        private set
    var inFlightSwitchCookieExport: Boolean = false
        private set
    var inFlightSwitchCookieExportRequestId: String? = null
        private set
    var lastSwitchCookieExportStartedAtMs: Long = 0L
        private set
    var lastSwitchCookieExportCompletedAtMs: Long = 0L
        private set

    fun shouldSkipSaveTabs(records: List<SavedTabRecord>, activeIndex: Int): Boolean {
        val current = persistedTabState.get()
        return current is PersistedTabState.Saved &&
            current.activeIndex == activeIndex &&
            current.records == records
    }

    fun markTabsSaved(records: List<SavedTabRecord>, activeIndex: Int) {
        persistedTabState.set(PersistedTabState.Saved(records.toList(), activeIndex))
    }

    fun shouldSkipClearTabs(): Boolean = persistedTabState.get() === PersistedTabState.Cleared

    fun markTabsCleared() {
        persistedTabState.set(PersistedTabState.Cleared)
    }

    fun recordNavigation() {
        lastNavigationAtMs = clockMs()
    }

    fun recordSessionFlush() {
        lastSessionFlushAtMs = clockMs()
    }

    fun isSessionRecentlyFlushedForPause(): Boolean {
        val now = clockMs()
        return lastSessionFlushAtMs > 0L &&
            (now - lastSessionFlushAtMs) in 0L..recentPauseFlushTtlMs &&
            lastNavigationAtMs <= lastSessionFlushAtMs
    }

    fun isSessionRecentlyFlushedForShutdown(): Boolean {
        val now = clockMs()
        return lastSessionFlushAtMs > 0L &&
            (now - lastSessionFlushAtMs) in 0L..recentSessionFlushTtlMs &&
            lastNavigationAtMs <= lastSessionFlushAtMs
    }

    /**
     * Called from `BrowserActivity.onResume()`.
     * If a container switch was aborted/blocked (e.g. IP collision) and the user returned to this
     * container, any earlier pre-switch cookie export or session flush MUST be invalidated so
     * subsequent SPA/XHR logins or form edits are never skipped on the next switch or close.
     */
    fun onActivityResumed() {
        lastSwitchCookieExportCompletedAtMs = 0L
        lastSessionFlushAtMs = 0L
    }

    fun hasFreshPreSwitchCookieExport(): Boolean {
        val now = clockMs()
        val completedAt = lastSwitchCookieExportCompletedAtMs
        return completedAt > 0L &&
            (now - completedAt) in 0L..freshPreSwitchCookieTtlMs &&
            lastNavigationAtMs <= lastSwitchCookieExportStartedAtMs
    }

    fun tryBeginPreSwitchCookieExport(requestId: String): Boolean {
        if (inFlightSwitchCookieExport || hasFreshPreSwitchCookieExport()) {
            return false
        }
        inFlightSwitchCookieExport = true
        inFlightSwitchCookieExportRequestId = requestId
        lastSwitchCookieExportStartedAtMs = clockMs()
        return true
    }

    /**
     * Completes an active pre-switch export matching [requestId].
     * Returns `true` iff [requestId] matched the currently in-flight export.
     */
    fun completePreSwitchCookieExport(requestId: String, savedToMain: Boolean): Boolean {
        if (!inFlightSwitchCookieExport || inFlightSwitchCookieExportRequestId != requestId) {
            return false
        }
        inFlightSwitchCookieExport = false
        inFlightSwitchCookieExportRequestId = null
        if (savedToMain) {
            lastSwitchCookieExportCompletedAtMs = clockMs()
        }
        return true
    }

    /**
     * Aborts any currently in-flight pre-switch cookie export (e.g., native messaging port disconnect).
     * Returns the aborted requestId if one was active, or `null`.
     */
    fun abortInFlightPreSwitchCookieExport(): String? {
        val activeId = inFlightSwitchCookieExportRequestId
        if (!inFlightSwitchCookieExport || activeId == null) return null
        inFlightSwitchCookieExport = false
        inFlightSwitchCookieExportRequestId = null
        return activeId
    }

    fun decideShutdownCookieAction(): ShutdownCookieAction {
        if (hasFreshPreSwitchCookieExport()) {
            return ShutdownCookieAction.SKIP_FRESH
        }
        if (inFlightSwitchCookieExport && lastNavigationAtMs <= lastSwitchCookieExportStartedAtMs) {
            return ShutdownCookieAction.JOIN_IN_FLIGHT
        }
        return ShutdownCookieAction.EXPORT_NOW
    }
}
