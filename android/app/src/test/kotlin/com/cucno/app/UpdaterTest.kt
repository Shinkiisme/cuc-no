package com.cucno.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterTest {
    private fun file(name: String, size: Int) = """{"name":"$name","size":$size,"browser_download_url":"https://github.com/x/$name"}"""
    private val answer = """{"tag_name":"v1.10.0","draft":false,"assets":[${file("CucNo-1.10.0-armeabi-v7a.apk", 5)},${file("CucNo-1.10.0-arm64-v8a.apk.sig", 1)},${file("CucNo-1.10.0-arm64-v8a.apk", 7)}]}"""

    @Test fun theBestFileForThisPhone() {
        assertEquals(NewVersion("1.10.0", "https://github.com/x/CucNo-1.10.0-arm64-v8a.apk", 7), newVersion(answer, "1.9.3", listOf("arm64-v8a", "armeabi-v7a", "armeabi")))
        assertEquals(5L, newVersion(answer, "1.9.3", listOf("armeabi-v7a", "armeabi"))?.bytes)
        assertNull("no file for it", newVersion(answer, "1.9.3", listOf("x86_64", "x86")))
    }

    @Test fun onlyANewerVersionIsOffered() {
        assertNull(newVersion(answer, "1.10.0", listOf("arm64-v8a")))
        assertNull(newVersion(answer, "2.0", listOf("arm64-v8a")))
        assertTrue(isNewer("1.8.1", "1.8"))
        assertFalse(isNewer("1.8.0", "1.8"))
        assertFalse(isNewer("1.9.9", "1.10.0"))
    }
}
