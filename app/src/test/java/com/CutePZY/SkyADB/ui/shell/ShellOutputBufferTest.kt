package com.CutePZY.SkyADB.ui.shell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShellOutputBufferTest {
    @Test fun appendsChunksInOrder() {
        val buffer = ShellOutputBuffer(maxBytes = 64)
        assertTrue(buffer.append("line1\n"))
        assertTrue(buffer.append("line2\n"))
        assertEquals("line1\nline2\n", buffer.text())
        assertFalse(buffer.truncated)
        assertFalse(buffer.append(""))
    }

    @Test fun truncatesByUtf8BytesWithoutSplittingCharacters() {
        // 每个中文字符 3 字节：7 字节上限只能容纳 2 个中文字符
        val buffer = ShellOutputBuffer(maxBytes = 7)
        assertTrue(buffer.append("中文"))
        assertFalse(buffer.truncated)
        assertFalse(buffer.append("字"))
        assertTrue(buffer.truncated)
        assertEquals("中文", buffer.text())
        // 截断后的追加不会改变内容
        assertFalse(buffer.append("more"))
        assertEquals("中文", buffer.text())
    }

    @Test fun handlesAsciiBoundaryAndSurrogatePairs() {
        val ascii = ShellOutputBuffer(maxBytes = 5)
        assertTrue(ascii.append("abcdef"))
        assertTrue(ascii.truncated)
        assertEquals("abcde", ascii.text())

        // emoji 为 4 字节，上限 6 字节可容纳一个 emoji 加一个 ASCII
        val emoji = ShellOutputBuffer(maxBytes = 6)
        assertTrue(emoji.append("😀x"))
        assertEquals("😀x", emoji.text())
        assertFalse(emoji.truncated)
        val tight = ShellOutputBuffer(maxBytes = 4)
        assertTrue(tight.append("😀x"))
        assertEquals("😀", tight.text())
        assertTrue(tight.truncated)
        assertEquals(4, ShellOutputBuffer.utf8Bytes("😀".codePointAt(0)))
    }

    @Test fun defaultLimitIsOneMillionBytes() {
        assertEquals(1_000_000, ShellOutputBuffer.DefaultMaxOutputBytes)
    }
}
