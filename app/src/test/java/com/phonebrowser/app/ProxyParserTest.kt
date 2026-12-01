package com.phonebrowser.app

import com.phonebrowser.app.data.model.ApiResponseFormat
import com.phonebrowser.app.data.model.DeviceTemplates
import com.phonebrowser.app.data.model.DynamicApiPool
import com.phonebrowser.app.data.model.ProfileProxyBinding
import com.phonebrowser.app.data.model.ProxyProtocol
import com.phonebrowser.app.data.model.SessionRotationMode
import com.phonebrowser.app.proxy.DynamicIpFetcher
import com.phonebrowser.app.proxy.ProxyParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProxyParserTest {

    @Test
    fun parseBatchSupportsAllCommonVendorFormats() {
        val raw = """
            # comment line
            socks5://alice:p%40ss@198.51.100.10:1080|https://api.vendor.com/rotate/1
            http://bob:secret@203.0.113.5:8080 #US-Static
            198.51.100.20:3128:charlie:pw:with:colon
            dave:pw2@198.51.100.30:9000
            198.51.100.40:1081
            socks5,198.51.100.50,1085,eve,pw3,JP-Node,https://rotate.jp/1
        """.trimIndent()

        val nodes = ProxyParser.parseBatch(raw, defaultProtocol = ProxyProtocol.SOCKS5)
        assertEquals(6, nodes.size)

        assertEquals(ProxyProtocol.SOCKS5, nodes[0].protocol)
        assertEquals("alice", nodes[0].username)
        assertEquals("p@ss", nodes[0].password)
        assertEquals("https://api.vendor.com/rotate/1", nodes[0].refreshUrl)
        assertTrue(nodes[0].isDynamic)

        assertEquals(ProxyProtocol.HTTP, nodes[1].protocol)
        assertEquals("US-Static", nodes[1].name)

        assertEquals("charlie", nodes[2].username)
        assertEquals("pw:with:colon", nodes[2].password)

        assertEquals("dave", nodes[3].username)
        assertEquals(9000, nodes[3].port)

        assertEquals("198.51.100.40", nodes[4].host)
        assertEquals(1081, nodes[4].port)

        assertEquals("JP-Node", nodes[5].name)
        assertEquals("https://rotate.jp/1", nodes[5].refreshUrl)
    }

    @Test
    fun dynamicResidentialTemplateExpandsCountrySessionAndTtl() {
        val tpl = DeviceTemplates.builtInDynamicProxyTemplates.first { it.id == "tpl_oxylabs" }
            .copy(baseUsername = "myacct", password = "mypassword")
        val binding = ProfileProxyBinding(
            templateCountry = "jp",
            templateSessionMode = SessionRotationMode.STICKY,
            templateSessionId = "sess999",
            templateTtlMinutes = 20
        )

        val ep1 = ProxyParser.buildFromDynamicTemplate(tpl, binding, forceNewSession = false)
        assertEquals("customer-myacct-cc-jp-sessid-sess999-sesstime-20", ep1.username)
        assertEquals("pr.oxylabs.io", ep1.host)
        assertEquals(7777, ep1.port)

        val ep2 = ProxyParser.buildFromDynamicTemplate(tpl, binding, forceNewSession = true)
        assertNotEquals(ep1.username, ep2.username)
    }

    @Test
    fun dynamicApiJsonPathExtractionWorks() {
        val sampleJson = """
            {"code":0,"data":[{"ip":"198.51.100.99","port":23456,"user":"u1","pass":"p1"}]}
        """.trimIndent()
        val pool = DynamicApiPool(
            name = "TestJsonPool",
            apiUrl = "https://example.com/api",
            protocol = ProxyProtocol.SOCKS5,
            responseFormat = ApiResponseFormat.JSON_PATH,
            jsonHostPath = "data.0.ip",
            jsonPortPath = "data.0.port",
            jsonUserPath = "data.0.user",
            jsonPassPath = "data.0.pass"
        )
        val ep = DynamicIpFetcher.parseJsonEndpoint(sampleJson, pool)
        assertEquals("198.51.100.99", ep.host)
        assertEquals(23456, ep.port)
        assertEquals("u1", ep.username)
        assertEquals("p1", ep.password)
    }

    @Test
    fun parsesAndRotatesEmbeddedDynamicSidInImportedProxy() {
        val line = "us.arxlabs.io:3010:t5z91184249-region-TR-sid-1f5wc15D-t-30:h2d4xajk"
        val node = ProxyParser.parseLine(line, defaultProtocol = ProxyProtocol.SOCKS5)!!
        assertEquals("us.arxlabs.io", node.host)
        assertEquals(3010, node.port)
        assertEquals("t5z91184249-region-TR-sid-1f5wc15D-t-30", node.username)
        assertEquals("h2d4xajk", node.password)
        assertTrue("Embedded -sid- proxy must be recognized as dynamic", node.isDynamic)

        val (newUser, newPass, rotated) = ProxyParser.rotateEmbeddedSession(node.username, node.password)
        assertTrue(rotated)
        assertEquals("h2d4xajk", newPass)
        assertNotEquals(node.username, newUser)
        assertTrue(newUser.startsWith("t5z91184249-region-TR-sid-"))
        assertTrue(newUser.endsWith("-t-30"))
        assertEquals(node.username.length, newUser.length)
    }
}
