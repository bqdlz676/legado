package io.legado.app.core.a2.attrs2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * attrs2 三件（AttrsParser2 / QuoteEscape2 / Attrs2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：key=value 切分；成对引号抽取；反斜杠转义还原；
 * 重复键末次写入；空值判定；裸记号落空值记 ASSUMED；未闭合引号记 CLAMPED；
 * 空键与空白串记 INVALID；统计分项对账。
 */
class Attrs2Test {

    /** 正常：两个无引号键值按空白切分，映射末次写入口径成立，PLAIN。 */
    @Test
    fun plainTwoAttrs() {
        val result = AttrsParser2.parse("a=1 b=2")
        assertEquals(2, result.entries.size)
        assertEquals("1", result.map["a"])
        assertEquals("2", result.map["b"])
        assertEquals(Attrs2Mark2.PLAIN, result.mark)
    }

    /** 正常：双引号包裹的值含空格，整体落为单值。 */
    @Test
    fun doubleQuotedValueWithSpace() {
        val result = AttrsParser2.parse("a=\"x y\"")
        assertEquals("x y", result.entries[0].value)
        assertTrue(result.entries[0].quoted)
    }

    /** 正常：单引号包裹的值同样成对抽取。 */
    @Test
    fun singleQuotedValue() {
        val result = AttrsParser2.parse("b='z'")
        assertEquals("z", result.entries[0].value)
        assertTrue(result.entries[0].quoted)
    }

    /** 正常：引号内 `\"` 转义还原为单个双引号。 */
    @Test
    fun backslashEscapedQuote() {
        val result = AttrsParser2.parse("a=\"he said \\\"hi\\\"\"")
        assertEquals("he said \"hi\"", result.entries[0].value)
    }

    /** 正常：无引号值读到空白为止，不记引号包裹。 */
    @Test
    fun unquotedValue() {
        val result = AttrsParser2.parse("a=abc")
        assertEquals("abc", result.entries[0].value)
        assertFalse(result.entries[0].quoted)
    }

    /** 正常：多空格与制表符混合分隔，三条属性全部落位。 */
    @Test
    fun repeatedWhitespaceSeparated() {
        val result = AttrsParser2.parse("a=1   b=2\tc=3")
        assertEquals(3, result.entries.size)
        assertEquals("3", result.map["c"])
    }

    /** 推定：裸记号无 `=`，按布尔属性落空值，记 ASSUMED。 */
    @Test
    fun bareTokenAssumed() {
        val result = AttrsParser2.parse("flag")
        assertEquals("flag", result.entries[0].key)
        assertEquals("", result.entries[0].value)
        assertEquals(Attrs2Mark2.ASSUMED, result.entries[0].mark)
        assertEquals(Attrs2Mark2.ASSUMED, result.mark)
    }

    /** 重复：同名键第二次出现标记 duplicate，映射末次写入为 2。 */
    @Test
    fun duplicateKeyLastWins() {
        val result = AttrsParser2.parse("a=1 a=2")
        assertEquals(2, result.entries.size)
        assertFalse(result.entries[0].duplicate)
        assertTrue(result.entries[1].duplicate)
        assertEquals("2", result.map["a"])
        assertEquals(listOf("a"), result.duplicateKeys)
    }

    /** 边界：`a=` 落为空值，空值键名单留痕。 */
    @Test
    fun emptyValueAttr() {
        val result = AttrsParser2.parse("a=")
        assertEquals("", result.entries[0].value)
        assertEquals(listOf("a"), result.emptyKeys)
    }

    /** 钳制：引号到串尾未闭合，取值夹回串尾边界，记 CLAMPED。 */
    @Test
    fun unterminatedQuoteClamped() {
        val result = AttrsParser2.parse("a=\"xyz")
        assertEquals("xyz", result.entries[0].value)
        assertEquals(Attrs2Mark2.CLAMPED, result.entries[0].mark)
        assertEquals(Attrs2Mark2.CLAMPED, result.mark)
    }

    /** 正常：`\\` 还原为反斜杠，`\n` 还原为换行符。 */
    @Test
    fun escapedBackslashAndNewline() {
        val result = AttrsParser2.parse("a=\"x\\\\y\\nz\"")
        assertEquals("x\\y\nz", result.entries[0].value)
    }

    /** 推定：未知转义序列不吞反斜杠，字面保留并记 ASSUMED。 */
    @Test
    fun unknownEscapeAssumed() {
        val result = AttrsParser2.parse("a=\"\\q\"")
        assertEquals("\\q", result.entries[0].value)
        assertEquals(Attrs2Mark2.ASSUMED, result.entries[0].mark)
    }

    /** 非法：等号前无键，条目记 INVALID，整串记 INVALID。 */
    @Test
    fun emptyKeyInvalid() {
        val result = AttrsParser2.parse("=1")
        assertEquals("", result.entries[0].key)
        assertEquals(Attrs2Mark2.INVALID, result.entries[0].mark)
        assertEquals(Attrs2Mark2.INVALID, result.mark)
    }

    /** 非法：整串空白无可切分属性，回执空条目，记 INVALID。 */
    @Test
    fun blankSourceInvalid() {
        val result = AttrsParser2.parse("   ")
        assertTrue(result.entries.isEmpty())
        assertEquals(Attrs2Mark2.INVALID, result.mark)
    }

    /** 计数：累加器对账条目 / 引号 / 重复 / 空值与三态分桶；Empty 全零。 */
    @Test
    fun recorderSnapshotCountersAndEmptyBaseline() {
        val result = AttrsParser2.parse("a=1 a=2 flag")
        val recorder = Attrs2Stats2Recorder()
        recorder.recordResult(result)
        val stats = recorder.snapshot()
        assertEquals(1, stats.rounds)
        assertEquals(3, stats.entryCount)
        assertEquals(1, stats.duplicateCount)
        assertEquals(1, stats.emptyValueCount)
        assertEquals(1, stats.assumedCount)
        assertEquals(0, stats.invalidCount)
        assertEquals(Attrs2Stats2.Empty, Attrs2Stats2.snapshot(0, 0, 0, 0, 0, 0, 0, 0))
    }
}
