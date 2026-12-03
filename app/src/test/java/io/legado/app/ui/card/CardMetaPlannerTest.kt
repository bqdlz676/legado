package io.legado.app.ui.card

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 卡片元信息行排布器单测（纯 JVM，不拉起 Compose / 平台运行时）。
 *
 * 覆盖：三字段全显示、超宽省略最低优先级、省略多个字段、单字段超宽截断、截断边界恰好等于宽度、
 * 字段类型重复拒绝、字段集空拒绝、宽度 0 / 负值拒绝、字段文本空拒绝、优先级排序、同优先级按类型序、
 * 幂等、单字段、分隔符计入宽度、大样本抽样、确定序（入参换序结果一致）、截断回报字符数、事件入口一致。
 * 样例全部为合成文案，无系统时钟、无网络、无真实字形度量。
 */
class CardMetaPlannerTest {

    private fun field(type: MetaFieldType, text: String, priority: Int) =
        MetaField(type = type, text = text, priority = priority)

    private fun plan(fields: List<MetaField>, width: Int): CardMetaState =
        CardMetaPlanner.plan(fields, width)

    private fun arranged(state: CardMetaState): CardMetaState.Arranged =
        state as CardMetaState.Arranged

    private fun truncated(state: CardMetaState): CardMetaState.Truncated =
        state as CardMetaState.Truncated

    private fun rejected(state: CardMetaState): CardMetaState.Rejected =
        state as CardMetaState.Rejected

    // ─────────────────────────── 主路径：全显示 ───────────────────────────

    @Test
    fun `three fields all displayed when width ample`() {
        val fields = listOf(
            field(MetaFieldType.SOURCE, "敦煌馆藏", 3),
            field(MetaFieldType.WORD_COUNT, "1.2万字", 2),
            field(MetaFieldType.TIME, "周五", 1),
        )
        val state = arranged(plan(fields, width = 100))
        assertEquals(3, state.displayed.size)
        assertEquals(0, state.omittedCount)
        assertEquals(MetaFieldType.SOURCE, state.displayed[0].type)
        assertEquals(MetaFieldType.WORD_COUNT, state.displayed[1].type)
        assertEquals(MetaFieldType.TIME, state.displayed[2].type)
    }

    @Test
    fun `single field within width arranges without omission`() {
        val state = arranged(
            plan(listOf(field(MetaFieldType.SOURCE, "馆藏", 5)), width = 8),
        )
        assertEquals(1, state.displayed.size)
        assertEquals(0, state.omittedCount)
    }

    // ─────────────────────────── 超宽：整体省略 ───────────────────────────

    @Test
    fun `over width omits lowest priority field`() {
        // 宽 11：来源 4 + 间隔 1 + 字数 6 = 11 恰好容纳；时间最低优先级整体省略。
        val fields = listOf(
            field(MetaFieldType.SOURCE, "敦煌馆藏", 3),
            field(MetaFieldType.WORD_COUNT, "一万二千余字", 2),
            field(MetaFieldType.TIME, "冬", 1),
        )
        val state = arranged(plan(fields, width = 11))
        assertEquals(2, state.displayed.size)
        assertEquals(1, state.omittedCount)
        assertEquals(MetaFieldType.SOURCE, state.displayed[0].type)
        assertEquals(MetaFieldType.WORD_COUNT, state.displayed[1].type)
    }

    @Test
    fun `omits multiple lower priority fields when head only fits`() {
        // 宽 4：仅来源 2 字符容纳；字数、时间两档整体省略。
        val fields = listOf(
            field(MetaFieldType.SOURCE, "馆藏", 3),
            field(MetaFieldType.WORD_COUNT, "字数统计", 2),
            field(MetaFieldType.TIME, "年代久远", 1),
        )
        val state = arranged(plan(fields, width = 4))
        assertEquals(1, state.displayed.size)
        assertEquals(2, state.omittedCount)
    }

    @Test
    fun `separator counts toward available width`() {
        // 两字段各 2 字符：宽 4 不含分隔符 → 次字段省略；宽 5 含 1 单位分隔符 → 两字段齐显。
        val fields = listOf(
            field(MetaFieldType.SOURCE, "甲乙", 2),
            field(MetaFieldType.WORD_COUNT, "丙丁", 1),
        )
        val tight = arranged(plan(fields, width = 4))
        assertEquals(1, tight.displayed.size)
        assertEquals(1, tight.omittedCount)

        const val looseWidth = 5
        val loose = arranged(plan(fields, width = looseWidth))
        assertEquals(2, loose.displayed.size)
        assertEquals(0, loose.omittedCount)
    }

    // ─────────────────────────── 超宽：单字段截断 ───────────────────────────

    @Test
    fun `single field over width is truncated with ellipsis`() {
        val state = truncated(
            plan(listOf(field(MetaFieldType.SOURCE, "一二三四五六七八九十", 3)), width = 4),
        )
        assertEquals(4, state.retainedChars)
        assertEquals(6, state.droppedChars)
        assertEquals(0, state.omittedCount)
        assertEquals("一二三四…", state.truncatedText)
    }

    @Test
    fun `truncation reports retained and dropped char count`() {
        val state = truncated(
            plan(listOf(field(MetaFieldType.TIME, "一二三四五六", 1)), width = 2),
        )
        assertEquals(state.field.text.length, state.retainedChars + state.droppedChars)
        assertEquals(2, state.retainedChars)
        assertEquals(4, state.droppedChars)
    }

    @Test
    fun `boundary exactly equal width arranges without truncation`() {
        // 字段 5 字符、可用宽 5：恰好等于宽度不截断，落已排布。
        val state = arranged(
            plan(listOf(field(MetaFieldType.WORD_COUNT, "一二三四五", 2)), width = 5),
        )
        assertEquals(1, state.displayed.size)
        assertEquals(0, state.omittedCount)
    }

    // ─────────────────────────── 拒绝态 ───────────────────────────

    @Test
    fun `empty field set rejected`() {
        val state = rejected(plan(emptyList(), width = 20))
        assertEquals(MetaRejectReason.EMPTY_FIELD_SET, state.reason)
        assertTrue(state.detail.isNotBlank())
    }

    @Test
    fun `duplicate field type rejected`() {
        val fields = listOf(
            field(MetaFieldType.SOURCE, "来源甲", 2),
            field(MetaFieldType.SOURCE, "来源乙", 1),
        )
        val state = rejected(plan(fields, width = 20))
        assertEquals(MetaRejectReason.DUPLICATE_TYPE, state.reason)
    }

    @Test
    fun `zero width rejected`() {
        val fields = listOf(field(MetaFieldType.SOURCE, "来源", 1))
        val state = rejected(plan(fields, width = 0))
        assertEquals(MetaRejectReason.NON_POSITIVE_WIDTH, state.reason)
    }

    @Test
    fun `negative width rejected`() {
        val fields = listOf(field(MetaFieldType.SOURCE, "来源", 1))
        val state = rejected(plan(fields, width = -3))
        assertEquals(MetaRejectReason.NON_POSITIVE_WIDTH, state.reason)
    }

    @Test
    fun `blank field text rejected`() {
        val blank = listOf(field(MetaFieldType.TIME, "   ", 1))
        val state = rejected(plan(blank, width = 20))
        assertEquals(MetaRejectReason.BLANK_TEXT, state.reason)

        val empty = listOf(field(MetaFieldType.WORD_COUNT, "", 1))
        assertEquals(
            MetaRejectReason.BLANK_TEXT,
            rejected(plan(empty, width = 20)).reason,
        )
    }

    // ─────────────────────────── 排序与确定性 ───────────────────────────

    @Test
    fun `sorts displayed fields by priority descending`() {
        val fields = listOf(
            field(MetaFieldType.WORD_COUNT, "字数", 1),
            field(MetaFieldType.TIME, "时间", 3),
            field(MetaFieldType.SOURCE, "来源", 2),
        )
        val state = arranged(plan(fields, width = 100))
        assertEquals(MetaFieldType.TIME, state.displayed[0].type)
        assertEquals(MetaFieldType.SOURCE, state.displayed[1].type)
        assertEquals(MetaFieldType.WORD_COUNT, state.displayed[2].type)
    }

    @Test
    fun `same priority falls back to fixed type order`() {
        val fields = listOf(
            field(MetaFieldType.TIME, "时间", 0),
            field(MetaFieldType.SOURCE, "来源", 0),
            field(MetaFieldType.WORD_COUNT, "字数", 0),
        )
        val state = arranged(plan(fields, width = 100))
        assertEquals(MetaFieldType.SOURCE, state.displayed[0].type)
        assertEquals(MetaFieldType.WORD_COUNT, state.displayed[1].type)
        assertEquals(MetaFieldType.TIME, state.displayed[2].type)
    }

    @Test
    fun `plan is idempotent across repeated calls`() {
        val fields = listOf(
            field(MetaFieldType.SOURCE, "来源甲", 3),
            field(MetaFieldType.WORD_COUNT, "字数乙", 2),
            field(MetaFieldType.TIME, "时间丙", 1),
        )
        assertEquals(plan(fields, width = 12), plan(fields, width = 12))
    }

    @Test
    fun `deterministic order regardless of input permutation`() {
        val fields = listOf(
            field(MetaFieldType.SOURCE, "来源甲", 3),
            field(MetaFieldType.WORD_COUNT, "字数乙", 2),
            field(MetaFieldType.TIME, "时间丙", 1),
        )
        val reversed = fields.reversed()
        assertEquals(plan(fields, width = 12), plan(reversed, width = 12))
    }

    @Test
    fun `event entry matches direct plan entry`() {
        val fields = listOf(
            field(MetaFieldType.SOURCE, "来源甲", 3),
            field(MetaFieldType.WORD_COUNT, "字数乙", 2),
        )
        val direct = plan(fields, width = 20)
        val viaEvent = CardMetaPlanner.plan(
            CardMetaEvent.Layout(fields = fields, availableWidth = 20),
        )
        assertEquals(direct, viaEvent)
    }

    // ─────────────────────────── 大样本抽样 ───────────────────────────

    @Test
    fun `large sample sampling keeps omitted plus displayed equal input size`() {
        var arrangedCount = 0
        var truncatedCount = 0
        repeat(50) { index ->
            val source = field(MetaFieldType.SOURCE, "来源${index % 7}", 3)
            val word = field(MetaFieldType.WORD_COUNT, "字数${index % 5}", 2)
            val time = field(MetaFieldType.TIME, "时${index % 3}", 1)
            val width = 2 + (index % 10)
            val state = plan(listOf(source, word, time), width)
            when (state) {
                is CardMetaState.Arranged -> {
                    arrangedCount += 1
                    assertEquals(3, state.displayed.size + state.omittedCount)
                }
                is CardMetaState.Truncated -> {
                    truncatedCount += 1
                    assertEquals(2, state.omittedCount)
                }
                is CardMetaState.Rejected -> assertTrue(false)
            }
        }
        assertTrue(arrangedCount + truncatedCount == 50)
        assertTrue(arrangedCount > 0)
    }
}
