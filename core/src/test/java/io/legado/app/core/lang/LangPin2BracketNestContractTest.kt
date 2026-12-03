package io.legado.app.core.lang

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BracketNestChecker] 决策表回归 pin 测试（LangPin2 第二批；纯 JVM，只用 org.junit，
 * 不引 Android / androidx / io.legado.app.ui.* 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把 [BracketNestChecker] 既有公开入口的既有
 * 分支行为逐条钉死（W22：只钉既有行为）。既有 [BracketNestCheckerTest] 已覆盖单层 / 多层
 * 配对、四类交叉嵌套、未闭合 / 多余闭括号留痕、跨种错配、全半角归一、深度超限 / 超长 /
 * 空串 / 未配对超限拒绝、emoji 码点下标、幂等与扫描序；本件只补既有测试未显式钉的残余分支：
 * 三项上限常量冻结、未配对等值上限放行、未闭合与多余闭合合计口径、错配 / 栈空不计配对数、
 * 配对事件回指开括号下标、入栈深度序列、六角括号与单书名号配对、深度拒绝原样带回、未闭合
 * 按入栈序排列。阈值沿用源码当前取值，源码常量无规格条文处写「沿用既有实现，不新增口径」。
 *
 * 被 pin 源码：
 *  - core/src/main/java/io/legado/app/core/lang/BracketNestChecker.kt
 *  - core/src/main/java/io/legado/app/core/lang/BracketNestState.kt
 *
 * 单测只写不跑，留 B 段云端 CI 执行。
 */
class LangPin2BracketNestContractTest {

    private val checker: BracketNestChecker get() = BracketNestChecker

    /** 从拒绝结论里取 Rejected 分支；该落拒绝态却落已校验时这里抛 ClassCastException。 */
    private fun asRejected(result: BracketNestState): BracketNestState.Rejected =
        result as BracketNestState.Rejected

    /** 从已校验结论里取 Validated 分支；边界态走错分支时这里抛 ClassCastException。 */
    private fun asValidated(result: BracketNestState): BracketNestState.Validated =
        result as BracketNestState.Validated

    // ---- 上限触顶 / 常量冻结 ----

    /** 三项公开上限沿用既有取值，钉当前值防漂移；规格无条文，沿用既有实现，不新增口径。 */
    @Test
    fun pin_frozenLimitConstants() {
        // BracketNestChecker.kt:27 MAX_DEPTH = 4（兜底口径，沿用既有实现，不新增口径）
        assertEquals(4, BracketNestChecker.MAX_DEPTH)
        // BracketNestChecker.kt:30 MAX_INPUT_LENGTH = 2_000_000（回源 TextNormalizer.kt:59）
        assertEquals(2_000_000, BracketNestChecker.MAX_INPUT_LENGTH)
        // BracketNestChecker.kt:33 MAX_UNPAIRED = 8（兜底口径，沿用既有实现，不新增口径）
        assertEquals(8, BracketNestChecker.MAX_UNPAIRED)
    }

    // ---- 边界值：等值上限放行 ----

    /** 未配对数恰为上限 8 仍放行：判据为 `> MAX_UNPAIRED`，等值不触发拒绝。 */
    @Test
    fun pin_unpairedAtUpperBoundAccepted() {
        // BracketNestChecker.kt:152 unpaired > MAX_UNPAIRED 才拒绝，等值 8 落 Validated
        val result = asValidated(checker.check(")".repeat(BracketNestChecker.MAX_UNPAIRED)))
        assertEquals(BracketNestChecker.MAX_UNPAIRED, result.extraClosed.size)
        assertEquals(0, result.unclosed.size)
    }

    /** 未闭合与多余闭合合计口径：4 处未闭合 + 4 处错配闭合合计 8，恰在上限内放行。 */
    @Test
    fun pin_mixedUnclosedAndExtraWithinBound() {
        // BracketNestChecker.kt:150-151 unclosed 取留栈开括号，extraClosed 含错配闭括号
        // BracketNestChecker.kt:152 合计 > 8 才拒绝，合计 8 落 Validated
        val result = asValidated(checker.check("((((" + "]]]]"))
        assertEquals(4, result.unclosed.size)
        assertEquals(4, result.extraClosed.size)
        assertEquals(BracketNestChecker.MAX_UNPAIRED, result.unclosed.size + result.extraClosed.size)
    }

    // ---- 计数口径：错配 / 栈空不计配对 ----

    /** 栈空闭括号计入 closeCount 但不计 matchedCount；openCount 保持为零。 */
    @Test
    fun pin_extraCloseCountedInCloseNotMatched() {
        // BracketNestChecker.kt:128 闭括号一律计入 closeCount
        // BracketNestChecker.kt:129-131 栈空记入 extraClosed，不走 L136 配对计数
        val result = asValidated(checker.check(")"))
        val count = result.counts.getValue(BracketNestKind.ROUND)
        assertEquals(0, count.openCount)
        assertEquals(1, count.closeCount)
        assertEquals(0, count.matchedCount)
        assertEquals(1, result.extraClosed.size)
        assertEquals(0, result.unclosed.size)
    }

    // ---- 事件回指 ----

    /** 配对出栈事件回指被配对开括号的码点下标；闭括号下标随扫描序对位。 */
    @Test
    fun pin_closedEventPointsAtMatchedOpenerIndex() {
        // BracketNestChecker.kt:137 Closed(mark, topMark.index)：matchedIndex 指向栈顶开括号
        val result = asValidated(checker.check("(春秋)"))
        val closed = result.events.filterIsInstance<BracketNestEvent.Closed>().first()
        assertEquals(0, closed.matchedIndex)
        assertEquals(3, closed.mark.index)
        assertEquals(BracketNestRole.CLOSE, closed.mark.role)
    }

    /** 入栈事件携带入栈后深度；两层同种嵌套深度序列为 1、2。 */
    @Test
    fun pin_openedDepthAfterPushSequence() {
        // BracketNestChecker.kt:113-115 depth = stack.size，Opened 带 depthAfterPush
        val result = asValidated(checker.check("((a))"))
        val opened = result.events.filterIsInstance<BracketNestEvent.Opened>()
        assertEquals(listOf(1, 2), opened.map { it.depthAfterPush })
    }

    // ---- 全角 / 六角 / 单书名号归一 ----

    /** 六角括号〔〕与单书名号〈〉同种归一配对，互不串种。 */
    @Test
    fun pin_hexBracketAndSingleBookTitlePair() {
        // BracketNestChecker.kt:41 〔入 SQUARE；L45 〈入 BOOK_TITLE
        // BracketNestChecker.kt:54 〕配 SQUARE；L58 〉配 BOOK_TITLE
        val result = asValidated(checker.check("〔〈a〉〕"))
        assertEquals(2, result.maxDepth)
        assertEquals(0, result.unclosed.size)
        assertEquals(0, result.extraClosed.size)
        assertEquals(1, result.counts.getValue(BracketNestKind.SQUARE).matchedCount)
        assertEquals(1, result.counts.getValue(BracketNestKind.BOOK_TITLE).matchedCount)
    }

    // ---- 拒绝分支 ----

    /** 深度超限拒绝：原始输入原样带回，事件末位为拒绝事件。 */
    @Test
    fun pin_depthExceededRejectEchoesRaw() {
        // BracketNestChecker.kt:116-122 第五层入栈即停止并落 DEPTH_EXCEEDED
        // BracketNestState.kt:147-152 Rejected.text 为原始输入串，末位为拒绝事件
        val raw = "((((("
        val result = asRejected(checker.check(raw))
        assertEquals(BracketNestRejectReason.DEPTH_EXCEEDED, result.reason)
        assertEquals(raw, result.text)
        assertTrue(result.events.last() is BracketNestEvent.Rejected)
    }

    // ---- 确定序 ----

    /** 未闭合列表按入栈序（扫描序）升序排列，不依赖哈希序。 */
    @Test
    fun pin_unclosedListInPushOrder() {
        // BracketNestChecker.kt:150 unclosed = stack.map { it.second }，栈按入栈序保留
        val result = asValidated(checker.check("(A(B"))
        assertEquals(listOf(0, 2), result.unclosed.map { it.index })
    }
}
