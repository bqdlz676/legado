package io.legado.app.a.format

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * format 三件（SizeUnit / Clock / FormatStats）纯 JVM 单测。
 *
 * 每条用例标注「正常 / 边界 / 非法」：正常走主格式化路径，
 * 边界兜 1023/1024 量级临界点与昨天 / 日期分界，非法校验负数、
 * 不可解析串与未来时间戳不抛异常。
 */
class FormatTest {

    /** 正常：不足 KB 的字节按原值 B 输出。 */
    @Test
    fun bytesUnderOneKB() {
        assertEquals("512 B", SizeUnit.byteSize(512))
    }

    /** 边界：1023 字节仍留在 B 档，不进位。 */
    @Test
    fun bytes1023StaysB() {
        assertEquals("1023 B", SizeUnit.byteSize(1023))
    }

    /** 边界：1024 字节进位到 KB，1.00 KB。 */
    @Test
    fun bytes1024ToKB() {
        assertEquals("1.00 KB", SizeUnit.byteSize(1024))
    }

    /** 边界：1024 KB 进位到 MB；少一档仍留 KB。 */
    @Test
    fun bytesKBToMBBoundary() {
        assertTrue(SizeUnit.byteSize(1023 * 1024).endsWith("KB"))
        assertEquals("1.00 MB", SizeUnit.byteSize(1024 * 1024))
    }

    /** 正常：1 GB 量级按 GB 输出。 */
    @Test
    fun bytesGBFormat() {
        assertEquals("1.00 GB", SizeUnit.byteSize(1024L * 1024 * 1024))
    }

    /** 边界：9999 不足万按原值；10000 进位到万。 */
    @Test
    fun numberWanBoundary() {
        assertEquals("9999", SizeUnit.humanNumber(9999))
        assertEquals("1.00 万", SizeUnit.humanNumber(10_000))
    }

    /** 边界：1 亿进位到亿档。 */
    @Test
    fun numberYiBoundary() {
        assertEquals("1.00 亿", SizeUnit.humanNumber(100_000_000))
    }

    /** 非法：负数大小数值入口判 invalid；字符串入口返回原串。 */
    @Test
    fun negativeSizeInvalid() {
        assertEquals("invalid", SizeUnit.byteSize(-1))
        assertEquals("-4096", SizeUnit.byteSize("-4096"))
        assertEquals("invalid", SizeUnit.humanNumber(-100))
        assertEquals("-88", SizeUnit.humanNumber("-88"))
    }

    /** 非法：不可解析字符串返回原串，不抛异常。 */
    @Test
    fun unparseableStringReturnsRaw() {
        assertEquals("abc", SizeUnit.byteSize("abc"))
        assertEquals("", SizeUnit.humanNumber(""))
    }

    /** 正常：当下时刻输出「刚刚」。 */
    @Test
    fun clockJustNow() {
        val now = 1_000_000_000L
        assertEquals("刚刚", Clock.relative(now, now))
    }

    /** 正常：秒 / 分钟 / 小时三档相对描述。 */
    @Test
    fun clockSecondsMinutesHours() {
        val now = 1_000_000_000L
        assertEquals("30 秒前", Clock.relative(now - 30, now))
        assertEquals("2 分钟前", Clock.relative(now - 120, now))
        assertEquals("2 小时前", Clock.relative(now - 7_200, now))
    }

    /** 边界：跨一天记「昨天」；更早落日期标签。 */
    @Test
    fun clockYesterdayAndDate() {
        val now = 172_800L
        assertEquals("昨天", Clock.relative(86_400L, now))
        assertEquals("1970-01-01", Clock.relative(0L, now))
    }

    /** 非法：未来时间戳标记 future，不抛异常。 */
    @Test
    fun clockFutureNoThrow() {
        val now = 1_000_000_000L
        assertEquals("future", Clock.relative(now + 100, now))
    }

    /** 正常：统计空基线归零；invalid 与 future 分别可计数对账。 */
    @Test
    fun statsInvalidAndFutureCount() {
        val rec = FormatStatsRecorder()
        rec.recordFormat()
        rec.recordInvalid()
        rec.recordFuture()
        val s = rec.snapshot()
        assertEquals(3L, s.formatted)
        assertEquals(1L, s.invalid)
        assertEquals(1L, s.future)
        assertEquals(0L, FormatStats.Empty.invalid)
    }
}
