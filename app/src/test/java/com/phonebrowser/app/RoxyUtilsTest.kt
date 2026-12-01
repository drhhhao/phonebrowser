package com.phonebrowser.app

import com.phonebrowser.app.data.model.RoxyUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoxyUtilsTest {

    @Test
    fun computeTotpMatchesRfc6238Vector() {
        // RFC 6238 SHA1 test vector: secret="12345678901234567890" -> Base32 "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"
        // T = 59s -> counter = 1 -> 8-digit 94287082 -> 6-digit 287082
        val code = RoxyUtils.computeTotpCode("GEZD GNBV GY3T QOJQ GEZD GNBV GY3T QOJQ", epochSeconds = 59L)
        assertEquals("287082", code)
        assertNull(RoxyUtils.computeTotpCode("short"))
    }

    @Test
    fun detectsAndNormalizesAllCookieFormats() {
        val jsonRaw = """[{"domain":".tiktok.com","name":"sid","value":"abc123","secure":true}]"""
        val resJson = RoxyUtils.detectAndNormalizeCookies(jsonRaw)
        assertEquals("JSON", resJson.formatLabel)
        assertEquals(1, resJson.count)
        assertTrue(resJson.normalizedJson.contains("\"sid\""))

        val netscapeRaw = """
            # Netscape HTTP Cookie File
            .amazon.com	TRUE	/	TRUE	1893456000	session-id	132-0001
            .amazon.com	TRUE	/	FALSE	0	ubid-main	131-9999
        """.trimIndent()
        val resNetscape = RoxyUtils.detectAndNormalizeCookies(netscapeRaw)
        assertEquals("Netscape", resNetscape.formatLabel)
        assertEquals(2, resNetscape.count)
        assertTrue(resNetscape.normalizedJson.contains("session-id"))

        val kvRaw = "ttwid=1%7Cabc; msToken=xyz789"
        val resKv = RoxyUtils.detectAndNormalizeCookies(kvRaw, fallbackDomain = "https://www.tiktok.com/login")
        assertEquals("Name=Value", resKv.formatLabel)
        assertEquals(2, resKv.count)
        assertTrue(resKv.normalizedJson.contains(".www.tiktok.com"))
    }

    @Test
    fun parsesPortWhiteListAndGeneratesValidMacAndDeviceName() {
        val ports = RoxyUtils.parsePortWhiteList("8080, 9222; invalid 70000 3000")
        assertEquals(setOf(8080, 9222, 3000), ports)

        val mac = RoxyUtils.generateMacAddress(123456789L)
        assertTrue(Regex("^([0-9A-F]{2}:){5}[0-9A-F]{2}$").matches(mac))
        val firstOctet = mac.substring(0, 2).toInt(16)
        assertEquals(0x02, firstOctet and 0x03)

        val name = RoxyUtils.generateDeviceName("Pixel 8", 123456789L)
        assertTrue(name.startsWith("Pixel-8-"))
        assertEquals(12, name.length)
    }
}
