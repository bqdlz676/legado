package io.legado.app.ui.card

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB233 · 卡片元信息行排布器决策表回归 pin（纯 JVM，零平台依赖）。
 *
 * 本批只钉既有行为，不引入新语义（W22）：宽度单位 / 分隔符 / 类型封闭集沿用既有实现，
 * 不新增口径。与既有 [CardMetaPlannerTest] 及早期 [CardPinMetaContractTest] 的分工：既有件与
 * 早期 pin 已覆盖全显示 / 整体省略 / 单字段截断字符数守恒、常量现值、类型次序 tuple、
 * 重复先于宽度、宽度先于空白、入参不回写与显示省略守恒；本件只钉空集先于宽度闸、
 * 类型重复先于空白文案闸、截断字段留存原始文案与省略标记长度、首字段不计分隔符成本、
 * 事件入口空集拒绝、四档拒绝原因留痕、首字段定序与类型封闭集规模，逐条回源
 * app/src/main/java/io/legado/app/ui/card/CardMetaPlanner.kt 与 CardMetaState.kt 行号。
 *
 * 顶层名带 CardPin2 前缀，与早期 WB216 Card pin 及既有件区分。
 */
class CardPin2MetaContractTest {

    private fun field(type: MetaFieldType, text: String, priority: Int) =
        MetaField(type = type, text = text, priority = priority)

    private fun plan(fields: List<MetaField>, width: Int): CardMetaState =
        CardMetaPlanner.plan(fields, width)

    private fun rejected(state: CardMetaState): CardMetaState.Rejected =
        state as CardMetaState.Rejected

    // ---------- 校验档优先级 ----------

    @Test
    fun `empty field set outranks non positive width`() {
        // 被 pin：CardMetaPlanner.kt:64-68 空集闸先于 :77-82 宽度闸命中；空集即回 EMPTY_FIELD_SET
        val state = plan(emptyList(), width = 0)
        assertEquals(MetaRejectReason.EMPTY_FIELD_SET, rejected(state).reason)
    }

    @Test
    fun `duplicate type outranks blank text`() {
        // 被 pin：CardMetaPlanner.kt:70-76 类型重复闸先于 :83-89 空白文案闸命中
        val fields = listOf(
            field(MetaFieldType.SOURCE, "来源甲", 2),
            field(MetaFieldType.SOURCE, "   ", 1),
        )
        val state = rejected(plan(fields, width = 20))
        assertEquals(MetaRejectReason.DUPLICATE_TYPE, state.reason)
    }

    // ---------- 截断留存与标记 ----------

    @Test
    fun `truncated keeps original field text and marks one ellipsis char`() {
        // 被 pin：CardMetaPlanner.kt:111 Truncated.field 保留原始完整文案，截断结果见 truncatedText
        // 被 pin：CardMetaPlanner.kt:106-109 retained 按宽度取前缀；:109 文案 = 前缀 + ELLIPSIS
        val source = field(MetaFieldType.SOURCE, "一二三四五六", 3)
        val truncated = plan(listOf(source), width = 2) as CardMetaState.Truncated
        assertEquals("一二三四五六", truncated.field.text)
        assertEquals(2, truncated.retainedChars)
        assertEquals(4, truncated.droppedChars)
        assertEquals("一二…", truncated.truncatedText)
        // 省略标记占一个字符槽：最终上屏文案长 = 保留前缀长 + 标记长
        assertEquals(truncated.retainedChars + CardMetaBudget.ELLIPSIS.length, truncated.truncatedText.length)
        assertTrue(truncated.truncatedText.endsWith(CardMetaBudget.ELLIPSIS))
    }

    // ---------- 分隔符只计后续字段 ----------

    @Test
    fun `head field charged no separator cost second field charged separator`() {
        // 被 pin：CardMetaPlanner.kt:45 后续字段成本 = 字段宽 + SEPARATOR_UNITS；首字段 selected += head 不计分隔符
        // 首字段 3 字符宽 4 容纳；次字段 3 字符 + 1 分隔 = 4 > 剩余 1，整体省略
        val fields = listOf(
            field(MetaFieldType.SOURCE, "甲乙丙", 2),
            field(MetaFieldType.WORD_COUNT, "丁戊己", 1),
        )
        val arranged = plan(fields, width = 4) as CardMetaState.Arranged
        assertEquals(1, arranged.displayed.size)
        assertEquals(1, arranged.omittedCount)
        assertEquals(MetaFieldType.SOURCE, arranged.displayed[0].type)
    }

    // ---------- 事件入口 ----------

    @Test
    fun `event entry empty field set rejects same as direct plan`() {
        // 被 pin：CardMetaPlanner.kt:59-60 事件入口转 plan；空集拒绝口径与直裁一致
        val viaEvent = CardMetaPlanner.plan(
            CardMetaEvent.Layout(fields = emptyList(), availableWidth = 20),
        )
        assertEquals(MetaRejectReason.EMPTY_FIELD_SET, rejected(viaEvent).reason)
    }

    // ---------- 四档拒绝原因留痕 ----------

    @Test
    fun `every reject reason carries non blank detail`() {
        // 被 pin：CardMetaPlanner.kt:65/72/78/85 各拒绝态 detail 为非空定位说明，带实际非法值与阈值口径
        val empty = rejected(plan(emptyList(), width = 20))
        assertEquals(MetaRejectReason.EMPTY_FIELD_SET, empty.reason)
        assertTrue(empty.detail.isNotBlank())

        val duplicate = rejected(
            plan(
                listOf(field(MetaFieldType.SOURCE, "来源甲", 2), field(MetaFieldType.SOURCE, "来源乙", 1)),
                width = 20,
            ),
        )
        assertEquals(MetaRejectReason.DUPLICATE_TYPE, duplicate.reason)
        assertTrue(duplicate.detail.isNotBlank())

        val nonPositive = rejected(plan(listOf(field(MetaFieldType.TIME, "周五", 1)), width = 0))
        assertEquals(MetaRejectReason.NON_POSITIVE_WIDTH, nonPositive.reason)
        assertTrue(nonPositive.detail.isNotBlank())

        val blank = rejected(plan(listOf(field(MetaFieldType.WORD_COUNT, "   ", 1)), width = 20))
        assertEquals(MetaRejectReason.BLANK_TEXT, blank.reason)
        assertTrue(blank.detail.isNotBlank())
    }

    // ---------- 定序首字段 ----------

    @Test
    fun `arranged displayed head is highest priority field`() {
        // 被 pin：CardMetaPlanner.kt:34 head = ordered.first()；:42 selected += head，首项即最高优先级
        val fields = listOf(
            field(MetaFieldType.WORD_COUNT, "字数", 1),
            field(MetaFieldType.TIME, "时间", 3),
            field(MetaFieldType.SOURCE, "来源", 2),
        )
        val arranged = plan(fields, width = 100) as CardMetaState.Arranged
        assertEquals(MetaFieldType.TIME, arranged.displayed[0].type)
        assertEquals(MetaFieldType.SOURCE, arranged.displayed[1].type)
        assertEquals(MetaFieldType.WORD_COUNT, arranged.displayed[2].type)
    }

    // ---------- 类型封闭集规模 ----------

    @Test
    fun `field type closed set pinned to three entries`() {
        // 被 pin：CardMetaState.kt:60-69 类型封闭集三档：SOURCE(0) / WORD_COUNT(1) / TIME(2)
        assertEquals(3, MetaFieldType.entries.size)
        assertEquals(
            listOf(MetaFieldType.SOURCE, MetaFieldType.WORD_COUNT, MetaFieldType.TIME),
            MetaFieldType.entries,
        )
    }
}
