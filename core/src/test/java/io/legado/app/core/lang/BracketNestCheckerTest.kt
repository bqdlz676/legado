package io.legado.app.core.lang

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BracketNestChecker] 单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 对账口径（逐字回源 `core/src/main/java/io/legado/app/core/lang/BracketNestChecker.kt`）：
 * 全角半角同种归一配对；跨种错配开括号留未闭合、闭括号留多余闭合；栈空闭括号记多余；
 * 深度超上限立即停止并回报已达深度；空串 / 超硬上限 / 未配对超上限落
 * [BracketNestState.Rejected]；位置用码点下标，emoji 不偏移；同输入幂等、事件按扫描序。
 * 断言同时绑状态名与计数 / 下标，禁 `assertTrue(true)`、禁只断状态不断定位。
 *
 * 每条用例标注「改哪一行生产代码会让它红」：生产件只读，本文件不改动它。
 */
class BracketNestCheckerTest {

    private val checker = BracketNestChecker

    /** 取结论 sealed 分支名：状态断言走 assertEquals，不写 `assertTrue(...) is ...`。 */
    private fun stateName(result: BracketNestState): String = when (result) {
        is BracketNestState.Validated -> "Validated"
        is BracketNestState.Rejected -> "Rejected"
    }

    /** 从已校验结论里取 Validated 分支；红点：边界态走错分支时这里直接抛 ClassCastException。 */
    private fun asValidated(result: BracketNestState): BracketNestState.Validated =
        result as BracketNestState.Validated

    /** 从拒绝结论里取 Rejected 分支；红点：该落拒绝态却落了已校验时这里抛 ClassCastException。 */
    private fun asRejected(result: BracketNestState): BracketNestState.Rejected =
        result as BracketNestState.Rejected

    @Test
    fun `单层圆括号配对成功深度为一`() {
        // 红点：配对分支漏弹栈，未闭合列表残留开括号，本用例红。
        val result = asValidated(checker.check("(春秋)"))
        assertEquals("Validated", stateName(result))
        assertEquals(1, result.maxDepth)
        assertEquals(0, result.unclosed.size)
        assertEquals(0, result.extraClosed.size)
        assertEquals(1, result.counts.getValue(BracketNestKind.ROUND).matchedCount)
    }

    @Test
    fun `两层同种嵌套深度为二`() {
        // 红点：入栈深度计数未累加，maxDepth 停在 1，本用例红。
        val result = asValidated(checker.check("((a))"))
        assertEquals(2, result.maxDepth)
        assertEquals(0, result.unclosed.size)
        assertEquals(2, result.counts.getValue(BracketNestKind.ROUND).matchedCount)
    }

    @Test
    fun `四层同种嵌套深度达上限放行`() {
        // 红点：上限判成 3，第四层入栈即误拒，本用例红。
        val result = asValidated(checker.check("((((a))))"))
        assertEquals(BracketNestChecker.MAX_DEPTH, result.maxDepth)
        assertEquals(0, result.unclosed.size)
        assertEquals(4, result.counts.getValue(BracketNestKind.ROUND).matchedCount)
    }

    @Test
    fun `四类括号交叉嵌套恰为上限`() {
        // 红点：跨种栈顶比较判反，内层先于外层错配，matchedCount 不足，本用例红。
        val result = asValidated(checker.check("([{《x》}])"))
        assertEquals(4, result.maxDepth)
        assertEquals(0, result.unclosed.size)
        assertEquals(0, result.extraClosed.size)
        assertEquals(1, result.counts.getValue(BracketNestKind.BOOK_TITLE).matchedCount)
        assertEquals(1, result.counts.getValue(BracketNestKind.CURLY).matchedCount)
        assertEquals(1, result.counts.getValue(BracketNestKind.SQUARE).matchedCount)
        assertEquals(1, result.counts.getValue(BracketNestKind.ROUND).matchedCount)
    }

    @Test
    fun `一个未闭合开括号按码点下标留痕`() {
        // 红点：收尾未把留栈开括号落进 unclosed，列表为空，本用例红。
        val result = asValidated(checker.check("(春秋"))
        assertEquals(1, result.unclosed.size)
        val mark = result.unclosed.first()
        assertEquals(BracketNestKind.ROUND, mark.kind)
        assertEquals(BracketNestRole.OPEN, mark.role)
        assertEquals(0, mark.index)
        assertEquals("(", mark.text)
    }

    @Test
    fun `一个多余闭括号按码点下标留痕`() {
        // 红点：栈空分支漏记 extraClosed，列表为空，本用例红。
        val result = asValidated(checker.check("春秋)"))
        assertEquals(1, result.extraClosed.size)
        val mark = result.extraClosed.first()
        assertEquals(BracketNestKind.ROUND, mark.kind)
        assertEquals(BracketNestRole.CLOSE, mark.role)
        assertEquals(2, mark.index)
        assertEquals(")", mark.text)
    }

    @Test
    fun `跨种错配开括号留未闭合闭括号留多余`() {
        // 红点：错配按同种配对弹栈，ROUND 开括号被误配，unclosed 为空，本用例红。
        val result = asValidated(checker.check("(]"))
        assertEquals(1, result.unclosed.size)
        assertEquals(BracketNestKind.ROUND, result.unclosed.first().kind)
        assertEquals(1, result.extraClosed.size)
        val badClose = result.extraClosed.first()
        assertEquals(BracketNestKind.SQUARE, badClose.kind)
        assertEquals(1, badClose.index)
        val mismatch = result.events.filterIsInstance<BracketNestEvent.Mismatched>().first()
        assertEquals(BracketNestKind.ROUND, mismatch.expectedKind)
    }

    @Test
    fun `全角半角同种混用可以配对`() {
        // 红点：全角闭括号未归一到 ROUND，落入多余闭合，本用例红。
        val result = asValidated(checker.check("(a）"))
        assertEquals(1, result.maxDepth)
        assertEquals(0, result.unclosed.size)
        assertEquals(0, result.extraClosed.size)
        assertEquals(1, result.counts.getValue(BracketNestKind.ROUND).matchedCount)
    }

    @Test
    fun `书名号内嵌引号字符不干扰配对`() {
        // 红点：引号被误判为某类括号入栈，书名号闭括号错配，本用例红。
        val result = asValidated(checker.check("《他说「你好」》"))
        assertEquals(1, result.maxDepth)
        assertEquals(0, result.unclosed.size)
        assertEquals(0, result.extraClosed.size)
        assertEquals(1, result.counts.getValue(BracketNestKind.BOOK_TITLE).matchedCount)
    }

    @Test
    fun `深度超上限立即停止并回报已达深度`() {
        // 红点：超限未停止继续扫，或 detail 未写已达深度，本用例红。
        val result = asRejected(checker.check("(((((a)"))
        assertEquals("Rejected", stateName(result))
        assertEquals(BracketNestRejectReason.DEPTH_EXCEEDED, result.reason)
        assertTrue(result.detail.contains("已达深度 5"))
        val last = result.events.last() as BracketNestEvent.Rejected
        assertEquals(BracketNestRejectReason.DEPTH_EXCEEDED, last.reason)
    }

    @Test
    fun `文本超硬上限显式拒绝不截断`() {
        // 红点：超上限未走拒绝分支，继续扫描出 Validated，本用例红。
        val raw = "字".repeat(BracketNestChecker.MAX_INPUT_LENGTH + 1)
        val result = asRejected(checker.check(raw))
        assertEquals(BracketNestRejectReason.OVERLONG, result.reason)
        assertEquals(raw, result.text)
    }

    @Test
    fun `空文本显式拒绝`() {
        // 红点：空串落零深度 Validated，本用例红。
        val result = asRejected(checker.check(""))
        assertEquals(BracketNestRejectReason.EMPTY, result.reason)
        assertTrue(result.detail.isNotEmpty())
    }

    @Test
    fun `emoji 前缀码点下标不偏移`() {
        // 红点：按 UTF-16 码元计下标，emoji 占两码元，'(' 下标被算成 2，本用例红。
        val result = asValidated(checker.check("😀(a)"))
        val opened = result.events.filterIsInstance<BracketNestEvent.Opened>().first()
        assertEquals(1, opened.mark.index)
        assertEquals("(", opened.mark.text)
        assertEquals(0, result.unclosed.size)
    }

    @Test
    fun `同输入两次校验逐字段一致幂等`() {
        // 红点：扫描依赖可变全局序或哈希序，两次结论计数 / 下标漂移，本用例红。
        val first = checker.check("([a] {b} 《c》)")
        val second = checker.check("([a] {b} 《c》)")
        assertEquals(first, second)
    }

    @Test
    fun `大样本抽样配对完整计数一致`() {
        // 红点：长串中途漏配或计数错位，matchedCount 不足 500，本用例红。
        val raw = "(ab)".repeat(500)
        val result = asValidated(checker.check(raw))
        assertEquals(1, result.maxDepth)
        assertEquals(0, result.unclosed.size)
        assertEquals(0, result.extraClosed.size)
        assertEquals(500, result.counts.getValue(BracketNestKind.ROUND).matchedCount)
    }

    @Test
    fun `事件与留痕按扫描序排列不依赖哈希序`() {
        // 红点：事件按种类哈希归集而非扫描序，类型序列错位，本用例红。
        val result = asValidated(checker.check("a(b]c)"))
        val types = result.events.map { it::class.simpleName }
        assertEquals(listOf("Opened", "Mismatched", "Closed"), types)
        val indices = result.events.map { event ->
            when (event) {
                is BracketNestEvent.Opened -> event.mark.index
                is BracketNestEvent.Mismatched -> event.mark.index
                is BracketNestEvent.Closed -> event.mark.index
                else -> -1
            }
        }
        assertEquals(listOf(1, 3, 5), indices)
    }

    @Test
    fun `未配对数超上限落结构性残缺拒绝`() {
        // 红点：未配对阈值未闸住，9 处多余闭合仍落 Validated，本用例红。
        val result = asRejected(checker.check(")".repeat(BracketNestChecker.MAX_UNPAIRED + 1)))
        assertEquals(BracketNestRejectReason.UNPAIRED_EXCEEDED, result.reason)
        assertTrue(result.detail.contains("未配对"))
    }

    @Test
    fun `非括号字符不计入任何计数`() {
        // 红点：普通汉字 / 标点被误归某类括号，计数非零，本用例红。
        val result = asValidated(checker.check("你好，世界。"))
        assertEquals(0, result.maxDepth)
        assertTrue(result.events.isEmpty())
        BracketNestKind.values().forEach { kind ->
            val count = result.counts.getValue(kind)
            assertEquals(0, count.openCount)
            assertEquals(0, count.closeCount)
            assertEquals(0, count.matchedCount)
        }
    }

    @Test
    fun `全角花括号与方括号嵌套配对`() {
        // 红点：全角花括号 / 六角括号未入开闭表，内层留未闭合，本用例红。
        val result = asValidated(checker.check("【｛a｝】"))
        assertEquals(2, result.maxDepth)
        assertEquals(0, result.unclosed.size)
        assertEquals(1, result.counts.getValue(BracketNestKind.SQUARE).matchedCount)
        assertEquals(1, result.counts.getValue(BracketNestKind.CURLY).matchedCount)
    }
}
