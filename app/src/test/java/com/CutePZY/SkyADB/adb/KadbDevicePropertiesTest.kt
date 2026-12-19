package com.CutePZY.SkyADB.adb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KadbDevicePropertiesTest {
    @Test
    fun parseDeviceProperties_extractsGetpropLines() {
        val output = """
            [ro.product.brand]: [HUAWEI]
            [ro.product.manufacturer]: [HUAWEI]
            [ro.product.model]: [MNA-AL00]
            [ro.build.version.security_patch]: [2026-11-01]
            [ro.build.version.release]: [12]
        """.trimIndent()

        val properties = parseDeviceProperties(output)

        assertEquals("HUAWEI", properties["ro.product.brand"])
        assertEquals("HUAWEI", properties["ro.product.manufacturer"])
        assertEquals("MNA-AL00", properties["ro.product.model"])
        assertEquals("2026-11-01", properties["ro.build.version.security_patch"])
        assertEquals("12", properties["ro.build.version.release"])
    }

    @Test
    fun parseDeviceProperties_ignoresMalformedAndEmptyLines() {
        val output = "[ro.product.brand]: [Google]\n\nnot a property\n[empty]: []\n[ro.product.device]: [oriole]"

        val properties = parseDeviceProperties(output)

        assertEquals(3, properties.size)
        assertEquals("Google", properties["ro.product.brand"])
        assertEquals("", properties["empty"])
        assertEquals("oriole", properties["ro.product.device"])
        assertTrue(properties["ro.product.brand"]?.trim() == "Google")
    }
}
