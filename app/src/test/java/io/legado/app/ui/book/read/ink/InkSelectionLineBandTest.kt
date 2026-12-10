package io.legado.app.ui.book.read.ink

import io.legado.app.ui.book.read.vertical.CharCell
import io.legado.app.ui.book.read.vertical.Column
import io.legado.app.ui.book.read.vertical.VerticalPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 逐行高亮带 / 下标换算层纯 JVM 单测（N05 选区线，W10-A 落地批）。
 *
 * ## 数据来路
 * 本文件用例全部自两份已验证结论折算，不另造口径：
 *  - W9-B《结论.md》§3「建议补的 Kotlin 单测」第 1–11 条（针对 `lineRectsOf` 逐行分组、
 *    列内并集口径、跨列间隙、单字四边、越界钳制、反序区间、列内空洞留档）；
 *  - W8-A《结论.md》§6「建议补的 Kotlin 单测」第 1–15 条（两套下标口径、标题长度、
 *    空白 / 换行 / CRLF / 全角空格 / NBSP 谓词、段落包络、摘录与落库字段）。
 *
 * 编号映射：用例名前缀 `W9-B-n` / `W8-A-n` 即对应两份结论的条目号；落地与放弃清单
 * 见 `大计划/wave10/W10-A/自检.md`。
 *
 * ## 为什么是纯 JVM
 * 被测件限定为纯函数换算层：[InkSelectionSource]（`of` / `BodyStream` / `lineRectsOf` /
 * `glyphsOf` / `pageBodyRange`）与 [InkSelectionPort]（`BodySpan` / `fromInclusive` /
 * `excerpt`），输入全部手工构造最小 [VerticalPage] / [Column] / [CharCell]，
 * 不引用 Compose / Android / `ReadBook` / 宿主件；断言只用 JUnit `Assert.*`。
 *
 * ## 编译状态
 * 本沙箱不编译、不跑 Gradle（构建只认云端 CI）；本文件仅经静态自检（括号配平、
 * 符号声明回溯、import 扫描、禁写项扫描），**未编译，待云端 CI 实跑**。
 */
class InkSelectionLineBandTest {

    // ------------------------------------------------------------------
    // 造字位槽辅助（与既有 `InkSelectionBoundsTest` 同风格）
    // ------------------------------------------------------------------

    private fun cell(
        char: Char,
        offset: Int,
        x: Float,
        y: Float,
        width: Float = 20f,
        height: Float = 30f,
    ) = CharCell(char = char, offset = offset, x = x, y = y, width = width, height = height)

    /** 三列九字页：列 A x=100、列 B x=60、列 C x=20，字框 20×30，列内行距 30。 */
    private fun threeColumnPage(): VerticalPage {
        val columnA = Column(
            cells = listOf(
                cell('甲', 0, 100f, 0f),
                cell('乙', 1, 100f, 30f),
                cell('丙', 2, 100f, 60f),
            ),
            left = 100f,
            top = 0f,
        )
        val columnB = Column(
            cells = listOf(
                cell('丁', 3, 60f, 0f),
                cell('戊', 4, 60f, 30f),
                cell('己', 5, 60f, 60f),
            ),
            left = 60f,
            top = 0f,
        )
        val columnC = Column(
            cells = listOf(
                cell('庚', 6, 20f, 0f),
                cell('辛', 7, 20f, 30f),
                cell('壬', 8, 20f, 60f),
            ),
            left = 20f,
            top = 0f,
        )
        return VerticalPage(columns = listOf(columnA, columnB, columnC), pageIndex = 0, progress = 0f)
    }

    /** 两列六字页：左列 x=0、右列 x=40，列缝 20px（左框右缘 20 → 右框左缘 40）。 */
    private fun twoColumnPage(): VerticalPage {
        val left = Column(
            cells = listOf(
                cell('甲', 0, 0f, 0f),
                cell('乙', 1, 0f, 30f),
                cell('丙', 2, 0f, 60f),
            ),
            left = 0f,
            top = 0f,
        )
        val right = Column(
            cells = listOf(
                cell('丁', 3, 40f, 0f),
                cell('戊', 4, 40f, 30f),
                cell('己', 5, 40f, 60f),
            ),
            left = 40f,
            top = 0f,
        )
        return VerticalPage(columns = listOf(left, right), pageIndex = 0, progress = 0f)
    }

    private fun emptyPage(): VerticalPage = VerticalPage(
        columns = listOf(Column(cells = emptyList(), left = 0f, top = 0f)),
        pageIndex = 0,
        progress = 0f,
    )

    // ==================================================================
    // W9-B：lineRectsOf 逐行分组（结论 §3 第 1–11 条）
    // ==================================================================

    @Test
    fun `W9-B-1 三列全覆盖：框数等于覆盖列数，顺序与 columns 一致`() {
        val stream = InkSelectionSource.of(null, "甲乙丙丁戊己庚辛壬")
        val rects = InkSelectionSource.lineRectsOf(threeColumnPage(), stream, 0, 9)

        assertEquals(3, rects.size)
        assertEquals(100f, rects[0].left, 0.001f)
        assertEquals(120f, rects[0].right, 0.001f)
        assertEquals(60f, rects[1].left, 0.001f)
        assertEquals(80f, rects[1].right, 0.001f)
        assertEquals(20f, rects[2].left, 0.001f)
        assertEquals(40f, rects[2].right, 0.001f)
    }

    @Test
    fun `W9-B-2 列内夹杂空白下标洞：仍只出一个并集框`() {
        // 甲(0) 空格(1) 乙(2) 空格(3) 丙(4)：空白不产字位，列内并集贯通到末字底。
        val stream = InkSelectionSource.of(null, "甲 乙 丙")
        val page = VerticalPage(
            columns = listOf(
                Column(
                    cells = listOf(
                        cell('甲', 0, 0f, 0f),
                        cell('乙', 1, 0f, 30f),
                        cell('丙', 2, 0f, 60f),
                    ),
                    left = 0f,
                    top = 0f,
                ),
            ),
            pageIndex = 0,
            progress = 0f,
        )

        val rects = InkSelectionSource.lineRectsOf(page, stream, 0, 5)
        assertEquals(1, rects.size)
        val box = rects.first()
        assertEquals(20f, box.width, 0.001f)
        assertEquals(0f, box.top, 0.001f)
        assertEquals(90f, box.bottom, 0.001f)
    }

    @Test
    fun `W9-B-3 跨两列：两框 x 方向不交叠，列缝保留为正间隙`() {
        val stream = InkSelectionSource.of(null, "甲乙丙丁戊己")
        val rects = InkSelectionSource.lineRectsOf(twoColumnPage(), stream, 0, 6)

        assertEquals(2, rects.size)
        val first = rects[0]
        val second = rects[1]
        assertTrue(second.left - first.right > 0f)
        assertTrue(second.left >= first.right + 20f - 0.001f)
        assertTrue(first.right <= second.left)
    }

    @Test
    fun `W9-B-4 单字选区：恰一框且四边逐边吻合该字位`() {
        val stream = InkSelectionSource.of(null, "甲乙丙丁戊己庚辛壬")
        val rects = InkSelectionSource.lineRectsOf(threeColumnPage(), stream, 4, 5)

        assertEquals(1, rects.size)
        val box = rects.first()
        assertEquals(60f, box.left, 0.001f)
        assertEquals(30f, box.top, 0.001f)
        assertEquals(80f, box.right, 0.001f)
        assertEquals(60f, box.bottom, 0.001f)
    }

    @Test
    fun `W9-B-5 跨整页：不产生首末字跨页并集大矩形`() {
        val stream = InkSelectionSource.of(null, "甲乙丙丁戊己庚辛壬")
        val rects = InkSelectionSource.lineRectsOf(threeColumnPage(), stream, 0, 9)

        assertEquals(3, rects.size)
        assertTrue(rects.all { it.width <= 20f + 0.001f })
        assertTrue(rects.all { it.height <= 90f + 0.001f })
        assertFalse(rects.any { it.width > 20f + 0.001f })
    }

    @Test
    fun `W9-B-6 起点列尾终点次列首：两框各自收缩，不补中段留白`() {
        val stream = InkSelectionSource.of(null, "甲乙丙丁戊己庚辛壬")
        val rects = InkSelectionSource.lineRectsOf(threeColumnPage(), stream, 2, 4)

        assertEquals(2, rects.size)
        val tail = rects[0]
        val head = rects[1]
        assertEquals(60f, tail.top, 0.001f)
        assertEquals(90f, tail.bottom, 0.001f)
        assertEquals(0f, head.top, 0.001f)
        assertEquals(30f, head.bottom, 0.001f)
    }

    @Test
    fun `W9-B-7 短列不被满列包络拉高：逐框保留自身顶底`() {
        val columnA = Column(
            cells = listOf(
                cell('甲', 0, 100f, 0f),
                cell('乙', 1, 100f, 30f),
                cell('丙', 2, 100f, 60f),
            ),
            left = 100f,
            top = 0f,
        )
        val columnB = Column(
            cells = listOf(
                cell('丁', 3, 60f, 0f),
                cell('戊', 4, 60f, 30f),
            ),
            left = 60f,
            top = 0f,
        )
        val page = VerticalPage(columns = listOf(columnA, columnB), pageIndex = 0, progress = 0f)
        val stream = InkSelectionSource.of(null, "甲乙丙丁戊")

        val rects = InkSelectionSource.lineRectsOf(page, stream, 0, 5)
        assertEquals(2, rects.size)
        assertEquals(90f, rects[0].bottom, 0.001f)
        assertEquals(60f, rects[1].bottom, 0.001f)
        assertFalse(rects[1].bottom == rects[0].bottom)
    }

    @Test
    fun `W9-B-9 越界钳制：负起点超尾终点等价贴边界，两端页外返空表`() {
        val stream = InkSelectionSource.of(null, "甲乙丙丁戊己庚辛壬")
        val page = threeColumnPage()

        val clamped = InkSelectionSource.lineRectsOf(page, stream, -5, 99)
        val bounded = InkSelectionSource.lineRectsOf(page, stream, 0, 9)
        assertEquals(bounded.size, clamped.size)
        assertEquals(3, bounded.size)
        clamped.forEachIndexed { index, box ->
            assertEquals(bounded[index].left, box.left, 0.001f)
            assertEquals(bounded[index].top, box.top, 0.001f)
            assertEquals(bounded[index].right, box.right, 0.001f)
            assertEquals(bounded[index].bottom, box.bottom, 0.001f)
        }

        assertTrue(InkSelectionSource.lineRectsOf(page, stream, 100, 120).isEmpty())
    }

    @Test
    fun `W9-B-10 反序区间：endExclusive 不大于起点一律空表`() {
        val stream = InkSelectionSource.of(null, "甲乙丙丁戊己庚辛壬")
        val page = threeColumnPage()

        assertTrue(InkSelectionSource.lineRectsOf(page, stream, 5, 3).isEmpty())
        assertTrue(InkSelectionSource.lineRectsOf(page, stream, 0, 0).isEmpty())
        assertTrue(InkSelectionSource.lineRectsOf(page, stream, -1, -1).isEmpty())
    }

    @Test
    fun `W9-B-11 留档：列内上下两簇夹几何空洞，现行口径并成一个贯通框`() {
        // 上簇两字 y=0/30，下簇两字 y=270/300，中间 210px 几何空洞（列内空行预留的极端形态）。
        val page = VerticalPage(
            columns = listOf(
                Column(
                    cells = listOf(
                        cell('甲', 0, 0f, 0f),
                        cell('乙', 1, 0f, 30f),
                        cell('丙', 2, 0f, 270f),
                        cell('丁', 3, 0f, 300f),
                    ),
                    left = 0f,
                    top = 0f,
                ),
            ),
            pageIndex = 0,
            progress = 0f,
        )
        val stream = InkSelectionSource.of(null, "甲乙丙丁")

        val rects = InkSelectionSource.lineRectsOf(page, stream, 0, 4)
        // 现行口径（列内并集）：空洞被底色一并填满，出 1 个贯通框。
        // 若引擎日后出现列内段间空行 / 首行缩进空拍，应改为按几何间隙拆子段出多框；
        // 改法与调用链见 W9-B《结论.md》§2.3（唯一产框点 InkSelectionSource.lineRectsOf）。
        assertEquals(1, rects.size)
        val box = rects.first()
        assertEquals(0f, box.top, 0.001f)
        assertEquals(330f, box.bottom, 0.001f)
    }

    // ==================================================================
    // W8-A：两套下标口径 / 标题长度 / 段落包络 / 摘录（结论 §6 第 1–15 条）
    // ==================================================================

    @Test
    fun `W8-A-1 CRLF：正文字位按下标映射，摘录原样保留回车`() {
        val stream = InkSelectionSource.of("第一章", "A\r\nB")

        assertEquals(3, stream.titleCellCount)
        assertEquals(0, stream.bodyIndexOf(3))
        assertEquals(3, stream.bodyIndexOf(4))
        assertEquals("A\r\nB", stream.excerpt(0, 4))
    }

    @Test
    fun `W8-A-2 段内连续空格：正文下标保留，摘录逐字保留`() {
        val stream = InkSelectionSource.of(null, "甲  乙")

        assertEquals(InkSelectionSource.BodyParagraph(0, 4), stream.paragraphs.first())
        assertEquals("甲  乙", stream.excerpt(0, 4))
        assertEquals(0, stream.bodyIndexOf(0))
        assertEquals(3, stream.bodyIndexOf(1))
    }

    @Test
    fun `W8-A-3 全角空格：不产字位，段落包络收窄到正字`() {
        val stream = InkSelectionSource.of(null, "　甲　")

        assertEquals(InkSelectionSource.BodyParagraph(1, 2), stream.paragraphs.first())
        assertEquals(1, stream.bodyIndexOf(0))
        assertEquals("　甲　", stream.excerpt(0, 3))
    }

    @Test
    fun `W8-A-4 段首缩进空白：不计入段落起点`() {
        val stream = InkSelectionSource.of(null, "  甲乙")

        assertEquals(InkSelectionSource.BodyParagraph(2, 4), stream.paragraphs.first())
        assertEquals(2, stream.bodyIndexOf(0))
        assertEquals(3, stream.bodyIndexOf(1))
    }

    @Test
    fun `W8-A-5 连续空段：整段跳过不产字位`() {
        val stream = InkSelectionSource.of(null, "甲\n\n乙")

        assertEquals(
            listOf(InkSelectionSource.BodyParagraph(0, 1), InkSelectionSource.BodyParagraph(3, 4)),
            stream.paragraphs,
        )
    }

    @Test
    fun `W8-A-6 标题内部空格：不占流下标`() {
        val stream = InkSelectionSource.of("第 一章", "甲乙")

        assertEquals(3, stream.titleCellCount)
        assertTrue(stream.isTitle(0))
        assertTrue(stream.isTitle(1))
        assertTrue(stream.isTitle(2))
        assertFalse(stream.isTitle(3))
        assertEquals(0, stream.bodyIndexOf(3))
        assertEquals(1, stream.bodyIndexOf(4))
    }

    @Test
    fun `W8-A-7 标题首尾空白：trim 后不产字位`() {
        val stream = InkSelectionSource.of(" 标题 ", "甲")

        assertEquals(2, stream.titleCellCount)
        assertEquals(0, stream.bodyIndexOf(2))
    }

    @Test
    fun `W8-A-8 反查换行靶位：落到后续字位，越文末返回 -1`() {
        val stream = InkSelectionSource.of(null, "甲\n乙")

        assertEquals(1, stream.streamOfBody(1))
        assertEquals(-1, stream.streamOfBody(3))
        assertEquals(-1, stream.streamOfBody(-1))
    }

    @Test
    fun `W8-A-9 单字含端换算：不含端区间长度为 1`() {
        val span = InkSelectionPort.fromInclusive(2, 2)

        assertNotNull(span)
        assertEquals(2, span?.start)
        assertEquals(3, span?.endExclusive)
        assertEquals(1, span?.length)
        assertEquals("l", InkSelectionPort.excerpt("hello", InkSelectionPort.BodySpan(2, 3)))
    }

    @Test
    fun `W8-A-11 跨段摘录：保留段间换行，两字位分属不同段落`() {
        val stream = InkSelectionSource.of(null, "甲乙\n丙丁")

        // [start,end) 口径：末选中字「丙」在正文下标 3，开区间末端取 4（原写 5 会把未选中的「丁」圈进来）
        assertEquals("乙\n丙", stream.excerpt(1, 4))
        assertEquals(InkSelectionSource.BodyParagraph(0, 2), stream.paragraphs[0])
        assertEquals(InkSelectionSource.BodyParagraph(3, 5), stream.paragraphs[1])
        assertEquals(1, stream.bodyIndexOf(1))
        assertEquals(3, stream.bodyIndexOf(2))
    }

    @Test
    fun `W8-A-12 NBSP：按 Java 空白口径产字位`() {
        val stream = InkSelectionSource.of(null, "a\u00A0b")

        assertEquals(0, stream.bodyIndexOf(0))
        assertEquals(1, stream.bodyIndexOf(1))
        assertEquals(2, stream.bodyIndexOf(2))
        assertEquals(3, stream.cellCount)
    }

    @Test
    fun `W8-A-13 纯空白正文：无段落无字位，页区间为空`() {
        val stream = InkSelectionSource.of(null, "\n\t　 \r\n")

        assertTrue(stream.paragraphs.isEmpty())
        assertTrue(stream.isEmpty)
        assertTrue(InkSelectionSource.glyphsOf(emptyPage(), stream).isEmpty())
        assertNull(InkSelectionSource.pageBodyRange(emptyPage(), stream))
    }

    @Test
    fun `W8-A-14 尾随换行：不进段落包络，摘录不含尾随换行`() {
        val stream = InkSelectionSource.of(null, "甲乙\n")

        assertEquals(InkSelectionSource.BodyParagraph(0, 2), stream.paragraphs.first())
        assertEquals("甲乙", stream.excerpt(0, 2))
        assertEquals(0, stream.bodyIndexOf(0))
        assertEquals(1, stream.bodyIndexOf(1))
    }
}
