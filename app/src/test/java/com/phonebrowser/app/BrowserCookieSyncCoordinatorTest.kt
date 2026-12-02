package com.phonebrowser.app

import com.phonebrowser.app.browser.BrowserCookieSyncCoordinator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserCookieSyncCoordinatorTest {

    private val sampleCookies = """[{"domain":".tiktok.com","name":"sessionid","value":"tok_1","secure":true}]"""

    private fun sequentialIds(): () -> String {
        var seq = 0
        return { "req-${++seq}" }
    }

    @Test
    fun duplicateConfigAppliedIsIdempotentAndBlocksPrematureSyncUntilImportFinishes() {
        val coord = BrowserCookieSyncCoordinator(sampleCookies, idGenerator = sequentialIds())

        // 1st CONFIG_APPLIED (e.g. via native port) starts startup import once
        val first = coord.onConfigApplied(hasPort = true, initialTabsAlreadyStarted = false)
        assertTrue(first is BrowserCookieSyncCoordinator.ConfigAppliedAction.SendStartupImport)
        val firstSend = first as BrowserCookieSyncCoordinator.ConfigAppliedAction.SendStartupImport
        assertEquals("req-1", firstSend.requestId)
        assertEquals(sampleCookies, firstSend.cookiesJson)
        assertEquals("req-1", coord.startupCookieImportRequestId)
        assertFalse(coord.pendingStartupCookieImport)

        // 2nd CONFIG_APPLIED (via sendNativeMessage) MUST be ignored — never overwrite req-1 or double-import
        val second = coord.onConfigApplied(hasPort = true, initialTabsAlreadyStarted = false)
        assertEquals(BrowserCookieSyncCoordinator.ConfigAppliedAction.Ignore, second)
        assertEquals("req-1", coord.startupCookieImportRequestId)

        // Even if fallback timer already opened initial tabs, premature exit/background sync MUST stay blocked
        assertFalse(
            coord.canSafelySyncCookiesToMainProcess(
                extensionApplied = true,
                hasPort = true,
                initialTabsReady = true
            )
        )

        // Unknown requestId MUST NOT clear active startup import
        assertEquals(
            BrowserCookieSyncCoordinator.StartupImportResult.Ignored,
            coord.onStartupImportResponse("wrong-id", ok = true)
        )
        assertEquals("req-1", coord.startupCookieImportRequestId)

        // Matching response clears startup guard and enables normal cookie sync
        val done = coord.onStartupImportResponse("req-1", ok = true)
        assertEquals(
            BrowserCookieSyncCoordinator.StartupImportResult.Completed(ok = true, cookiesJson = sampleCookies),
            done
        )
        assertNull(coord.startupCookieImportRequestId)
        assertFalse(coord.pendingStartupCookieImport)
        assertTrue(
            coord.canSafelySyncCookiesToMainProcess(
                extensionApplied = true,
                hasPort = true,
                initialTabsReady = true
            )
        )

        // Later CONFIG_APPLIED (e.g. after dynamic IP rotation) MUST NOT re-trigger startup import
        assertEquals(
            BrowserCookieSyncCoordinator.ConfigAppliedAction.Ignore,
            coord.onConfigApplied(hasPort = true, initialTabsAlreadyStarted = true)
        )
    }

    @Test
    fun configAppliedBeforePortConnectDefersAndDispatchesImmediatelyOnConnect() {
        val coord = BrowserCookieSyncCoordinator(sampleCookies, idGenerator = sequentialIds())

        // CONFIG_APPLIED via sendNativeMessage arrives before onConnect assigns nativeExtPort
        val first = coord.onConfigApplied(hasPort = false, initialTabsAlreadyStarted = false)
        assertEquals(
            BrowserCookieSyncCoordinator.ConfigAppliedAction.DeferStartupImportUntilPortConnect,
            first
        )
        assertTrue(coord.pendingStartupCookieImport)
        assertNull(coord.startupCookieImportRequestId)

        // Duplicate CONFIG_APPLIED while still unconnected is ignored
        assertEquals(
            BrowserCookieSyncCoordinator.ConfigAppliedAction.Ignore,
            coord.onConfigApplied(hasPort = false, initialTabsAlreadyStarted = false)
        )

        // Background/shutdown sync MUST be blocked while pendingStartupCookieImport is true
        assertFalse(
            coord.canSafelySyncCookiesToMainProcess(
                extensionApplied = true,
                hasPort = true,
                initialTabsReady = true
            )
        )

        // onConnect immediately dispatches the deferred startup import once
        val dispatched = coord.onPortConnected(shuttingDown = false)
        assertNotNull(dispatched)
        assertEquals("req-1", dispatched!!.requestId)
        assertEquals(sampleCookies, dispatched.cookiesJson)
        assertFalse(coord.pendingStartupCookieImport)
        assertEquals("req-1", coord.startupCookieImportRequestId)

        // Redundant onConnect does NOT dispatch a second startup import
        assertNull(coord.onPortConnected(shuttingDown = false))

        // Still blocked until extension confirms COOKIES_IMPORTED
        assertFalse(
            coord.canSafelySyncCookiesToMainProcess(
                extensionApplied = true,
                hasPort = true,
                initialTabsReady = true
            )
        )
        val completed = coord.onStartupImportResponse("req-1", ok = true)
        assertEquals(
            BrowserCookieSyncCoordinator.StartupImportResult.Completed(ok = true, cookiesJson = sampleCookies),
            completed
        )
        assertTrue(
            coord.canSafelySyncCookiesToMainProcess(
                extensionApplied = true,
                hasPort = true,
                initialTabsReady = true
            )
        )
    }

    @Test
    fun startupImportSendFailureAndDisconnectReArmPendingWithoutPrematureSync() {
        val coord = BrowserCookieSyncCoordinator(sampleCookies, idGenerator = sequentialIds())

        val send1 = coord.onConfigApplied(hasPort = true, initialTabsAlreadyStarted = false)
            as BrowserCookieSyncCoordinator.ConfigAppliedAction.SendStartupImport
        assertEquals("req-1", send1.requestId)

        // Simulate port.postMessage throwing
        coord.onStartupImportSendFailed("req-1")
        assertNull(coord.startupCookieImportRequestId)
        assertTrue(coord.pendingStartupCookieImport)
        assertFalse(coord.canSafelySyncCookiesToMainProcess(true, hasPort = true, initialTabsReady = true))

        // Reconnect during shutdown must not send
        assertNull(coord.onPortConnected(shuttingDown = true))

        // Normal reconnect retries startup import with req-2
        val send2 = coord.onPortConnected(shuttingDown = false)
        assertNotNull(send2)
        assertEquals("req-2", send2!!.requestId)

        // Port disconnects before COOKIES_IMPORTED returns -> re-arms pending flag
        coord.onPortDisconnected()
        assertNull(coord.startupCookieImportRequestId)
        assertTrue(coord.pendingStartupCookieImport)
        assertEquals(
            BrowserCookieSyncCoordinator.StartupImportResult.Ignored,
            coord.onStartupImportResponse("req-2", ok = true)
        )

        // Reconnect again dispatches req-3 and finishes cleanly
        val send3 = coord.onPortConnected(shuttingDown = false)
        assertEquals("req-3", send3?.requestId)
        assertEquals(
            BrowserCookieSyncCoordinator.StartupImportResult.Completed(ok = true, cookiesJson = sampleCookies),
            coord.onStartupImportResponse("req-3", ok = true)
        )
        assertTrue(coord.canSafelySyncCookiesToMainProcess(true, hasPort = true, initialTabsReady = true))
    }

    @Test
    fun emptyOrEmptyArrayInitialCookiesOpenTabsImmediatelyAndGateOnInitialTabsReady() {
        for (raw in listOf("", "   ", "[]", "  []  ")) {
            val coord = BrowserCookieSyncCoordinator(raw, idGenerator = sequentialIds())
            assertEquals(
                BrowserCookieSyncCoordinator.ConfigAppliedAction.OpenTabsImmediately,
                coord.onConfigApplied(hasPort = false, initialTabsAlreadyStarted = false)
            )
            // Before initialTabsReady, sync must STILL be blocked
            assertFalse(coord.canSafelySyncCookiesToMainProcess(extensionApplied = true, hasPort = true, initialTabsReady = false))
            assertFalse(coord.canSafelySyncCookiesToMainProcess(extensionApplied = false, hasPort = true, initialTabsReady = true))
            assertFalse(coord.canSafelySyncCookiesToMainProcess(extensionApplied = true, hasPort = false, initialTabsReady = true))
            // Once extensionApplied + port + initialTabsReady are all true, sync is safe
            assertTrue(coord.canSafelySyncCookiesToMainProcess(extensionApplied = true, hasPort = true, initialTabsReady = true))
            assertEquals(
                BrowserCookieSyncCoordinator.ConfigAppliedAction.Ignore,
                coord.onConfigApplied(hasPort = true, initialTabsAlreadyStarted = true)
            )
        }
    }

    @Test
    fun manualCookieImportOnlyPersistsWhenConfirmedOkByMatchingRequestId() {
        val coord = BrowserCookieSyncCoordinator("", idGenerator = sequentialIds())

        // Failed manual import (e.g. malformed JSON) MUST NOT persist
        val badReq = coord.registerManualImport("{not-valid-json")
        assertEquals("req-1", badReq)
        val badRes = coord.onManualImportResponse(badReq, ok = false)
        assertTrue(badRes.matched)
        assertNull(badRes.payloadToPersist)

        // Successful manual import returns exact payload to persist
        val goodReq = coord.registerManualImport(sampleCookies)
        assertEquals("req-2", goodReq)
        val goodRes = coord.onManualImportResponse(goodReq, ok = true)
        assertTrue(goodRes.matched)
        assertEquals(sampleCookies, goodRes.payloadToPersist)

        // Replaying the same requestId is ignored (already consumed)
        val replayRes = coord.onManualImportResponse(goodReq, ok = true)
        assertFalse(replayRes.matched)
        assertNull(replayRes.payloadToPersist)

        // Blank or unknown requestId never persists
        assertFalse(coord.onManualImportResponse("", ok = true).matched)
        assertFalse(coord.onManualImportResponse("unknown", ok = true).matched)

        // Send failure removes entry immediately
        val failedSendReq = coord.registerManualImport(sampleCookies)
        coord.onManualImportSendFailed(failedSendReq)
        assertFalse(coord.onManualImportResponse(failedSendReq, ok = true).matched)

        // Port disconnect clears pending manual imports
        val disconnectedReq = coord.registerManualImport(sampleCookies)
        coord.onPortDisconnected()
        assertFalse(coord.onManualImportResponse(disconnectedReq, ok = true).matched)
    }
}
