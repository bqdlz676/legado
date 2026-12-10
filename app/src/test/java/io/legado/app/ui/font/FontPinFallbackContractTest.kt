package io.legado.app.ui.font

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB213 回归 pin · 字体回退链状态机决策表现状锁定（只钉既有行为，不新增口径）。
 *
 * 被钉对象：[FontFallbackMachine] / [FontFallbackState] / [FontFallbackThresholds]。
 * 既有行为由 [FontFallbackMachineTest] 覆盖主路径，本件只补钉：阈值常量取值、
 * 代理对整体计数、trim 名义键判重、码位上界合法区间、去重保序、拒绝态原因字段、
 * 同输入同输出幂等。断言逐条注释注明源码行号；纯 JVM 驱动，不引用 Android 类型。
 */
class FontPinFallbackContractTest {

    private fun candidate(name: String, priority: Int, vararg ranges: CodeRange) =
        FontFallbackCandidate(name, ranges.toList(), priority)

    private fun range(start: Int, end: Int) = CodeRange(start, end)

    private fun textOf(vararg codepoints: Int): String = buildString {
        codepoints.forEach { appendCodePoint(it) }
    }

    // ---------- 阈值常量取值（钉现状，不新增口径） ----------

    @Test
    fun `pin min codepoint threshold is zero`() {
        // 钉现状：FontFallbackState.kt:24 MIN_CODEPOINT 含本值下界 0
        assertEquals(0, FontFallbackThresholds.MIN_CODEPOINT)
    }

    @Test
    fun `pin max codepoint threshold is u10ffff`() {
        // 钉现状：FontFallbackState.kt:27 MAX_CODEPOINT 含本值上界 0x10FFFF
        assertEquals(0x10FFFF, FontFallbackThresholds.MAX_CODEPOINT)
    }

    @Test
    fun `pin system fallback name is system serif`() {
        // 钉现状：FontFallbackState.kt:30 SYSTEM_FALLBACK_NAME 兜底标识 "system-serif"
        assertEquals("system-serif", FontFallbackThresholds.SYSTEM_FALLBACK_NAME)
    }

    // ---------- 边界：代理对与上界区间 ----------

    @Test
    fun `pin surrogate pair counts as one codepoint`() {
        // 钉现状：FontFallbackMachine.kt:183-185 高代理 + 低代理整体折算成一个码位，不拆半个代理对
        val chain = listOf(candidate("emoji", 0, range(0x1F600, 0x1F600)))

        val state = FontFallbackMachine.resolve(textOf(0x1F600), chain)

        assertTrue(state is FontFallbackState.Resolved)
        val resolved = state as FontFallbackState.Resolved
        assertEquals(1, resolved.totalChars)
        assertEquals(1, resolved.levelHits.first().hitCount)
    }

    @Test
    fun `pin upper bound interval end is legal and resolves`() {
        // 钉现状：FontFallbackMachine.kt:132-133 上界含本值，end == MAX_CODEPOINT 不判越界
        // 钉现状：FontFallbackState.kt:27 合法区间上界 0x10FFFF
        val chain = listOf(candidate("edge", 0, range(0x4E00, 0x10FFFF)))

        val state = FontFallbackMachine.resolve(textOf(0x10FFFF), chain)

        assertTrue(state is FontFallbackState.Resolved)
        assertEquals(1, (state as FontFallbackState.Resolved).totalChars)
    }

    // ---------- 拒绝分支：名义键 trim 判重 ----------

    @Test
    fun `pin trimmed nominal duplicate rejected with trimmed key`() {
        // 钉现状：FontFallbackMachine.kt:121-122 判重按 trim 后名义键，重复键原样回传 trim 值
        // 钉现状：FontFallbackState.kt:135 DuplicateCandidate(key, reason)
        val chain = listOf(
            candidate(" song ", 0, range(0x4E00, 0x9FFF)),
            candidate("song", 1, range(0x0061, 0x007A)),
        )

        val state = FontFallbackMachine.resolve(textOf(0x5B57), chain)

        assertTrue(state is FontFallbackState.Rejected.DuplicateCandidate)
        val rejected = state as FontFallbackState.Rejected.DuplicateCandidate
        assertEquals("song", rejected.key)
        assertTrue(rejected.reason.isNotBlank())
    }

    @Test
    fun `pin deduplicate trims key and keeps first object`() {
        // 钉现状：FontFallbackMachine.kt:109-110 去重按 trim 键判重，保留首次出现候选对象
        val chain = listOf(
            candidate(" song ", 0, range(0x4E00, 0x9FFF)),
            candidate("song", 1, range(0x0061, 0x007A)),
        )

        val deduped = FontFallbackMachine.deduplicateByNominalKey(chain)

        assertEquals(1, deduped.size)
        assertEquals(" song ", deduped.first().name)
        assertEquals(0, deduped.first().priority)
    }

    // ---------- 拒绝态结构化原因 ----------

    @Test
    fun `pin rejected branches carry nonblank reason`() {
        // 钉现状：FontFallbackState.kt:129 Rejected.reason 为结构化说明，禁裸 null / 空白兜底
        val emptyText = FontFallbackMachine.resolve(
            "",
            listOf(candidate("song", 0, range(0x4E00, 0x9FFF))),
        )
        val emptyChain = FontFallbackMachine.resolve("abc", emptyList())
        val duplicate = FontFallbackMachine.resolve(
            textOf(0x5B57),
            listOf(
                candidate("song", 0, range(0x4E00, 0x9FFF)),
                candidate("song", 1, range(0x0061, 0x007A)),
            ),
        )
        val illegal = FontFallbackMachine.resolve(
            textOf(0x4E00),
            listOf(candidate("bad", 0, range(0x4E10, 0x4E00))),
        )

        assertTrue(emptyText is FontFallbackState.Rejected.EmptyInput)
        assertTrue(emptyChain is FontFallbackState.Rejected.EmptyChain)
        assertTrue(duplicate is FontFallbackState.Rejected.DuplicateCandidate)
        assertTrue(illegal is FontFallbackState.Rejected.IllegalInterval)
        assertTrue((emptyText as FontFallbackState.Rejected).reason.isNotBlank())
        assertTrue((emptyChain as FontFallbackState.Rejected).reason.isNotBlank())
        assertTrue((duplicate as FontFallbackState.Rejected).reason.isNotBlank())
        assertTrue((illegal as FontFallbackState.Rejected).reason.isNotBlank())
    }

    // ---------- 幂等 / 确定序 ----------

    @Test
    fun `pin same input resolves identically`() {
        // 钉现状：FontFallbackMachine.kt:14 同输入同输出，不读时钟 / 随机源 / 外部字体表
        // 钉现状：FontFallbackMachine.kt:50 按 priority 再按名义键字典序排序，结果不依赖 hash 序
        val chain = listOf(
            candidate("cjk", 1, range(0x4E00, 0x9FFF)),
            candidate("latin", 0, range(0x0061, 0x007A)),
        )

        val first = FontFallbackMachine.resolve("a字", chain)
        val second = FontFallbackMachine.resolve("a字", chain)

        assertEquals(first, second)
        assertFalse(first is FontFallbackState.Rejected)
    }
}
