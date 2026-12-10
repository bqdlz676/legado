package io.legado.app.ui.card

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB216 · 卡片元信息行排布决策表回归 pin（纯 JVM，零平台依赖）。
 *
 * 本批只钉既有行为，不引入新语义（W22）：宽度单位 / 分隔符单位 / 字段上限 / 省略标记常量
 * 沿用既有实现，不新增口径。与既有 [CardMetaPlannerTest] 的分工：既有件推演全显示、整体
 * 省略、单字段截断与优先级 / 类型序；本件只钉常量现值、类型次序 tuple、截断批其余字段
 * 计入省略数、校验档优先级、入参不回写、显示与省略守恒、截断字符数守恒，逐条回源
 * app/src/main/java/io/legado/app/ui/card/CardMetaPlanner.kt 与 CardMetaState.kt 行号。
 */
class CardPinMetaContractTest {

    private fun field(type: MetaFieldType, text: String, priority: Int) =
        MetaField(type = type, text = text, priority = priority)

    private fun plan(fields: List<MetaField>, width: Int): CardMetaState =
        CardMetaPlanner.plan(fields, width)

    // ---------- 常量现状（沿用既有实现，不新增口径） ----------

    @Test
    fun `budget constants pinned to existing units limit and ellipsis`() {
        // 被 pin：CardMetaState.kt:26 UNIT_PER_CHAR = 1（兜底：纯 JVM 不持有字形表，按等宽字符槽估算，沿用既有实现，不新增口径）
        assertEquals(1, CardMetaBudget.UNIT_PER_CHAR)
        // 被 pin：CardMetaState.kt:35 SEPARATOR_UNITS = 1（兜底：间隔号「·」按一个字符槽计）
        assertEquals(1, CardMetaBudget.SEPARATOR_UNITS)
        // 被 pin：CardMetaState.kt:43 MAX_FIELDS = 3（封闭集三档字段类型数）
        assertEquals(3, CardMetaBudget.MAX_FIELDS)
        // 被 pin：CardMetaState.kt:52 ELLIPSIS = "…"（沿用仓内既有截断口径）
        assertEquals("…", CardMetaBudget.ELLIPSIS)
    }

    @Test
    fun `type order tuple pinned source zero word count one time two`() {
        // 被 pin：CardMetaState.kt:63 SOURCE(0)；:66 WORD_COUNT(1)；:69 TIME(2)；同优先级按此次序定序
        assertEquals(0, MetaFieldType.SOURCE.typeOrder)
        assertEquals(1, MetaFieldType.WORD_COUNT.typeOrder)
        assertEquals(2, MetaFieldType.TIME.typeOrder)
    }

    // ---------- 单字段截断：同批其余字段整体省略 ----------

    @Test
    fun `truncated head reports other two fields omitted`() {
        // 被 pin：CardMetaPlanner.kt:37 head 单独超宽时 truncateHead(head, ordered.size - 1, availableWidth)
        // 被 pin：CardMetaPlanner.kt:106-109 retained 按宽度取前缀，dropped = 原文长 − retained，文案 = 前缀 + ELLIPSIS
        val fields = listOf(
            field(MetaFieldType.SOURCE, "一二三四五六七八九十", 3),
            field(MetaFieldType.WORD_COUNT, "字数", 2),
            field(MetaFieldType.TIME, "周五", 1),
        )
        val truncated = plan(fields, width = 4) as CardMetaState.Truncated
        assertEquals(4, truncated.retainedChars)
        assertEquals(6, truncated.droppedChars)
        assertEquals(2, truncated.omittedCount)
        assertEquals("一二三四…", truncated.truncatedText)
    }

    @Test
    fun `truncated retained plus dropped equals original text length`() {
        // 被 pin：CardMetaPlanner.kt:108 dropped = head.text.length − retained；截断前后字符数守恒
        val source = field(MetaFieldType.TIME, "一二三四五六", 1)
        val truncated = plan(listOf(source), width = 2) as CardMetaState.Truncated
        assertEquals(source.text.length, truncated.retainedChars + truncated.droppedChars)
        assertTrue(truncated.truncatedText.endsWith(CardMetaBudget.ELLIPSIS))
    }

    // ---------- 校验档优先级 ----------

    @Test
    fun `duplicate type rejected before non positive width`() {
        // 被 pin：CardMetaPlanner.kt:70-76 类型重复闸先于 :77-82 宽度闸命中；重复即回 DUPLICATE_TYPE
        val fields = listOf(
            field(MetaFieldType.SOURCE, "来源甲", 2),
            field(MetaFieldType.SOURCE, "来源乙", 1),
        )
        val rejected = plan(fields, width = 0) as CardMetaState.Rejected
        assertEquals(MetaRejectReason.DUPLICATE_TYPE, rejected.reason)
    }

    @Test
    fun `non positive width rejected before blank text`() {
        // 被 pin：CardMetaPlanner.kt:77-82 宽度闸先于 :83-89 空白文案闸命中；宽度非正回 NON_POSITIVE_WIDTH
        val fields = listOf(field(MetaFieldType.TIME, "   ", 1))
        val rejected = plan(fields, width = 0) as CardMetaState.Rejected
        assertEquals(MetaRejectReason.NON_POSITIVE_WIDTH, rejected.reason)
    }

    // ---------- 入参不回写与守恒 ----------

    @Test
    fun `planner does not mutate input field list`() {
        // 被 pin：CardMetaPlanner.kt:14 返回新清单，不回写入参；:29-32 sortedWith 只产出新有序表
        val fields = listOf(
            field(MetaFieldType.SOURCE, "来源甲", 3),
            field(MetaFieldType.WORD_COUNT, "字数乙", 2),
            field(MetaFieldType.TIME, "时间丙", 1),
        )
        val snapshot = fields.map { it.copy() }
        plan(fields, width = 12)
        assertEquals(snapshot, fields)
    }

    @Test
    fun `arranged displayed plus omitted equals input field count`() {
        // 被 pin：CardMetaPlanner.kt:53 Arranged(displayed, omittedCount)；上屏数 + 整体省略数 = 入参字段数
        val fields = listOf(
            field(MetaFieldType.SOURCE, "甲乙", 3),
            field(MetaFieldType.WORD_COUNT, "丙丁", 2),
            field(MetaFieldType.TIME, "戊", 1),
        )
        val arranged = plan(fields, width = 4) as CardMetaState.Arranged
        assertEquals(
            fields.size,
            arranged.displayed.size + arranged.omittedCount,
        )
    }
}
