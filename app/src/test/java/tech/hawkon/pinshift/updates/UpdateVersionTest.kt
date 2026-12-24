package tech.hawkon.pinshift.updates

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateVersionTest {
    @Test
    fun `parses plain and v-prefixed versions`() {
        assertEquals(UpdateVersion(1, 2, 3), UpdateVersion.parse("1.2.3"))
        assertEquals(UpdateVersion(1, 2, 3), UpdateVersion.parse(" v1.2.3 "))
        assertEquals("1.2.3", UpdateVersion(1, 2, 3).toString())
    }

    @Test
    fun `rejects malformed versions`() {
        assertNull(UpdateVersion.parse("1.2"))
        assertNull(UpdateVersion.parse("1.2.3-beta"))
        assertNull(UpdateVersion.parse("1.2.3.4"))
        assertNull(UpdateVersion.parse(""))
        assertNull(UpdateVersion.parse("v1.two.3"))
    }

    @Test
    fun `compares numerically rather than lexicographically`() {
        assertTrue(UpdateVersion.parse("1.10.0")!! > UpdateVersion.parse("1.9.9")!!)
        assertTrue(UpdateVersion.parse("2.0.0")!! > UpdateVersion.parse("1.99.99")!!)
        assertEquals(0, UpdateVersion.parse("1.2.3")!!.compareTo(UpdateVersion.parse("v1.2.3")!!))
    }

    @Test
    fun `single apk asset is used as the universal package`() {
        assertEquals(
            "PinShift-1.2.3.apk",
            chooseApkAsset(listOf("PinShift-1.2.3.apk"), listOf("arm64-v8a")),
        )
    }

    @Test
    fun `selects the asset matching the device abi`() {
        val assets = listOf("PinShift-1.2.3-arm64-v8a.apk", "PinShift-1.2.3-x86_64.apk")
        assertEquals("PinShift-1.2.3-x86_64.apk", chooseApkAsset(assets, listOf("x86_64", "x86")))
        assertEquals("PinShift-1.2.3-arm64-v8a.apk", chooseApkAsset(assets, listOf("arm64-v8a")))
    }

    @Test
    fun `does not mistake x86 for x86_64 or arm64 for another abi`() {
        assertNull(chooseApkAsset(listOf("a-x86_64.apk", "a-arm64.apk"), listOf("x86")))
    }

    @Test
    fun `falls back to an explicitly universal asset`() {
        assertEquals(
            "PinShift-1.2.3-universal.apk",
            chooseApkAsset(
                listOf("PinShift-1.2.3-arm64-v8a.apk", "PinShift-1.2.3-universal.apk"),
                listOf("x86"),
            ),
        )
    }
}
