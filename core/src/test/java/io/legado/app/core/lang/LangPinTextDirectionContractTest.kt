package io.legado.app.core.lang

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TextDirectionResolver] 回归 pin 契约测试（决策表钉既有行为；纯 JVM，只用 org.junit，
 * 不引 Android / androidx / ui 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把 [TextDirectionResolver] 既有公开入口的既有
 * 分支行为逐条钉死：每条断言注释标注被 pin 的源码文件与行号；阈值沿用源码当前取值，源码常量
 * 无规格条文处写「沿用既有实现，不新增口径」。既有 [TextDirectionResolverTest] 已覆盖拉丁 /
 * 阿拉伯 / 希伯来 / 中日韩定向、全中性继承、无上文落 LTR、数字标点不翻转、段首强字符为准、
 * 空 / 空白 / 超长拒绝、批量串联与拒绝段不清上文、幂等与事件留痕；本件只补既有测试未钉的
 * NEUTRAL 上文视同无上文、段长等值上限放行、空批量返回空表、已定段 inherited 恒假与上限常量冻结。
 *
 * 〔覆盖〕正常路径（拉丁 LTR / 希伯来 RTL）、边界值（段长等值上限 4000 放行）、拒绝分支
 * （纯空白拒绝，原文原样带回、末位拒绝事件）、继承分支（上文 RTL 继承；NEUTRAL 上文兜底 LTR）、
 * 上限触顶（常量冻结）、确定序（空批量一一对应空表）。
 */
class LangPinTextDirectionContractTest {

    // ---- 正常路径 ----

    /** 拉丁段定 LTR：依据字符位于段首下标 0，已定段方向不来自上文，inherited 恒假。 */
    @Test
    fun pin_determinedLtr() {
        // TextDirectionResolver.kt:101-108 Determined：direction 取段首强字符，inherited=false
        val result = TextDirectionResolver.resolve("hello")
        val determined = result as TextDirectionState.Determined
        assertEquals(TextDirection.LTR, determined.direction)
        assertEquals(0, determined.basisIndex)
        assertFalse(determined.inherited)
        assertEquals("hello", determined.model.text)
    }

    /** 希伯来段定 RTL：首强字符下标 0，方向不被后续中性字符翻转。 */
    @Test
    fun pin_determinedRtl() {
        // TextDirectionResolver.kt:70-79 扫描首个强方向字符；L101-108 落 Determined
        val result = TextDirectionResolver.resolve("שלום")
        val determined = result as TextDirectionState.Determined
        assertEquals(TextDirection.RTL, determined.direction)
        assertEquals(0, determined.basisIndex)
    }

    // ---- 继承分支 ----

    /** 全中性段继承上文 RTL：有效方向、上文方向与继承标记对位，段模型无强字符。 */
    @Test
    fun pin_neutralInheritsRtl() {
        // TextDirectionResolver.kt:87-99 全中性：context 取上文（非 NEUTRAL），effective 沿用，inherited=true
        val result = TextDirectionResolver.resolve("123 ،.", previous = TextDirection.RTL)
        val neutral = result as TextDirectionState.NeutralUndetermined
        assertEquals(TextDirection.RTL, neutral.effectiveDirection)
        assertEquals(TextDirection.RTL, neutral.previousDirection)
        assertTrue(neutral.inherited)
        assertNull(neutral.model.firstStrongIndex)
        assertEquals(0, neutral.model.strongCount)
    }

    /** 上文传 NEUTRAL 视同无上文：兜底落 LTR，previousDirection 为空、inherited 为假。 */
    @Test
    fun pin_neutralPreviousNeutralFallsBackLtr() {
        // TextDirectionResolver.kt:88 previous?.takeIf { it != NEUTRAL } → NEUTRAL 不计入上文
        // TextDirectionResolver.kt:89-90 无上文落 FALLBACK_DIRECTION（LTR），inherited=false
        val result = TextDirectionResolver.resolve("123", previous = TextDirection.NEUTRAL)
        val neutral = result as TextDirectionState.NeutralUndetermined
        assertEquals(TextDirection.LTR, neutral.effectiveDirection)
        assertNull(neutral.previousDirection)
        assertFalse(neutral.inherited)
    }

    // ---- 拒绝分支 ----

    /** 纯空白段拒绝：原文原样带回，事件末位为拒绝事件，不猜方向。 */
    @Test
    fun pin_blankRejectedEchoesRaw() {
        // TextDirectionResolver.kt:61-65 isBlank() → Rejected(BLANK)
        val raw = "   \t "
        val result = TextDirectionResolver.resolve(raw)
        val rejected = result as TextDirectionState.Rejected
        assertEquals(RejectReason.BLANK, rejected.reason)
        assertEquals(raw, rejected.text)
        assertTrue(rejected.events.last() is DirectionEvent.Rejected)
    }

    // ---- 边界值 / 上限触顶 ----

    /** 段长等值上限放行：仅 > MAX_PARAGRAPH_LENGTH 才拒绝，等值 4000 码元参与判定。 */
    @Test
    fun pin_atMaxParagraphLength_accepted() {
        // TextDirectionResolver.kt:56 paragraph.length > MAX_PARAGRAPH_LENGTH 才拒绝，等值不触发
        // TextDirectionResolver.kt:34 MAX_PARAGRAPH_LENGTH = 4000（兜底口径，不新增口径）
        val paragraph = "a".repeat(TextDirectionResolver.MAX_PARAGRAPH_LENGTH)
        val result = TextDirectionResolver.resolve(paragraph)
        val determined = result as TextDirectionState.Determined
        assertEquals(TextDirection.LTR, determined.direction)
        assertEquals(TextDirectionResolver.MAX_PARAGRAPH_LENGTH, determined.model.strongCount)
    }

    /** 批量空表返回空表：不补默认段、不抛异常。 */
    @Test
    fun pin_resolveAllEmptyReturnsEmpty() {
        // TextDirectionResolver.kt:117-119 resolveAll：空表直接返回空结果表
        val results = TextDirectionResolver.resolveAll(emptyList())
        assertEquals(emptyList<TextDirectionState>(), results)
    }

    /** 段长上限沿用既有取值，钉当前值防漂移。 */
    @Test
    fun pin_frozenConstant() {
        // TextDirectionResolver.kt:34 MAX_PARAGRAPH_LENGTH = 4000（兜底口径，不新增口径）
        assertEquals(4000, TextDirectionResolver.MAX_PARAGRAPH_LENGTH)
    }
}
