package com.CutePZY.SkyADB.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateAssetSelectorTest {
    private fun url(name: String) = "https://example.invalid/$name"

    @Test
    fun selectsMatchingAbiForRelease() {
        val assets = listOf(
            "SkyADB-1.2.3-release.apk" to url("SkyADB-1.2.3-release.apk"),
            "SkyADB-1.2.3-release-armeabi-v7a.apk" to url("SkyADB-1.2.3-release-armeabi-v7a.apk"),
            "SkyADB-1.2.3-release-arm64-v8a.apk" to url("SkyADB-1.2.3-release-arm64-v8a.apk"),
        )
        val selected = selectUpdateAsset("1.2.3", assets, listOf("arm64-v8a", "armeabi-v7a"))
        assertEquals("SkyADB-1.2.3-release-arm64-v8a.apk", selected?.first)
        assertEquals(url("SkyADB-1.2.3-release-arm64-v8a.apk"), selected?.second)
    }

    @Test
    fun followsDeviceAbiOrder() {
        val assets = listOf(
            "SkyADB-1.2.3-release-arm64-v8a.apk" to url("arm64"),
            "SkyADB-1.2.3-release-x86_64.apk" to url("x86_64"),
        )
        val selected = selectUpdateAsset("1.2.3", assets, listOf("x86_64", "arm64-v8a"))
        assertEquals("SkyADB-1.2.3-release-x86_64.apk", selected?.first)
    }

    @Test
    fun fallsBackToUniversalWhenNoAbiMatches() {
        val assets = listOf(
            "SkyADB-1.2.3-release.apk" to url("universal"),
            "SkyADB-1.2.3-release-x86.apk" to url("x86"),
        )
        val selected = selectUpdateAsset("1.2.3", assets, listOf("arm64-v8a"))
        assertEquals("SkyADB-1.2.3-release.apk", selected?.first)
    }

    @Test
    fun selectsBetaAbiAndUniversalNames() {
        val assets = listOf(
            "SkyADB-1.2.3-beta.apk" to url("beta-universal"),
            "SkyADB-1.2.3-beta-x86_64.apk" to url("beta-x86_64"),
        )
        val abi = selectUpdateAsset("1.2.3-beta", assets, listOf("x86_64", "arm64-v8a"))
        assertEquals("SkyADB-1.2.3-beta-x86_64.apk", abi?.first)
        val universal = selectUpdateAsset("1.2.3-beta", assets, listOf("arm64-v8a"))
        assertEquals("SkyADB-1.2.3-beta.apk", universal?.first)
    }

    @Test
    fun handlesCustomVersionSuffix() {
        val assets = listOf(
            "SkyADB-1.0.4-English-fix-release.apk" to url("universal"),
            "SkyADB-1.0.4-English-fix-release-armeabi-v7a.apk" to url("v7a"),
        )
        val selected = selectUpdateAsset("1.0.4-English-fix", assets, listOf("armeabi-v7a"))
        assertEquals("SkyADB-1.0.4-English-fix-release-armeabi-v7a.apk", selected?.first)
    }

    @Test
    fun returnsNullWhenNoApkAssets() {
        assertNull(selectUpdateAsset("1.2.3", emptyList(), listOf("arm64-v8a")))
        assertNull(
            selectUpdateAsset(
                "1.2.3",
                listOf("notes.txt" to url("notes.txt")),
                listOf("arm64-v8a"),
            ),
        )
    }

    @Test
    fun defaultAssetNamesMatchReleaseConvention() {
        assertEquals("SkyADB-1.2.3-release.apk", defaultUpdateAssetName("1.2.3"))
        assertEquals("SkyADB-1.2.3-beta.apk", defaultUpdateAssetName("1.2.3-beta"))
        assertEquals(
            "SkyADB-1.0.4-English-fix-beta.apk",
            defaultUpdateAssetName("1.0.4-English-fix-beta"),
        )
    }
}
