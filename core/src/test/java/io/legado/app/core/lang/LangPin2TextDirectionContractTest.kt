package io.legado.app.core.lang

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TextDirectionResolver] 决策表回归 pin 测试（LangPin2 第二批；纯 JVM，只用 org.junit，
 * 不引 Android / androidx / io.legado.app.ui.* 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把 [TextDirectionResolver] 既有公开入口的既有
 * 分支行为逐条钉死（W22：只钉既有行为）。既有 [TextDirectionResolverTest] 与 WB207
 * [LangPinTextDirectionContractTest] 已覆盖拉丁 / 阿拉伯 / 希伯来 / 汉字定向、全中性继承、
 * 无上文落 LTR、NEUTRAL 上文视同无上文、数字标点不翻转、段首强字符为准、空 / 空白 / 超长
 * 拒绝、段长等值上限放行、批量空表、已定段 inherited 恒假与上限常量冻结；本件只补既有测试
 * 未显式钉的残余分支：空串 / 超长拒绝原样带回与末位拒绝事件、假名 / 谚文 LTR 归类、强依据
 * 事件字段、中性段模型原样回显、批量中性段把有效方向续传给下一段、批量一一对应保序、上文
 * LTR 的中性段继承标记。阈值沿用源码当前取值，源码常量无规格条文处写「沿用既有实现，不新增口径」。
 *
 * 被 pin 源码：
 *  - core/src/main/java/io/legado/app/core/lang/TextDirectionResolver.kt
 *  - core/src/main/java/io/legado/app/core/lang/TextDirectionState.kt
 *
 * 单测只写不跑，留 B 段云端 CI 执行。
 */
class LangPin2TextDirectionContractTest {

    private val resolver: TextDirectionResolver get() = TextDirectionResolver

    /** 从拒绝结论里取 Rejected 分支；该落拒绝态却落定方向时这里抛 ClassCastException。 */
    private fun asRejected(result: TextDirectionState): TextDirectionState.Rejected =
        result as TextDirectionState.Rejected

    /** 从中性未定结论里取 NeutralUndetermined 分支。 */
    private fun asNeutral(result: TextDirectionState): TextDirectionState.NeutralUndetermined =
        result as TextDirectionState.NeutralUndetermined

    // ---- 拒绝分支：原样带回与末位事件 ----

    /** 空串拒绝：原文（空串）原样带回，事件末位为拒绝事件，不猜方向。 */
    @Test
    fun pin_emptyRejectEchoesRawAndLastEvent() {
        // TextDirectionResolver.kt:51-55 paragraph.isEmpty() → Rejected(EMPTY)
        // TextDirectionState.kt:141-146 Rejected.text 原样带回，events 末位为拒绝事件
        val result = asRejected(resolver.resolve(""))
        assertEquals(RejectReason.EMPTY, result.reason)
        assertEquals("", result.text)
        assertTrue(result.events.last() is DirectionEvent.Rejected)
    }

    /** 超长段拒绝：原始串原样带回不截断，事件末位为拒绝事件。 */
    @Test
    fun pin_overlongRejectEchoesRaw() {
        // TextDirectionResolver.kt:56-60 length > MAX_PARAGRAPH_LENGTH → Rejected(OVERLONG)
        val raw = "a".repeat(TextDirectionResolver.MAX_PARAGRAPH_LENGTH + 1)
        val result = asRejected(resolver.resolve(raw))
        assertEquals(RejectReason.OVERLONG, result.reason)
        assertEquals(raw, result.text)
        assertTrue(result.events.last() is DirectionEvent.Rejected)
    }

    // ---- 正常路径：LTR 块残余脚本 ----

    /** 假名（平假名 / 片假名）与谚文音节归 LTR，不并入中性或 RTL。 */
    @Test
    fun pin_kanaAndHangulResolveLtr() {
        // TextDirectionResolver.kt:164-165 平假名 0x3040..0x309F / 片假名 0x30A0..0x30FF 判 LTR
        // TextDirectionResolver.kt:168 谚文音节 0xAC00..0xD7AF 判 LTR
        val hiragana = resolver.resolve("あ")
        assertEquals(TextDirection.LTR, (hiragana as TextDirectionState.Determined).direction)
        val hangul = resolver.resolve("가")
        assertEquals(TextDirection.LTR, (hangul as TextDirectionState.Determined).direction)
    }

    /** 已定段强依据事件携带方向与依据下标，事件在末位。 */
    @Test
    fun pin_strongBasisEventCarriesDirectionAndIndex() {
        // TextDirectionResolver.kt:101 StrongBasis(strongDirection, firstStrongIndex)
        val result = resolver.resolve("  abc") as TextDirectionState.Determined
        val event = result.events.last() as DirectionEvent.StrongBasis
        assertEquals(TextDirection.LTR, event.direction)
        assertEquals(2, event.basisIndex)
        assertEquals(2, result.basisIndex)
    }

    // ---- 中性继承分支 ----

    /** 中性段模型原样回显原文；无强字符时首强位置为空、强字符计数为零。 */
    @Test
    fun pin_neutralModelEchoesRawText() {
        // TextDirectionResolver.kt:81-85 ParagraphModel 原样带 text；L87 firstStrongIndex 为空
        val raw = "123 ."
        val result = asNeutral(resolver.resolve(raw, previous = TextDirection.RTL))
        assertEquals(raw, result.model.text)
        assertNull(result.model.firstStrongIndex)
        assertEquals(0, result.model.strongCount)
    }

    /** 上文为 LTR 的中性段继承 LTR：有效方向、上文方向与继承标记对位。 */
    @Test
    fun pin_previousLtrNeutralInheritsLtr() {
        // TextDirectionResolver.kt:88-90 context 取非 NEUTRAL 上文，effective 沿用，inherited=true
        val result = asNeutral(resolver.resolve("123", previous = TextDirection.LTR))
        assertEquals(TextDirection.LTR, result.effectiveDirection)
        assertEquals(TextDirection.LTR, result.previousDirection)
        assertTrue(result.inherited)
    }

    // ---- 批量串联：中性段有效方向续传 ----

    /** 批量链中中性段把自己的有效方向作为下文上文；两段连续中性仍沿更早一段的 RTL。 */
    @Test
    fun pin_resolveAllNeutralFeedsEffectiveForward() {
        // TextDirectionResolver.kt:123-127 NeutralUndetermined 取 effectiveDirection 续传上文
        val results = resolver.resolveAll(listOf("مرحبا", "123", "456"))
        val second = asNeutral(results[1])
        val third = asNeutral(results[2])
        assertEquals(TextDirection.RTL, second.effectiveDirection)
        assertTrue(second.inherited)
        assertEquals(TextDirection.RTL, third.effectiveDirection)
        assertTrue(third.inherited)
    }

    /** 批量结果与输入一一对应、同序返回；拒绝段保留自身位置，不打乱前后段次序。 */
    @Test
    fun pin_resolveAllOneToOneOrder() {
        // TextDirectionResolver.kt:117-121 按下标序逐段判定并追加，结果与输入一一对应
        val paragraphs = listOf("abc", "", "مرحبا", "   ", "你好")
        val results = resolver.resolveAll(paragraphs)
        assertEquals(paragraphs.size, results.size)
        assertEquals(
            listOf("Determined", "Rejected", "Determined", "Rejected", "Determined"),
            results.map { it::class.simpleName },
        )
    }
}
