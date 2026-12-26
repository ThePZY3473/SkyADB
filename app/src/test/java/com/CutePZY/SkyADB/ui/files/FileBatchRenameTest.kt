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

    @Test fun insertsTokenAtCursorOrSelection() {
        // 光标在中间：插入到光标处而不是末尾
        assertEquals(BatchTextInsertion("{P}{T}{S}", 6), BatchRenameRules.insertAtSelection("{P}{S}", 3, 3, "{T}"))
        // 有选区：替换选区
        assertEquals(BatchTextInsertion("a{N}d", 4), BatchRenameRules.insertAtSelection("abcd", 1, 3, "{N}"))
        // 反向选区（2..0 为同一选区）与越界安全处理
        assertEquals(BatchTextInsertion("{P}c", 3), BatchRenameRules.insertAtSelection("abc", 2, 0, "{P}"))
        assertEquals(BatchTextInsertion("xyz", 3), BatchRenameRules.insertAtSelection("", 5, 7, "xyz"))
        // 空 token / 无变化
        assertEquals(BatchTextInsertion("abc", 1), BatchRenameRules.insertAtSelection("abc", 1, 1, ""))
    }

    @Test fun detectsMillisecondTimeFieldsOutsideQuotes() {
        assertFalse(BatchRenameRules.timePatternHasMillis("yyyy-MM-dd_HH-mm-ss"))
        assertTrue(BatchRenameRules.timePatternHasMillis("HH:mm:ss.SSS"))
        assertTrue(BatchRenameRules.timePatternHasMillis("ssS"))
        assertFalse(BatchRenameRules.timePatternHasMillis("yyyy 'S' MM"))
        // '' 表示字面引号，其后的 S 仍未被引用，因此视为毫秒字段
        assertTrue(BatchRenameRules.timePatternHasMillis("yyyy ''S''"))
    }

    @Test fun formatsTimePatternAndToleratesInvalidPattern() {
        assertEquals("19700101 00:00:00", BatchRenameRules.formatTimePattern("yyyyMMdd HH:mm:ss", 0L, zone))
        assertEquals("", BatchRenameRules.formatTimePattern("bad'[", 0L, zone))
        assertTrue(BatchRenameRules.validateTimePattern("yyyy-MM-dd HH:mm:ss"))
    }
}
