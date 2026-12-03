package com.phonebrowser.app.browser

import android.content.ComponentCallbacks2

/**
 * Pure state-machine & policy helper for GeckoSession foreground/background activation,
 * priority hints, active live-session LRU capping, media-playback protection, and
 * [ComponentCallbacks2.onTrimMemory] response inside `:browser0`.
 *
 * Kept free of Android/GeckoRuntime instances so every branch is deterministically unit-testable.
 */
internal class BrowserSessionLifecycleController(
    val maxLiveSessions: Int = DEFAULT_MAX_LIVE_SESSIONS,
    val backgroundDeactivateGraceMs: Long = DEFAULT_BACKGROUND_DEACTIVATE_GRACE_MS
) {

    data class TabSnapshot(
        val id: String,
        val isOpen: Boolean,
        val isStartPage: Boolean,
        val isPendingLazyRestore: Boolean
    )

    data class SessionActivationDirective(
        val tabId: String,
        val active: Boolean,
        val highPriority: Boolean
    )

    enum class TrimMemoryAction {
        NONE,
        CLEAR_FAVICONS_ONLY,
        CLEAR_FAVICONS_AND_HIBERNATE_BACKGROUND
    }

    private var touchSeq: Long = 0L
    private val lastTouchedSeq = HashMap<String, Long>()
    private val playingMediaTabIds = HashSet<String>()

    var isActivityStopped: Boolean = false
        private set

    fun onActivityStarted() {
        isActivityStopped = false
    }

    fun onActivityStopped() {
        isActivityStopped = true
    }

    fun onTabActivated(tabId: String) {
        if (tabId.isBlank()) return
        touchSeq += 1L
        lastTouchedSeq[tabId] = touchSeq
    }

    fun onTabCreatedInBackground(tabId: String) {
        if (tabId.isBlank()) return
        // Background-created tabs start with seq 0 so actively visited tabs are preferred on eviction.
        lastTouchedSeq.putIfAbsent(tabId, 0L)
    }

    fun onTabRemoved(tabId: String) {
        lastTouchedSeq.remove(tabId)
        playingMediaTabIds.remove(tabId)
    }

    fun onTabHibernated(tabId: String) {
        playingMediaTabIds.remove(tabId)
    }

    fun setMediaPlaying(tabId: String, playing: Boolean) {
        if (tabId.isBlank()) return
        if (playing) {
            playingMediaTabIds.add(tabId)
        } else {
            playingMediaTabIds.remove(tabId)
        }
    }

    fun isMediaPlaying(tabId: String): Boolean = playingMediaTabIds.contains(tabId)

    fun hasAnyPlayingMedia(): Boolean = playingMediaTabIds.isNotEmpty()

    /**
     * Computes the desired `(active, highPriority)` directives for all open (or about-to-open) tabs.
     *
     * - When in foreground: ONLY the active non-start-page tab receives `active=true, highPriority=true`;
     *   all other open tabs (and an active start-page tab) receive `active=false, highPriority=false`.
     * - When stopped: no tab is promoted to active/highPriority; non-media open tabs are deactivated.
     */
    fun computeForegroundDirectives(
        tabs: List<TabSnapshot>,
        activeTabId: String?,
        pendingOpenTabId: String? = null
    ): List<SessionActivationDirective> {
        val out = ArrayList<SessionActivationDirective>(tabs.size)
        for (tab in tabs) {
            if (!tab.isOpen && tab.id != pendingOpenTabId) continue
            if (isActivityStopped) {
                if (!playingMediaTabIds.contains(tab.id)) {
                    out.add(SessionActivationDirective(tab.id, active = false, highPriority = false))
                }
            } else {
                val isForegroundWebTab = tab.id == activeTabId && !tab.isStartPage
                out.add(
                    SessionActivationDirective(
                        tabId = tab.id,
                        active = isForegroundWebTab,
                        highPriority = isForegroundWebTab
                    )
                )
            }
        }
        return out
    }

    /**
     * Computes deactivation directives after the background grace window elapses in `onStop()`.
     * Returns empty if the Activity has already returned to foreground via `onStart()`.
     * Tabs with active media playback are intentionally skipped so playback is not disrupted.
     */
    fun computeBackgroundDeactivationDirectives(
        tabs: List<TabSnapshot>
    ): List<SessionActivationDirective> {
        if (!isActivityStopped) return emptyList()
        val out = ArrayList<SessionActivationDirective>(tabs.size)
        for (tab in tabs) {
            if (!tab.isOpen) continue
            if (playingMediaTabIds.contains(tab.id)) continue
            out.add(SessionActivationDirective(tab.id, active = false, highPriority = false))
        }
        return out
    }

    /**
     * Selects least-recently-used background open tabs to hibernate whenever the live session count
     * exceeds [maxLiveOverride] (or [maxLiveSessions]).
     *
     * Always protects:
     * - [activeTabId] (never hibernates the currently selected foreground tab)
     * - [protectedTabIds] (e.g., parent opener during `onNewSession` handoff)
     * - Any tab currently playing media
     */
    fun selectTabsToHibernate(
        tabs: List<TabSnapshot>,
        activeTabId: String?,
        pendingOpenTabIds: Set<String> = emptySet(),
        protectedTabIds: Set<String> = emptySet(),
        maxLiveOverride: Int? = null
    ): List<String> {
        val cap = if (maxLiveOverride != null) {
            maxLiveOverride.coerceAtLeast(0)
        } else {
            maxLiveSessions.coerceAtLeast(1)
        }
        val liveCount = tabs.count { it.isOpen || it.id in pendingOpenTabIds }
        if (liveCount <= cap) return emptyList()

        val excess = liveCount - cap
        val victims = tabs.withIndex()
            .filter { (_, tab) ->
                tab.isOpen &&
                    tab.id != activeTabId &&
                    tab.id !in protectedTabIds &&
                    !playingMediaTabIds.contains(tab.id)
            }
            .sortedWith(
                compareBy<IndexedValue<TabSnapshot>>(
                    { lastTouchedSeq[it.value.id] ?: 0L },
                    { if (it.value.isStartPage) 0 else 1 },
                    { it.index }
                )
            )

        return victims.take(excess).map { it.value.id }
    }

    @Suppress("DEPRECATION")
    fun decideTrimMemoryAction(level: Int): TrimMemoryAction {
        return when {
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
                level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
                level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ->
                TrimMemoryAction.CLEAR_FAVICONS_AND_HIBERNATE_BACKGROUND
            level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
                level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE ->
                TrimMemoryAction.CLEAR_FAVICONS_ONLY
            else -> TrimMemoryAction.NONE
        }
    }

    companion object {
        const val DEFAULT_MAX_LIVE_SESSIONS = 2
        const val DEFAULT_BACKGROUND_DEACTIVATE_GRACE_MS = 15_000L
    }
}
