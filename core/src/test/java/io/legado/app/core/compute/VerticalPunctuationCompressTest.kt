package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * [VerticalPunctuationCompress] 竖排标点压缩单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：成对括注全宽、孤儿单侧半宽、两点连排前者半宽、三点及以上
 * 压到下限、总宽与重排信号、空行 / 行宽 0 / 下限越界三拒绝分支、朝向标记、确定性；
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class VerticalPunctuationCompressTest {

    /** 从任意可成行结果取决策表；落 InsufficientData 直接失败，避免空断言兜底。 */
    private fun lineOf(result: CompressResult): CompressedLine = when (result) {
        is CompressResult.Compressed -> result.line
        is CompressResult.PartiallyCompressed -> result.line
        is CompressResult.Unchanged -> result.line
        is CompressResult.InsufficientData -> {
            fail("不应落入 InsufficientData：${result.reason}")
            throw IllegalStateException("unreachable")
        }
    }

    /** 取指定下标槽位；越界即失败，避免下标错配被 `!= null` 类断言掩盖。 */
    private fun slotOf(line: CompressedLine, index: Int): CompressSlot =
        line.slots.getOrNull(index) ?: run {
            fail("槽位下标 $index 越界：行内共 ${line.slots.size} 槽")
            throw IllegalStateException("unreachable")
        }

    @Test
    fun `成对引号两侧各取全宽角色记为开侧闭侧`() {
        // 红点：成对引号被压半宽，或配对角色记成孤儿，断言会红。
        val result = VerticalPunctuationCompress.compress("「甲乙」", lineCapacityCells = 10f)
        val line = lineOf(result)
        val openQuote = slotOf(line, 0)
        val closeQuote = slotOf(line, 3)
        assertEquals(PairRole.Open, openQuote.pairRole)
        assertEquals(PairRole.Close, closeQuote.pairRole)
        assertEquals(VerticalPunctuationCompress.NORMAL_CELLS, openQuote.widthCells, 1e-6f)
        assertEquals(VerticalPunctuationCompress.NORMAL_CELLS, closeQuote.widthCells, 1e-6f)
        assertFalse(openQuote.compressed)
        assertFalse(closeQuote.compressed)
    }

    @Test
    fun `成对括号两侧各取全宽不压窄`() {
        // 红点：成对括号被按半宽括注压缩，断言会红。
        val result = VerticalPunctuationCompress.compress("（甲乙）", lineCapacityCells = 10f)
        val line = lineOf(result)
        assertEquals(PairRole.Open, slotOf(line, 0).pairRole)
        assertEquals(PairRole.Close, slotOf(line, 3).pairRole)
        assertEquals(VerticalPunctuationCompress.NORMAL_CELLS, slotOf(line, 0).widthCells, 1e-6f)
        assertEquals(VerticalPunctuationCompress.NORMAL_CELLS, slotOf(line, 3).widthCells, 1e-6f)
    }

    @Test
    fun `成对书名号两侧各取全宽`() {
        // 红点：书名号开 / 闭侧被压半宽或角色错配，断言会红。
        val result = VerticalPunctuationCompress.compress("《甲乙》", lineCapacityCells = 10f)
        val line = lineOf(result)
        assertEquals(PairRole.Open, slotOf(line, 0).pairRole)
        assertEquals(PairRole.Close, slotOf(line, 3).pairRole)
        assertEquals(VerticalPunctuationCompress.NORMAL_CELLS, slotOf(line, 0).widthCells, 1e-6f)
        assertEquals(VerticalPunctuationCompress.NORMAL_CELLS, slotOf(line, 3).widthCells, 1e-6f)
    }

    @Test
    fun `不成对开引号单侧压半宽记孤儿开侧`() {
        // 红点：孤儿开侧仍按全宽，或角色未标 OrphanOpen，断言会红。
        val result = VerticalPunctuationCompress.compress("「甲乙丙", lineCapacityCells = 10f)
        assertTrue(result is CompressResult.PartiallyCompressed)
        val line = lineOf(result)
        val orphan = slotOf(line, 0)
        assertEquals(PairRole.OrphanOpen, orphan.pairRole)
        assertEquals(VerticalPunctuationCompress.HALF_CELLS, orphan.widthCells, 1e-6f)
        assertTrue(orphan.compressed)
    }

    @Test
    fun `不成对闭括号单侧压半宽记孤儿闭侧`() {
        // 红点：孤儿闭侧仍按全宽，或角色未标 OrphanClose，断言会红。
        val result = VerticalPunctuationCompress.compress("甲乙丙」", lineCapacityCells = 10f)
        assertTrue(result is CompressResult.PartiallyCompressed)
        val line = lineOf(result)
        val orphan = slotOf(line, 3)
        assertEquals(PairRole.OrphanClose, orphan.pairRole)
        assertEquals(VerticalPunctuationCompress.HALF_CELLS, orphan.widthCells, 1e-6f)
        assertTrue(orphan.compressed)
    }

    @Test
    fun `两个点号连排前者压半宽后者保持全宽`() {
        // 红点：两点都压半宽 / 都不压，或压宽方向写反（后者被压），断言会红。
        val result = VerticalPunctuationCompress.compress("好极了。，", lineCapacityCells = 10f)
        val line = lineOf(result)
        val former = slotOf(line, 3)
        val latter = slotOf(line, 4)
        assertEquals(VerticalPunctuationCompress.HALF_CELLS, former.widthCells, 1e-6f)
        assertEquals(VerticalPunctuationCompress.NORMAL_CELLS, latter.widthCells, 1e-6f)
        assertTrue(former.compressed)
        assertFalse(latter.compressed)
    }

    @Test
    fun `三个点号连排全体压到最小占位下限`() {
        // 红点：三连点未压到下限，或宽度跌破下限，断言会红。
        val result = VerticalPunctuationCompress.compress("山高。，、", lineCapacityCells = 10f)
        val line = lineOf(result)
        for (index in 2..4) {
            val mark = slotOf(line, index)
            assertEquals(VerticalPunctuationCompress.MIN_PUNCT_CELLS, mark.widthCells, 1e-6f)
            assertTrue(mark.compressed)
        }
    }

    @Test
    fun `压缩后行总宽小于原始基准且省下格数为正`() {
        // 红点：压缩后总宽未下降，或省下格数算成 0 / 负值，断言会红。
        val result = VerticalPunctuationCompress.compress("好极了。，", lineCapacityCells = 10f)
        val line = lineOf(result)
        assertTrue(line.compressedWidthCells < line.originalWidthCells)
        val compressed = result as CompressResult.Compressed
        assertTrue(compressed.savedWidthCells > 0f)
        assertEquals(line.originalWidthCells - line.compressedWidthCells, compressed.savedWidthCells, 1e-6f)
    }

    @Test
    fun `压缩后仍超单行容量触发重排`() {
        // 红点：行宽超容量却未置重排信号，断言会红。
        val result = VerticalPunctuationCompress.compress("甲乙丙丁戊己庚辛壬癸", lineCapacityCells = 3f)
        val line = lineOf(result)
        assertTrue(line.reflowRequired)
        assertTrue(line.compressedWidthCells > 3f)
    }

    @Test
    fun `压缩后未超单行容量不触发重排`() {
        // 红点：容量充裕却误置重排信号，断言会红。
        val result = VerticalPunctuationCompress.compress("好极了。，", lineCapacityCells = 10f)
        val line = lineOf(result)
        assertFalse(line.reflowRequired)
        assertTrue(line.compressedWidthCells <= 10f)
    }

    @Test
    fun `纯汉字无标点行保持原样各槽整格`() {
        // 红点：无标点行被误判压缩，或整格基准被改丢，断言会红。
        val result = VerticalPunctuationCompress.compress("甲乙丙丁戊己", lineCapacityCells = 10f)
        assertTrue(result is CompressResult.Unchanged)
        val line = lineOf(result)
        assertEquals(6, line.slots.size)
        line.slots.forEach { slot ->
            assertEquals(VerticalPunctuationCompress.NORMAL_CELLS, slot.widthCells, 1e-6f)
            assertFalse(slot.compressed)
        }
    }

    @Test
    fun `空行与纯空白行拒绝走数据不足分支`() {
        // 红点：空串 / 空白串被产出空决策表或默认值兜底，断言会红。
        val empty = VerticalPunctuationCompress.compress("", lineCapacityCells = 10f)
        assertTrue(empty is CompressResult.InsufficientData)
        assertTrue((empty as CompressResult.InsufficientData).reason.isNotBlank())

        val blank = VerticalPunctuationCompress.compress("   ", lineCapacityCells = 10f)
        assertTrue(blank is CompressResult.InsufficientData)
        assertTrue((blank as CompressResult.InsufficientData).reason.isNotBlank())
    }

    @Test
    fun `占位宽度为零或为负拒绝走数据不足分支`() {
        // 红点：行宽 0 / 负值被按 0 宽静默兜底，断言会红。
        val zero = VerticalPunctuationCompress.compress("甲乙", lineCapacityCells = 0f)
        assertTrue(zero is CompressResult.InsufficientData)
        assertTrue((zero as CompressResult.InsufficientData).reason.isNotBlank())

        val negative = VerticalPunctuationCompress.compress("甲乙", lineCapacityCells = -1f)
        assertTrue(negative is CompressResult.InsufficientData)
        assertTrue((negative as CompressResult.InsufficientData).reason.isNotBlank())
    }

    @Test
    fun `行宽低于压缩下限越界拒绝并注明下限依据`() {
        // 红点：低于下限的行宽被放行落格，断言会红。
        val result = VerticalPunctuationCompress.compress("甲乙", lineCapacityCells = 0.1f)
        assertTrue(result is CompressResult.InsufficientData)
        val reason = (result as CompressResult.InsufficientData).reason
        assertTrue(reason.isNotBlank())
        assertTrue(reason.contains("下限"))
    }

    @Test
    fun `不配对成对标线进部分压缩态原因非空`() {
        // 红点：不配对行落进 Compressed / Unchanged，或原因写成空串，断言会红。
        val result = VerticalPunctuationCompress.compress("「甲乙」丙」", lineCapacityCells = 10f)
        assertTrue(result is CompressResult.PartiallyCompressed)
        val partial = result as CompressResult.PartiallyCompressed
        assertTrue(partial.reason.isNotBlank())
        val orphanClose = partial.line.slots.first { it.pairRole == PairRole.OrphanClose }
        assertEquals(VerticalPunctuationCompress.HALF_CELLS, orphanClose.widthCells, 1e-6f)
    }

    @Test
    fun `同一输入两次结果逐槽宽度与重排信号一致确定性`() {
        // 红点：相同输入两次调用宽度 / 总宽 / 重排信号漂移，断言会红。
        val first = VerticalPunctuationCompress.compress("「好极了。，、」", lineCapacityCells = 10f)
        val second = VerticalPunctuationCompress.compress("「好极了。，、」", lineCapacityCells = 10f)
        val firstLine = lineOf(first)
        val secondLine = lineOf(second)
        assertEquals(firstLine.slots.size, secondLine.slots.size)
        firstLine.slots.forEachIndexed { index, slot ->
            assertEquals(secondLine.slots[index].widthCells, slot.widthCells, 1e-6f)
            assertEquals(secondLine.slots[index].pairRole, slot.pairRole)
        }
        assertEquals(firstLine.compressedWidthCells, secondLine.compressedWidthCells, 1e-6f)
        assertEquals(firstLine.reflowRequired, secondLine.reflowRequired)
    }

    @Test
    fun `半角 ASCII 标点标记躺倒朝向全角句读保持正立`() {
        // 红点：朝向集写反（全角躺倒 / 半角正立），断言会红。
        val result = VerticalPunctuationCompress.compress("a,b。", lineCapacityCells = 10f)
        val line = lineOf(result)
        assertEquals(GlyphOrientation.Upright, slotOf(line, 0).orientation)
        assertEquals(GlyphOrientation.Rotated, slotOf(line, 1).orientation)
        assertEquals(GlyphOrientation.Upright, slotOf(line, 2).orientation)
        assertEquals(GlyphOrientation.Upright, slotOf(line, 3).orientation)
    }
}
