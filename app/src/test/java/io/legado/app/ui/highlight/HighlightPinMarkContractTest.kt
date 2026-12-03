package io.legado.app.ui.highlight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 五档标记现状契约 pin（纯 JVM，零平台依赖）。
 *
 * 本批只钉既有行为，不引入新语义（W22）：把 [HighlightMark] 五档的展示名 / 语义 /
 * 色 token 名 / 优先级序位逐档钉成决策表；阈值与档位口径沿用既有实现，不新增口径。
 * 断言逐条回源 app/src/main/java/io/legado/app/ui/highlight/HighlightMark.kt 行号。
 *
 * 与既有 HighlightSpanResolverTest 的分工：既有件已覆盖档位数、dominates 互压、
 * 互斥标志与 token 反查的往返；本件补钉每一档的完整 tuple 现状与优先级降序链。
 */
class HighlightPinMarkContractTest {

    // ---------- 档位总数与声明序 ----------

    @Test
    fun `five slots pin entry count and declaration order`() {
        // 被 pin：HighlightMark.kt:45 MARK_COUNT = 5
        assertEquals(5, HighlightMark.MARK_COUNT)
        // 被 pin：HighlightMark.kt:23/:26/:29/:32/:35 五档按重点→金标→古铜标签→次要→淡记声明
        assertEquals(
            listOf(
                HighlightMark.KEY_POINT,
                HighlightMark.GOLD_MARK,
                HighlightMark.COPPER_TAG,
                HighlightMark.SECONDARY,
                HighlightMark.LIGHT_NOTE,
            ),
            HighlightMark.entries.toList(),
        )
    }

    // ---------- 逐档 tuple 现状 ----------

    @Test
    fun `key point slot pins display semantic token and priority`() {
        // 被 pin：HighlightMark.kt:23 KEY_POINT("重点", "核心句 / 必回看内容", "text-accent", 5)
        val mark = HighlightMark.KEY_POINT
        assertEquals("重点", mark.displayName)
        assertEquals("核心句 / 必回看内容", mark.semantic)
        assertEquals("text-accent", mark.colorToken)
        assertEquals(5, mark.priority)
    }

    @Test
    fun `gold mark slot pins display semantic token and priority`() {
        // 被 pin：HighlightMark.kt:26 GOLD_MARK("金标", "值得收藏的片段", "brand-gold", 4)
        val mark = HighlightMark.GOLD_MARK
        assertEquals("金标", mark.displayName)
        assertEquals("值得收藏的片段", mark.semantic)
        assertEquals("brand-gold", mark.colorToken)
        assertEquals(4, mark.priority)
    }

    @Test
    fun `copper tag slot pins display semantic token and priority`() {
        // 被 pin：HighlightMark.kt:29 COPPER_TAG("古铜标签", "归类性标签", "brand-copper", 3)
        val mark = HighlightMark.COPPER_TAG
        assertEquals("古铜标签", mark.displayName)
        assertEquals("归类性标签", mark.semantic)
        assertEquals("brand-copper", mark.colorToken)
        assertEquals(3, mark.priority)
    }

    @Test
    fun `secondary slot pins display semantic token and priority`() {
        // 被 pin：HighlightMark.kt:32 SECONDARY("次要", "随手轻记", "text-secondary", 2)
        val mark = HighlightMark.SECONDARY
        assertEquals("次要", mark.displayName)
        assertEquals("随手轻记", mark.semantic)
        assertEquals("text-secondary", mark.colorToken)
        assertEquals(2, mark.priority)
    }

    @Test
    fun `light note slot pins display semantic token and priority`() {
        // 被 pin：HighlightMark.kt:35 LIGHT_NOTE("淡记", "弱提醒 / 占位", "text-tertiary", 1)
        val mark = HighlightMark.LIGHT_NOTE
        assertEquals("淡记", mark.displayName)
        assertEquals("弱提醒 / 占位", mark.semantic)
        assertEquals("text-tertiary", mark.colorToken)
        assertEquals(1, mark.priority)
    }

    // ---------- 优先级降序链 ----------

    @Test
    fun `priority descending chain pins dominance over lower slots`() {
        // 被 pin：HighlightMark.kt:41 dominates：priority > other.priority，同档或更低返回 false
        assertTrue(HighlightMark.KEY_POINT.dominates(HighlightMark.GOLD_MARK))
        assertTrue(HighlightMark.GOLD_MARK.dominates(HighlightMark.COPPER_TAG))
        assertTrue(HighlightMark.COPPER_TAG.dominates(HighlightMark.SECONDARY))
        assertTrue(HighlightMark.SECONDARY.dominates(HighlightMark.LIGHT_NOTE))

        // 反向不压：低优先级档不压高优先级档
        assertFalse(HighlightMark.LIGHT_NOTE.dominates(HighlightMark.SECONDARY))
        assertFalse(HighlightMark.SECONDARY.dominates(HighlightMark.COPPER_TAG))
        // 同档不互压
        assertFalse(HighlightMark.KEY_POINT.dominates(HighlightMark.KEY_POINT))
    }

    @Test
    fun `declared priorities pin five down to one sequence`() {
        // 被 pin：HighlightMark.kt:23/:26/:29/:32/:35 优先级数值 5,4,3,2,1，沿用既有实现，不新增口径
        assertEquals(
            listOf(5, 4, 3, 2, 1),
            HighlightMark.entries.map { it.priority },
        )
    }

    // ---------- token 反查与互斥标志 ----------

    @Test
    fun `color token reverse lookup pins all five tokens and null otherwise`() {
        // 被 pin：HighlightMark.kt:48-49 fromColorToken：firstOrNull 命中返回档位，未命中返回 null，不做默认兜底
        assertEquals(HighlightMark.KEY_POINT, HighlightMark.fromColorToken("text-accent"))
        assertEquals(HighlightMark.GOLD_MARK, HighlightMark.fromColorToken("brand-gold"))
        assertEquals(HighlightMark.COPPER_TAG, HighlightMark.fromColorToken("brand-copper"))
        assertEquals(HighlightMark.SECONDARY, HighlightMark.fromColorToken("text-secondary"))
        assertEquals(HighlightMark.LIGHT_NOTE, HighlightMark.fromColorToken("text-tertiary"))
        assertNull(HighlightMark.fromColorToken("not-a-frozen-token"))
    }

    @Test
    fun `mutually exclusive flag pins true on every slot`() {
        // 被 pin：HighlightMark.kt:38 mutuallyExclusive = true，五档两两互斥
        assertTrue(HighlightMark.entries.all { it.mutuallyExclusive })
    }
}
