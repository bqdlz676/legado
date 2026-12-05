package io.legado.app.core.a2.autoname2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * autoname2 三件（Kernel / Model / Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：书名作者拼成候选；非法字符与控制字符替换为下划线；
 * 超上限截断并剥尾部填充；撞名追加 ` (n)`；书名作者皆空走兜底，兜底也空判 invalid；
 * 统计画像逐趟对账，快照只读。
 */
class AutoName2Test {

    /** 正例：书名 + 作者用连接符拼成候选，无替换无截断无避让。 */
    @Test
    fun normalComposeTitleAuthor() {
        val outcome = AutoName2.build("红楼梦", "曹雪芹")
        assertEquals("红楼梦 - 曹雪芹", outcome.finalName)
        assertEquals("红楼梦 - 曹雪芹", outcome.baseName)
        assertEquals(AutoNameMark2.PLAIN, outcome.mark)
        assertEquals(0, outcome.replacedIllegal)
        assertFalse(outcome.truncated)
        assertFalse(outcome.suffixed)
    }

    /** 正例：非法字符逐字替换为下划线，替换个数与最终串逐项对账。 */
    @Test
    fun illegalCharsReplaced() {
        val outcome = AutoName2.build("红/楼:梦*?", "曹 雪 芹")
        assertEquals("红_楼_梦__ - 曹 雪 芹", outcome.finalName)
        assertEquals(4, outcome.replacedIllegal)
        assertEquals(AutoNameMark2.PLAIN, outcome.mark)
    }

    /** 正例：书名空、作者非空，候选取作者。 */
    @Test
    fun authorOnlyBecomesName() {
        val outcome = AutoName2.build("", "鲁迅")
        assertEquals("鲁迅", outcome.finalName)
        assertEquals(AutoNameMark2.PLAIN, outcome.mark)
    }

    /** 正例：作者空、书名非空，候选取书名。 */
    @Test
    fun titleOnlyBecomesName() {
        val outcome = AutoName2.build("呐喊", "  ")
        assertEquals("呐喊", outcome.finalName)
        assertEquals(AutoNameMark2.PLAIN, outcome.mark)
    }

    /** 正例：自定义连接符替换默认 ` - `。 */
    @Test
    fun customSeparatorJoins() {
        val outcome = AutoName2.build("三体", "刘慈欣", separator = "·")
        assertEquals("三体·刘慈欣", outcome.finalName)
    }

    /** 正例：既有名集合不含主名，不追加序号。 */
    @Test
    fun freeNameNoSuffix() {
        val outcome = AutoName2.build("围城", "钱钟书", used = setOf("边城"))
        assertEquals("围城", outcome.finalName)
        assertFalse(outcome.suffixed)
    }

    /** 边界：主名撞既有名，首避让序号为 (1)。 */
    @Test
    fun firstCollisionGetsOne() {
        val outcome = AutoName2.build("西游记", "吴承恩", used = setOf("西游记"))
        assertEquals("西游记 (1)", outcome.finalName)
        assertTrue(outcome.suffixed)
    }

    /** 边界：(1) 也被占用时，序号递增到 (2)。 */
    @Test
    fun secondCollisionGetsTwo() {
        val outcome = AutoName2.build(
            "西游记",
            "吴承恩",
            used = setOf("西游记", "西游记 (1)"),
        )
        assertEquals("西游记 (2)", outcome.finalName)
        assertTrue(outcome.suffixed)
    }

    /** 边界：超长主名截断到字符上限，标 CLAMPED；上限 ≤0 按 64 兜底不判非法。 */
    @Test
    fun longNameClampedToLimit() {
        val outcome = AutoName2.build("abcdefghij", "", maxNameLength = 6)
        assertEquals("abcdef", outcome.baseName)
        assertTrue(outcome.truncated)
        assertEquals(AutoNameMark2.CLAMPED, outcome.mark)

        val fallbackLimit = AutoName2.build("长篇书名甲乙丙丁", "", maxNameLength = 0)
        assertEquals(AutoNameMark2.PLAIN, fallbackLimit.mark)
        assertEquals(8, fallbackLimit.finalName.length)
    }

    /** 边界：截断后剥掉尾部残留的下划线，不留悬空填充。 */
    @Test
    fun clampTrimsTrailingUnderscore() {
        val outcome = AutoName2.build("a/b/c/d", "", maxNameLength = 4)
        assertEquals("a_b_c", outcome.baseName)
        assertTrue(outcome.truncated)
    }

    /** 边界：首尾空白被清洗，不进入候选名。 */
    @Test
    fun surroundingWhitespaceTrimmed() {
        val outcome = AutoName2.build("  水浒  ", "  ")
        assertEquals("水浒", outcome.finalName)
    }

    /** 边界：码位 <32 的控制字符同样替换为下划线并计数。 */
    @Test
    fun controlCharReplaced() {
        val outcome = AutoName2.build("红楼\u0001梦", "")
        assertEquals("红楼_梦", outcome.finalName)
        assertEquals(1, outcome.replacedIllegal)
    }

    /** 画像：累加器逐趟累计三态、替换字符与序号避让，快照只读对账。 */
    @Test
    fun statsRecorderAccumulatesMarks() {
        val recorder = AutoName2Stats2Recorder()
        recorder.record(AutoName2.build("平凡的世界", "路遥"))
        recorder.record(AutoName2.build("abcdefghij", "", maxNameLength = 4))
        recorder.record(AutoName2.build("  ", " ", fallback = "未命名"))
        recorder.record(AutoName2.build("", "", fallback = "   "))

        val snap = recorder.snapshot()
        assertEquals(4, snap.candidateCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(0, snap.suffixedCount)

        recorder.record(AutoName2.build("边城", "", used = setOf("边城")))
        assertEquals(1, recorder.snapshot().suffixedCount)
        assertEquals(AutoName2Stats2.Empty, AutoName2Stats2.Empty)
    }

    /** 非法：书名作者皆空，兜底名清洗后也为空，回执空串标 INVALID。 */
    @Test
    fun emptyBothAndEmptyFallbackInvalid() {
        val outcome = AutoName2.build("", "", fallback = "   ")
        assertEquals("", outcome.finalName)
        assertEquals("", outcome.baseName)
        assertEquals(AutoNameMark2.INVALID, outcome.mark)
    }

    /** 非法兜底：书名作者皆空但兜底名可用，走 ASSUMED 态产出兜底候选。 */
    @Test
    fun emptyBothWithFallbackAssumed() {
        val outcome = AutoName2.build("  ", " ", fallback = "未命名")
        assertEquals("未命名", outcome.finalName)
        assertEquals(AutoNameMark2.ASSUMED, outcome.mark)
    }
}
