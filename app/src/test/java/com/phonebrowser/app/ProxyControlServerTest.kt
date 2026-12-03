package com.phonebrowser.app

import com.phonebrowser.app.data.model.BookmarkItem
import com.phonebrowser.app.data.model.ContainerListResponse
import com.phonebrowser.app.data.model.ContainerSummaryItem
import com.phonebrowser.app.data.model.ControlActionResponse
import com.phonebrowser.app.proxy.ControlStatusResponse
import com.phonebrowser.app.proxy.ProxyControlServer
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicReference

class ProxyControlServerTest {

    @Test
    fun handlesSaveBookmarksAndSaveCookiesWithUtf8AndTokenAuth() {
        val savedBookmarks = AtomicReference<Pair<String, String>>()
        val savedCookies = AtomicReference<Pair<String, String>>()
        val server = ProxyControlServer(
            authToken = "secret-token-123",
            onStatus = { pid -> ControlStatusResponse(ok = true, profileId = pid) },
            onRotate = { pid -> ControlStatusResponse(ok = true, profileId = pid) },
            onSaveCookies = { pid, body ->
                savedCookies.set(pid to body)
                true
            },
            onSlotClosed = { _, _ -> },
            onSaveBookmarks = { pid, body ->
                savedBookmarks.set(pid to body)
                true
            }
        )
        val port = server.start()
        val client = OkHttpClient()
        try {
            // 1. Wrong token MUST be rejected with 403
            val unauthReq = Request.Builder()
                .url("http://127.0.0.1:$port/save_bookmarks?profileId=p1")
                .header("X-PB-Token", "wrong-token")
                .post("[]".toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(unauthReq).execute().use { resp ->
                assertEquals(403, resp.code)
            }

            // 2. Multibyte CJK bookmark JSON must be read cleanly using UTF-8 Content-Length
            val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
            val bookmarksPayload = json.encodeToString(
                listOf(BookmarkItem(id = "bm1", title = "跨境店铺后台 · 亚马逊", url = "https://sellercentral.amazon.com"))
            )
            val bmReq = Request.Builder()
                .url("http://127.0.0.1:$port/save_bookmarks?profileId=prof-cjk")
                .header("X-PB-Token", "secret-token-123")
                .post(bookmarksPayload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            client.newCall(bmReq).execute().use { resp ->
                assertEquals(200, resp.code)
                assertTrue(resp.body?.string().orEmpty().contains("\"ok\":true"))
            }
            assertEquals("prof-cjk", savedBookmarks.get().first)
            assertEquals(bookmarksPayload, savedBookmarks.get().second)

            // 3. Auto-synced cookies on exit with Unicode values
            val cookiesPayload = """[{"domain":".example.com","name":"note","value":"中文测试Cookie"}]"""
            val cookieReq = Request.Builder()
                .url("http://127.0.0.1:$port/save_cookies?profileId=prof-cjk")
                .header("X-PB-Token", "secret-token-123")
                .post(cookiesPayload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            client.newCall(cookieReq).execute().use { resp ->
                assertEquals(200, resp.code)
                assertTrue(resp.body?.string().orEmpty().contains("\"ok\":true"))
            }
            assertEquals("prof-cjk", savedCookies.get().first)
            assertEquals(cookiesPayload, savedCookies.get().second)
        } finally {
            server.stop()
        }
    }

    @Test
    fun routesContainersWorkspaceCloseAndSwitchContainerWithTokenAuth() {
        val lastSwitchArgs = AtomicReference<Pair<String, String?>>()
        val lastClosedId = AtomicReference<String>()
        val server = ProxyControlServer(
            authToken = "multi-token-999",
            onStatus = { pid -> ControlStatusResponse(ok = true, profileId = pid) },
            onRotate = { pid -> ControlStatusResponse(ok = false, profileId = pid, lastError = "运行期间禁止换IP") },
            onSaveCookies = { _, _ -> true },
            onSlotClosed = { _, _ -> },
            onListContainers = { cid ->
                ContainerListResponse(ok = true, currentProfileId = cid, workspaceCount = 2)
            },
            onWorkspaceClose = { pid ->
                lastClosedId.set(pid)
                ControlActionResponse(ok = true, profileId = pid, message = "closed")
            },
            onSwitchContainer = { targetId, forceCloseId ->
                lastSwitchArgs.set(targetId to forceCloseId)
                ControlActionResponse(ok = true, profileId = targetId, message = "switched")
            }
        )
        val port = server.start()
        val client = OkHttpClient()
        val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
        try {
            // 1. GET /containers
            client.newCall(
                Request.Builder()
                    .url("http://127.0.0.1:$port/containers?currentProfileId=cur-1")
                    .header("X-PB-Token", "multi-token-999")
                    .get()
                    .build()
            ).execute().use { resp ->
                assertEquals(200, resp.code)
                val parsed = json.decodeFromString<ContainerListResponse>(resp.body?.string().orEmpty())
                assertTrue(parsed.ok)
                assertEquals("cur-1", parsed.currentProfileId)
                assertEquals(2, parsed.workspaceCount)
            }

            // 2. POST /workspace_close
            client.newCall(
                Request.Builder()
                    .url("http://127.0.0.1:$port/workspace_close?profileId=susp-2")
                    .header("X-PB-Token", "multi-token-999")
                    .post("".toRequestBody("application/json".toMediaType()))
                    .build()
            ).execute().use { resp ->
                assertEquals(200, resp.code)
                val parsed = json.decodeFromString<ControlActionResponse>(resp.body?.string().orEmpty())
                assertTrue(parsed.ok)
                assertEquals("susp-2", lastClosedId.get())
            }

            // 3. POST /switch_container with forceCloseConflictId
            client.newCall(
                Request.Builder()
                    .url("http://127.0.0.1:$port/switch_container?targetProfileId=target-3&forceCloseConflictId=conflict-1")
                    .header("X-PB-Token", "multi-token-999")
                    .post("".toRequestBody("application/json".toMediaType()))
                    .build()
            ).execute().use { resp ->
                assertEquals(200, resp.code)
                val parsed = json.decodeFromString<ControlActionResponse>(resp.body?.string().orEmpty())
                assertTrue(parsed.ok)
                assertEquals("target-3" to "conflict-1", lastSwitchArgs.get())
            }

            // 4. POST /rotate guarded rejection
            client.newCall(
                Request.Builder()
                    .url("http://127.0.0.1:$port/rotate?profileId=cur-1")
                    .header("X-PB-Token", "multi-token-999")
                    .post("".toRequestBody("application/json".toMediaType()))
                    .build()
            ).execute().use { resp ->
                assertEquals(200, resp.code)
                val parsed = json.decodeFromString<ControlStatusResponse>(resp.body?.string().orEmpty())
                assertTrue(!parsed.ok)
            }
        } finally {
            server.stop()
        }
    }

    @Test
    fun handlesCallbackExceptionsMalformedQueryAndUnknownPathsWithValidJson() {
        val server = ProxyControlServer(
            authToken = "safe-token",
            onStatus = { throw IllegalStateException("simulated boom") },
            onRotate = { pid -> ControlStatusResponse(ok = false, profileId = pid) },
            onSaveCookies = { _, _ -> true },
            onSlotClosed = { _, _ -> },
            onListContainers = { cid -> ContainerListResponse(ok = true, currentProfileId = cid) }
        )
        val port = server.start()
        val client = OkHttpClient()
        val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
        try {
            // 1. Callback exception returns valid JSON error instead of closing socket abruptly
            client.newCall(
                Request.Builder()
                    .url("http://127.0.0.1:$port/status?profileId=p1")
                    .header("X-PB-Token", "safe-token")
                    .get()
                    .build()
            ).execute().use { resp ->
                assertEquals(200, resp.code)
                val parsed = json.decodeFromString<ControlActionResponse>(resp.body?.string().orEmpty())
                assertTrue(!parsed.ok)
                assertTrue(parsed.lastError.orEmpty().contains("simulated boom"))
            }

            // 2. Malformed percent-encoding in query string does not crash handler
            client.newCall(
                Request.Builder()
                    .url("http://127.0.0.1:$port/containers?currentProfileId=bad%ZZid")
                    .header("X-PB-Token", "safe-token")
                    .get()
                    .build()
            ).execute().use { resp ->
                assertEquals(200, resp.code)
                val parsed = json.decodeFromString<ContainerListResponse>(resp.body?.string().orEmpty())
                assertTrue(parsed.ok)
                assertEquals("bad%ZZid", parsed.currentProfileId)
            }

            // 3. Unknown path returns valid JSON
            client.newCall(
                Request.Builder()
                    .url("http://127.0.0.1:$port/unknown_route")
                    .header("X-PB-Token", "safe-token")
                    .get()
                    .build()
            ).execute().use { resp ->
                assertEquals(200, resp.code)
                val parsed = json.decodeFromString<ControlActionResponse>(resp.body?.string().orEmpty())
                assertTrue(!parsed.ok)
                assertTrue(parsed.lastError.orEmpty().contains("Not found"))
            }
        } finally {
            server.stop()
        }
    }

    @Test
    fun legacyControlPayloadsWithoutTabCountOrWorkspaceCountDeserializeWithDefaults() {
        val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
        val status = json.decodeFromString<ControlStatusResponse>("""{"ok":true,"profileId":"p-old"}""")
        assertTrue(status.ok)
        assertEquals(1, status.workspaceCount)

        val item = json.decodeFromString<ContainerSummaryItem>("""{"profileId":"p-old","profileName":"Old"}""")
        assertEquals("p-old", item.profileId)
        assertEquals(0, item.tabCount)
    }
}
