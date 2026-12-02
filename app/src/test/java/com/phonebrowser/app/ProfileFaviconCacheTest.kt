package com.phonebrowser.app

import com.phonebrowser.app.data.storage.ProfileBrowserDataStore
import com.phonebrowser.app.data.storage.ProfileFaviconCache
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.Base64

class ProfileFaviconCacheTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    // Minimal valid 1x1 transparent PNG (67 bytes)
    private val samplePngBytes: ByteArray = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
        0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
        0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01,
        0x08, 0x06, 0x00, 0x00, 0x00, 0x1F, 0x15, 0xC4.toByte(),
        0x89.toByte(), 0x00, 0x00, 0x00, 0x0A, 0x49, 0x44, 0x41,
        0x54, 0x78, 0x9C.toByte(), 0x63, 0x00, 0x01, 0x00, 0x00,
        0x05, 0x00, 0x01, 0x0D, 0x0A, 0x2D, 0xB4.toByte(), 0x00,
        0x00, 0x00, 0x00, 0x49, 0x45, 0x4E, 0x44, 0xAE.toByte(),
        0x42, 0x60, 0x82.toByte()
    )

    @Test
    fun saveAndLoadDataUrl_normalizesWwwAndIsolatesAcrossProfiles() {
        val filesDir = tempFolder.newFolder("app_files")
        val cacheA = ProfileFaviconCache(filesDir, "profile-a")
        val cacheB = ProfileFaviconCache(filesDir, "profile-b")

        val dataUrl = "data:image/png;base64," + Base64.getEncoder().encodeToString(samplePngBytes)
        val saved = cacheA.saveDataUrl("https://www.amazon.com/dp/B001", dataUrl)
        assertNotNull(saved)
        assertArrayEquals(samplePngBytes, saved)

        // Matches bare host without www.
        assertTrue(cacheA.hasCachedIcon("https://amazon.com/"))
        assertArrayEquals(samplePngBytes, cacheA.loadPngBytes("https://amazon.com/cart"))

        // Keeps distinct app subdomain isolated
        assertFalse(cacheA.hasCachedIcon("https://sellercentral.amazon.com/home"))

        // Profile B is 100% isolated from Profile A
        assertFalse(cacheB.hasCachedIcon("https://amazon.com/"))
        assertNull(cacheB.loadPngBytes("https://amazon.com/"))

        // Deleting Profile A cleans up its favicon directory too
        ProfileBrowserDataStore.deleteAllForProfile(filesDir, "profile-a")
        assertFalse(cacheA.hasCachedIcon("https://amazon.com/"))
    }

    @Test
    fun savePngBytes_rejectsNonPngAndCorruptPayloads() {
        val filesDir = tempFolder.newFolder("app_files_invalid")
        val cache = ProfileFaviconCache(filesDir, "profile-x")

        assertFalse(cache.savePngBytes("https://example.com", "<html>not a png</html>".toByteArray()))
        assertNull(cache.saveDataUrl("https://example.com", "data:image/svg+xml;base64,PHN2Zz4="))
        assertFalse(cache.hasCachedIcon("https://example.com"))
        assertEquals("sellercentral.amazon.com", ProfileFaviconCache.normalizeFaviconHost("https://sellercentral.amazon.com/home"))
        assertEquals("amazon.com", ProfileFaviconCache.normalizeFaviconHost("https://www.amazon.com/"))
    }
}
