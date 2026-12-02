package com.phonebrowser.app

import com.phonebrowser.app.data.model.BookmarkItem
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
}
