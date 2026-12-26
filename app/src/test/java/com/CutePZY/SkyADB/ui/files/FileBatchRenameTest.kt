package com.CutePZY.SkyADB.ui.files

import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FileBatchRenameTest {
    private val zone = ZoneId.of("UTC")

    @Test fun splitsExtensionsAndHiddenFiles() {
        assertEquals("abc" to ".txt", BatchRenameRules.splitName("abc.txt", false))
        assertEquals("a.b" to ".txt", BatchRenameRules.splitName("a.b.txt", false))
        assertEquals(".nomedia" to "", BatchRenameRules.splitName(".nomedia", false))
        assertEquals("folder.name" to "", BatchRenameRules.splitName("folder.name", true))
    }

    @Test fun expandsTemplateAndAppliesReplacementAfterVariables() {
        val items = listOf(
            BatchRenameItem("abc.txt", false, 0L),
            BatchRenameItem("def.txt", false, 0L),
        )
        val previews = BatchRenameRules.buildPreviews(
            items,
            BatchRenameOptions(template = "{z8}{P}{S}", find = "a", replace = "X"),
            zone = zone,
        )
        assertEquals(listOf("08Xbc.txt", "09def.txt"), previews.map { it.newName })
        assertTrue(previews.all { it.valid })
    }

    @Test fun supportsRegexAndTimePattern() {
        val item = BatchRenameItem("abc.txt", false, 0L)
        val preview = BatchRenameRules.buildNewName(
            item,
            index = 0,
            options = BatchRenameOptions(template = "{T}_{P}{S}", find = "(\\d+)", replace = "N$1", useRegex = true),
            timePattern = "yyyyMMdd",
            zone = zone,
            nowMillis = 0L,
        )
        assertEquals("N19700101_abc.txt", preview.newName)
    }

    @Test fun rejectsInvalidBatchResults() {
        val preview = BatchRenameRules.buildNewName(
            BatchRenameItem("abc.txt", false, 0L),
            index = 0,
            options = BatchRenameOptions(template = "a/b"),
            timePattern = BatchRenameRules.DefaultTimePattern,
            zone = zone,
        )
        assertFalse(preview.valid)
        assertEquals("invalid", preview.error)
        assertFalse(BatchRenameRules.validateTimePattern("bad'["))
    }

    @Test fun generatesUniqueNamesKeepingExtension() {
        val existing = setOf("a.txt", "a (1).txt", "a (2).txt")
        assertEquals("a (3).txt", BatchRenameRules.uniqueName("a.txt", false) { it in existing })
        assertEquals("dir", BatchRenameRules.uniqueName("dir", true) { it != "dir" })
    }
}
