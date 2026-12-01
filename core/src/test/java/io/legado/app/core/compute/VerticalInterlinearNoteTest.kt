package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [VerticalInterlinearNote] 竖排双行夹注（小字注）排布单测（纯 JVM）。
 *
 * 基线口径：一字一格、字格宽 1 格、双行上限二十格、嵌套三层上限、每侧一字；子列归属按偶位左行、
 * 奇位右行现场复算。本件只算双行分块：不缩进、不判标点悬挂、不排注音；缩进归 W143
 * [IndentHierarchy]，标点占位归 W61 / W126 竖排标点件，测试不触碰其口径。
 */
class VerticalInterlinearNoteTest {

    /** 基线规格便捷构造：缺省与 [InterlinearNoteConfig.Default] 同值，边界用例逐项覆盖。 */
    private fun config(
        width: Float = 1f,
        maxCells: Int = 20,
        maxNest: Int = 3,
        sideChars: Int = 1,
    ) = InterlinearNoteConfig(
        cellWidthCells = width,
        maxDoubleLineCells = maxCells,
        maxNestLevel = maxNest,
        sideCharsPerBlock = sideChars,
    )

    /** 注文便捷构造：文本给足长度，层级 / 起止标记按用例覆盖。 */
    private fun note(
        text: String = "高山流水遇知音",
        level: Int = 0,
        open: Char? = null,
        close: Char? = null,
        anchor: Char? = null,
    ) = InterlinearNoteInput(
        noteText = text,
        nestLevel = level,
        openMarker = open,
        closeMarker = close,
        anchorBodyChar = anchor,
    )

    @Test
    fun `四字注文双行并排左右子列各归两字`() {
        // 红点：双行被排成单列，或左右归属互换，left / right 断言会红。
        val result = VerticalInterlinearNote.plan(note("高山流水"), config())
        assertTrue(result is InterlinearNoteResult.Laid)
        val cells = (result as InterlinearNoteResult.Laid).cells
        assertEquals(2, cells.size)
        assertEquals(listOf('高', '流'), cells[0].leftLane + cells[1].leftLane)
        assertEquals(listOf('山', '水'), cells[0].rightLane + cells[1].rightLane)
    }

    @Test
    fun `左行先排偶位字符归左子列`() {
        // 红点：先右后左，偶位字落进右行，leftLane 断言会红。
        val result = VerticalInterlinearNote.plan(note("甲乙丙丁戊"), config())
        val laid = result as InterlinearNoteResult.Laid
        val left = laid.cells.flatMap { it.leftLane }
        assertEquals(listOf('甲', '丙', '戊'), left)
    }

    @Test
    fun `奇偶交替奇位字符归右子列`() {
        // 红点：奇偶不分流，右行空或混入偶位字，rightLane 断言会红。
        val result = VerticalInterlinearNote.plan(note("甲乙丙丁戊己"), config())
        val laid = result as InterlinearNoteResult.Laid
        val right = laid.cells.flatMap { it.rightLane }
        assertEquals(listOf('乙', '丁', '己'), right)
    }

    @Test
    fun `单侧子列宽为字格宽的一半`() {
        // 红点：半格宽漂移成整格或不足半格，laneWidthCells 断言会红。
        val result = VerticalInterlinearNote.plan(note("一二"), config(width = 2f))
        val block = (result as InterlinearNoteResult.Laid).cells[0]
        assertEquals(1f, block.laneWidthCells, 1e-6f)
    }

    @Test
    fun `小注字高为正文一半`() {
        // 红点：半字高比例漂移成整字高，glyphHeightRatio 断言会红。
        val result = VerticalInterlinearNote.plan(note("一二"), config())
        val block = (result as InterlinearNoteResult.Laid).cells[0]
        assertEquals(0.5f, block.glyphHeightRatio, 1e-6f)
    }

    @Test
    fun `注文超长折行到下一个注文格块`() {
        // 红点：超长注文被裁尾挤回首块，块数少于注文流应有值，cells.size 断言会红。
        val result = VerticalInterlinearNote.plan(note("一二三四五六"), config(maxCells = 20))
        val cells = (result as InterlinearNoteResult.Laid).cells
        assertEquals(3, cells.size)
        assertEquals(2, cells[2].leftLane.size + cells[2].rightLane.size)
    }

    @Test
    fun `折行后下一块保持双行配对连续`() {
        // 红点：折行后右行断档或顺序错位，跨块左右拼接断言会红。
        val result = VerticalInterlinearNote.plan(note("一二三四五六七八"), config())
        val laid = result as InterlinearNoteResult.Laid
        val rebuilt = laid.cells.flatMap { it.leftLane.zip(it.rightLane).flatMap { p -> listOf(p.first, p.second) } }
        assertEquals(listOf('一', '二', '三', '四', '五', '六', '七', '八'), rebuilt)
    }

    @Test
    fun `注文块避让正文锚点不叠绘`() {
        // 红点：避让标记被误置 false，正文会叠进注文子列，bodyCharReserved 断言会红。
        val result = VerticalInterlinearNote.plan(note("一二", anchor = '山'), config())
        val laid = result as InterlinearNoteResult.Laid
        assertTrue(laid.cells.all { it.bodyCharReserved })
        assertEquals('山', laid.note.anchorBodyChar)
    }

    @Test
    fun `起止标记成对闭合照常双行排定`() {
        // 红点：成对标记被误判单边开口落 Split，结果类型断言会红。
        val result = VerticalInterlinearNote.plan(
            note("夹注在此", open = '〔', close = '〕'),
            config(),
        )
        assertTrue(result is InterlinearNoteResult.Laid)
    }

    @Test
    fun `注文含嵌套括注降级单行并记降级原因`() {
        // 红点：嵌套括注被照常双行排定，或降级原因为空，类型与 reason 断言会红。
        val result = VerticalInterlinearNote.plan(note("（外层〔内层注〕复述）"), config())
        assertTrue(result is InterlinearNoteResult.Degraded)
        val degraded = result as InterlinearNoteResult.Degraded
        assertTrue(degraded.reason.contains("嵌套括注"))
        assertTrue(degraded.reason.contains("单行"))
    }

    @Test
    fun `注文为空拒绝排定落数据不足`() {
        // 红点：空注文被补默认字排进双行，结果类型断言会红。
        val result = VerticalInterlinearNote.plan(note("   "), config())
        assertTrue(result is InterlinearNoteResult.InsufficientData)
        assertTrue((result as InterlinearNoteResult.InsufficientData).reason.contains("注文为空"))
    }

    @Test
    fun `字格宽为零拒绝排定落数据不足`() {
        // 红点：零宽被按一格兜底，结果类型断言会红。
        val result = VerticalInterlinearNote.plan(note("一二"), config(width = 0f))
        assertTrue(result is InterlinearNoteResult.InsufficientData)
        assertTrue((result as InterlinearNoteResult.InsufficientData).reason.contains("字格宽"))
    }

    @Test
    fun `双行上限为零拒绝排定落数据不足`() {
        // 红点：零上限被按默认容量兜底，结果类型断言会红。
        val result = VerticalInterlinearNote.plan(note("一二"), config(maxCells = 0))
        assertTrue(result is InterlinearNoteResult.InsufficientData)
        assertTrue((result as InterlinearNoteResult.InsufficientData).reason.contains("双行上限"))
    }

    @Test
    fun `同规格同注文两次排布结果确定一致`() {
        // 红点：分块引入无序遍历或随机序，两次结果不等，assertEquals 会红。
        val first = VerticalInterlinearNote.plan(note("明月松间照"), config())
        val second = VerticalInterlinearNote.plan(note("明月松间照"), config())
        assertEquals(first, second)
    }

    @Test
    fun `注文超双行容量拒绝不裁尾`() {
        // 红点：超长注文被静默裁尾挤进容量，结果类型断言会红。
        val result = VerticalInterlinearNote.plan(note("一二三四五六"), config(maxCells = 2, sideChars = 1))
        assertTrue(result is InterlinearNoteResult.InsufficientData)
        val reason = (result as InterlinearNoteResult.InsufficientData).reason
        assertTrue(reason.contains("超过双行容量"))
        assertTrue(reason.contains("6 字"))
    }

    @Test
    fun `嵌套深度越界拒绝排定落数据不足`() {
        // 红点：越界层级被压到上限照常排，结果类型断言会红。
        val result = VerticalInterlinearNote.plan(note("一二", level = 5), config(maxNest = 3))
        assertTrue(result is InterlinearNoteResult.InsufficientData)
        assertTrue((result as InterlinearNoteResult.InsufficientData).reason.contains("超过上限"))
    }

    @Test
    fun `缺止标记开口未闭合落拆分态`() {
        // 红点：单边开标记被当成成对处理落 Laid，结果类型断言会红。
        val result = VerticalInterlinearNote.plan(note("夹注", open = '〔'), config())
        assertTrue(result is InterlinearNoteResult.Split)
        val split = result as InterlinearNoteResult.Split
        assertTrue(split.reason.contains("缺止标记"))
    }

    @Test
    fun `缺起标记闭合无开口落拆分态`() {
        // 红点：单边闭标记被当成成对处理落 Laid，结果类型断言会红。
        val result = VerticalInterlinearNote.plan(note("夹注", close = '〕'), config())
        assertTrue(result is InterlinearNoteResult.Split)
        val split = result as InterlinearNoteResult.Split
        assertTrue(split.reason.contains("缺起标记"))
    }

    @Test
    fun `奇数字符末块右行为空左行落末字`() {
        // 红点：末块右行凭空补位或末字错位，左右列断言会红。
        val result = VerticalInterlinearNote.plan(note("甲乙丙"), config())
        val laid = result as InterlinearNoteResult.Laid
        val last = laid.cells.last()
        assertEquals(listOf('丙'), last.leftLane)
        assertEquals(emptyList<Char>(), last.rightLane)
    }

    @Test
    fun `单侧容量为零拒绝排定落数据不足`() {
        // 红点：零单侧容量被按一字兜底，结果类型断言会红。
        val result = VerticalInterlinearNote.plan(note("一二"), config(sideChars = 0))
        assertTrue(result is InterlinearNoteResult.InsufficientData)
        assertTrue((result as InterlinearNoteResult.InsufficientData).reason.contains("单侧容量"))
    }

    @Test
    fun `未带起止标记的白文夹注照常排定`() {
        // 红点：无标记被误判单边开口落 Split，结果类型断言会红。
        val result = VerticalInterlinearNote.plan(note("白文夹注"), config())
        assertTrue(result is InterlinearNoteResult.Laid)
        assertFalse((result as InterlinearNoteResult.Laid).cells.isEmpty())
    }
}
