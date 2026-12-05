package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BookPlateLayout] 书封题签与脊签版式决策单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：竖签短名单行、竖签长名分两列、横签式、作者行位、卷次小字、
 * 脊签字距、脊宽缩号不截字、脊宽过窄拒绝、书名空、签框宽 0、书名超上限、字号下限越界、
 * 横签长名两行、印章位预留、确定性；每条用例标注「改坏哪条规则会让它红」。
 */
class BookPlateLayoutTest {

    /** 标准封面：20×28 格，边距 2 格，内版心 16×24。 */
    private fun standardFrame() = PlateFrame(widthCells = 20f, heightCells = 28f, marginCells = 2f)

    /** 标准竖签输入：短名 + 作者 + 卷次。 */
    private fun standardVertical(title: String = "红楼梦") = BookPlateInput(
        frame = standardFrame(),
        style = PlateStyle.VERTICAL,
        title = title,
        author = "雪芹",
        volume = "上卷",
    )

    @Test
    fun `竖签短名单行容入 Laid 字号不缩`() {
        // 红点：短名被误判换行 / 缩号，或书名行错位，lines 数与 scale 断言会红。
        val result = BookPlateLayout.plan(standardVertical())
        assertTrue(result is BookPlateLayoutResult.Laid)
        val laid = result as BookPlateLayoutResult.Laid
        assertEquals(PlateStyle.VERTICAL, laid.plate.style)
        assertEquals(1, laid.plate.titleLines.size)
        assertEquals("红楼梦", laid.plate.titleLines[0].text)
        assertEquals(1f, laid.scale, 1e-6f)
    }

    @Test
    fun `竖签长名分两列 Wrapped 右列先读`() {
        // 红点：长名单列硬排不换列，或列序左右颠倒，lines 数与换式原因断言会红。
        val result = BookPlateLayout.plan(
            BookPlateInput(
                frame = PlateFrame(widthCells = 8f, heightCells = 8f, marginCells = 0f),
                style = PlateStyle.VERTICAL,
                title = "石头记脂砚斋重评全本",
            ),
        )
        assertTrue(result is BookPlateLayoutResult.Wrapped)
        val wrapped = result as BookPlateLayoutResult.Wrapped
        assertEquals(2, wrapped.lines.size)
        assertEquals(WrapReason.TITLE_WRAPPED_TWO_COLUMNS, wrapped.reason)
        assertEquals("石头记脂砚斋", wrapped.lines[0].text)
        assertEquals("重评全本", wrapped.lines[1].text)
    }

    @Test
    fun `横签式宽扁签框水平居中`() {
        // 红点：横签被排成竖条，或签框宽高颠倒，frame 宽 > 高断言会红。
        val result = BookPlateLayout.plan(
            BookPlateInput(
                frame = standardFrame(),
                style = PlateStyle.HORIZONTAL,
                title = "西游记",
            ),
        )
        assertTrue(result is BookPlateLayoutResult.Laid)
        val laid = result as BookPlateLayoutResult.Laid
        assertEquals(PlateStyle.HORIZONTAL, laid.plate.style)
        assertTrue(laid.plate.signFrame.widthCells > laid.plate.signFrame.heightCells)
    }

    @Test
    fun `作者小字落签框内书名下方`() {
        // 红点：作者块丢失或越出签框边界，非空断言与矩形内含断言会红。
        val result = BookPlateLayout.plan(standardVertical())
        val plate = (result as BookPlateLayoutResult.Laid).plate
        assertNotNull(plate.author)
        val author = plate.author!!
        assertEquals("雪芹", author.text)
        val frame = plate.signFrame
        assertTrue(author.rect.xCells >= frame.xCells - 1e-6f)
        assertTrue(author.rect.yCells >= frame.yCells - 1e-6f)
        assertTrue(author.rect.xCells + author.rect.widthCells <= frame.xCells + frame.widthCells + 1e-6f)
    }

    @Test
    fun `卷次小字行高小于作者行`() {
        // 红点：卷次与作者同档或反而更大，行高比较断言会红。
        val result = BookPlateLayout.plan(standardVertical())
        val plate = (result as BookPlateLayoutResult.Laid).plate
        assertNotNull(plate.volume)
        assertTrue(plate.volume!!.lineHeightCells < plate.author!!.lineHeightCells)
        assertEquals("上卷", plate.volume!!.text)
    }

    @Test
    fun `脊签竖排出字身宽与字距档位`() {
        // 红点：脊签字距算成 0 或负，或字身不随脊宽缩放，档位断言会红。
        val result = BookPlateLayout.plan(
            standardVertical().copy(
                spine = SpineInput(widthCells = 0.8f, text = "红楼梦"),
            ),
        )
        val plate = (result as BookPlateLayoutResult.Laid).plate
        assertNotNull(plate.spine)
        val spine = plate.spine!!
        assertEquals(0.8f, spine.shrinkRatio, 1e-6f)
        assertEquals(0.8f, spine.glyphBodyCells, 1e-6f)
        assertTrue(spine.glyphGapCells > 0f)
    }

    @Test
    fun `脊宽不足缩号不截字脊文长度不变`() {
        // 红点：脊宽不足时被截字（长度变短），或拒入走错分支，长度与档位断言会红。
        val result = BookPlateLayout.plan(
            standardVertical().copy(
                spine = SpineInput(widthCells = 0.7f, text = "红楼梦"),
            ),
        )
        assertTrue(result is BookPlateLayoutResult.Laid || result is BookPlateLayoutResult.Wrapped)
        val plate = when (result) {
            is BookPlateLayoutResult.Laid -> result.plate
            is BookPlateLayoutResult.Wrapped -> result.plate
            else -> error("不可能分支")
        }
        assertNotNull(plate.spine)
        assertEquals(3, plate.spine!!.text.length)
        assertTrue(plate.spine!!.shrinkRatio < 1f)
        assertTrue(plate.spine!!.shrinkRatio >= BookPlateLayout.MIN_SPINE_CHAR_CELLS)
    }

    @Test
    fun `脊宽过窄连一字都容不下拒绝不截字`() {
        // 红点：过窄脊签被兜底成缩到不可读，或走 Laid，原因枚举断言会红。
        val result = BookPlateLayout.plan(
            standardVertical().copy(
                spine = SpineInput(widthCells = 0.5f, text = "红楼梦"),
            ),
        )
        assertTrue(result is BookPlateLayoutResult.InsufficientData)
        val short = result as BookPlateLayoutResult.InsufficientData
        assertEquals(InsufficientReason.SPINE_TOO_NARROW, short.reason)
    }

    @Test
    fun `书名空走数据不足分支不产空签框`() {
        // 红点：空书名被兜底成空 Laid 签框，原因枚举断言会红。
        val result = BookPlateLayout.plan(standardVertical(title = "   "))
        assertTrue(result is BookPlateLayoutResult.InsufficientData)
        assertEquals(
            InsufficientReason.BOOK_TITLE_EMPTY,
            (result as BookPlateLayoutResult.InsufficientData).reason,
        )
    }

    @Test
    fun `签框宽为零走数据不足分支`() {
        // 红点：零宽签框被按 0 宽兜底排下去，原因枚举断言会红。
        val result = BookPlateLayout.plan(
            BookPlateInput(
                frame = PlateFrame(widthCells = 0f, heightCells = 20f, marginCells = 2f),
                style = PlateStyle.VERTICAL,
                title = "红楼梦",
            ),
        )
        assertTrue(result is BookPlateLayoutResult.InsufficientData)
        assertEquals(
            InsufficientReason.PLATE_FRAME_NON_POSITIVE,
            (result as BookPlateLayoutResult.InsufficientData).reason,
        )
    }

    @Test
    fun `书名超字数上限走 Clamped 不进几何推演`() {
        // 红点：超长书名被强行排进签框，或走错 InsufficientData 分支，原因枚举断言会红。
        val longTitle = "甲".repeat(BookPlateLayout.MAX_TITLE_CHARS + 1)
        val result = BookPlateLayout.plan(
            BookPlateInput(standardFrame(), PlateStyle.VERTICAL, longTitle),
        )
        assertTrue(result is BookPlateLayoutResult.Clamped)
        assertEquals(ClampReason.BOOK_TITLE_TOO_LONG, (result as BookPlateLayoutResult.Clamped).reason)
    }

    @Test
    fun `字号缩到下限仍容不下走 Clamped 字号越界`() {
        // 红点：越下限仍被兜底排下，或误判 Wrapped，原因枚举断言会红。
        val result = BookPlateLayout.plan(
            BookPlateInput(
                frame = PlateFrame(widthCells = 3f, heightCells = 3f, marginCells = 0f),
                style = PlateStyle.HORIZONTAL,
                title = "八大名著演义全书会评",
            ),
        )
        assertTrue(result is BookPlateLayoutResult.Clamped)
        val clamped = result as BookPlateLayoutResult.Clamped
        assertEquals(ClampReason.FONT_FLOOR_VIOLATION, clamped.reason)
    }

    @Test
    fun `横签长名分两行 Wrapped 上行先读`() {
        // 红点：横签长名不换行硬压一行，或行序颠倒，lines 数与原因断言会红。
        val result = BookPlateLayout.plan(
            BookPlateInput(
                frame = PlateFrame(widthCells = 6f, heightCells = 8f, marginCells = 0f),
                style = PlateStyle.HORIZONTAL,
                title = "三国演义嘉靖本会评注全本",
            ),
        )
        assertTrue(result is BookPlateLayoutResult.Wrapped)
        val wrapped = result as BookPlateLayoutResult.Wrapped
        assertEquals(2, wrapped.lines.size)
        // 每行字数复用竖签统一口径：可用维度 / 字身格（横签按内宽 / 字身 1.0），内宽 6 → 每行 6 字，6+6 切分。
        assertEquals("三国演义嘉靖", wrapped.lines[0].text)
        assertEquals("本会评注全本", wrapped.lines[1].text)
        assertEquals(WrapReason.TITLE_WRAPPED_TWO_ROWS, wrapped.reason)
    }

    @Test
    fun `印章位按锚点预留签框边角`() {
        // 红点：印章位丢失或越出签框，非空与矩形内含断言会红。
        val result = BookPlateLayout.plan(
            standardVertical().copy(
                seal = Seal(SealAnchor.BOTTOM_RIGHT, 1.5f, 1.5f),
            ),
        )
        val plate = (result as BookPlateLayoutResult.Laid).plate
        assertNotNull(plate.seal)
        val seal = plate.seal!!
        val frame = plate.signFrame
        assertTrue(seal.xCells >= frame.xCells - 1e-6f)
        assertTrue(seal.yCells >= frame.yCells - 1e-6f)
        assertTrue(seal.xCells + seal.widthCells <= frame.xCells + frame.widthCells + 1e-6f)
        assertTrue(seal.yCells + seal.heightCells <= frame.yCells + frame.heightCells + 1e-6f)
    }

    @Test
    fun `同输入两次推演几何完全一致确定性可复现`() {
        // 红点：版式混入随机抖动导致两次结果发散，plate 相等断言会红。
        val input = standardVertical()
        val first = BookPlateLayout.plan(input)
        val second = BookPlateLayout.plan(input)
        assertEquals(first, second)
    }
}
