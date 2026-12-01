package io.legado.app.core.compute

import kotlin.math.minOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PageTrimBleed] 纸张裁切与出血位口径单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 * 覆盖：三层套盒嵌套、版心不出安全线、批注 / 页码不越安全线、装订侧留宽、内外白边差、
 * 对页镜像、装饰溢出出血环、裁切矩形、成品 0 / 出血负 / 安全超限 / 装订越界 / 版心算负
 * 拒绝、出血触顶夹取、非有限值拒绝、确定性；每条注释标注改坏哪条生产规则会让它红。
 */
class PageTrimBleedTest {

    private fun spec(
        finishedW: Float = 100f,
        finishedH: Float = 140f,
        bleed: Float = 6f,
        safety: Float = 8f,
        outer: Float = 10f,
        gutter: Float = 14f,
        top: Float = 12f,
        bottom: Float = 12f,
        side: PageSide = PageSide.SINGLE,
    ) = TrimBleedSpec(
        finishedWidth = finishedW,
        finishedHeight = finishedH,
        bleed = bleed,
        safety = safety,
        outerMargin = outer,
        gutter = gutter,
        topMargin = top,
        bottomMargin = bottom,
        side = side,
    )

    /** 取 Composed / Clamped / Mirrored 三态的套盒；InsufficientData 用例单独断言。 */
    private fun boxesOf(result: TrimBleedResult): TrimBleedBoxes = when (result) {
        is TrimBleedResult.Composed -> result.boxes
        is TrimBleedResult.Clamped -> result.boxes
        is TrimBleedResult.Mirrored -> result.boxes
        is TrimBleedResult.InsufficientData -> error("期望可落套盒结果，实得 InsufficientData：${result.reason}")
    }

    @Test
    fun `三层套盒由外到内依次嵌套`() {
        // 红点：出血框 ⊃ 成品框 ⊃ 安全框 ⊃ 版心 的包含关系被写反，或某层框越出外层。
        val boxes = boxesOf(PageTrimBleed.compose(spec()))
        assertTrue(boxes.trimBox.isWithin(boxes.bleedBox))
        assertTrue(boxes.safeBox.isWithin(boxes.trimBox))
        assertTrue(boxes.bodyBox.isWithin(boxes.safeBox))
        // 套盒尺寸随层数内缩：出血最宽，成品次之，安全再次，版心最窄。
        assertTrue(boxes.bleedBox.width > boxes.trimBox.width)
        assertTrue(boxes.trimBox.width > boxes.safeBox.width)
        assertTrue(boxes.safeBox.width > boxes.bodyBox.width)
    }

    @Test
    fun `版心完整落在安全框内不出安全线`() {
        // 红点：版心左 / 右 / 上 / 下任一边越出安全框，或版心宽高被扣成非正。
        val boxes = boxesOf(PageTrimBleed.compose(spec()))
        assertTrue(boxes.bodyBox.isWithin(boxes.safeBox))
        assertTrue(boxes.bodyBox.width > 0f)
        assertTrue(boxes.bodyBox.height > 0f)
    }

    @Test
    fun `批注框越安全线判定不满足并夹回安全框`() {
        // 红点：批注框压到安全线外仍判满足，或夹取后矩形越出安全框。
        val boxes = boxesOf(PageTrimBleed.compose(spec()))
        // 候选批注框压在安全框右外侧。
        val noteOutside = RectTrim(
            x = boxes.safeBox.right - 2f,
            y = boxes.safeBox.y + 10f,
            width = 12f,
            height = 8f,
        )
        assertFalse(PageTrimBleed.fitsSafeArea(noteOutside, boxes))
        val pulled = PageTrimBleed.constrainToSafe(noteOutside, boxes)
        assertTrue(PageTrimBleed.fitsSafeArea(pulled, boxes))
        assertTrue(pulled.right <= boxes.safeBox.right + PageTrimBleed.SQUEEZE_EPSILON)
    }

    @Test
    fun `页码矩形越地脚安全线判定不满足收回安全框内`() {
        // 红点：页码沉到安全框下沿外仍判满足；夹取后下沿不得超过安全框底边。
        val boxes = boxesOf(PageTrimBleed.compose(spec()))
        val pageNoOutside = RectTrim(
            x = boxes.safeBox.x + 30f,
            y = boxes.safeBox.bottom - 2f,
            width = 10f,
            height = 6f,
        )
        assertFalse(PageTrimBleed.fitsSafeArea(pageNoOutside, boxes))
        val pulled = PageTrimBleed.constrainToSafe(pageNoOutside, boxes)
        assertTrue(PageTrimBleed.fitsSafeArea(pulled, boxes))
        assertTrue(pulled.bottom <= boxes.safeBox.bottom + PageTrimBleed.SQUEEZE_EPSILON)
    }

    @Test
    fun `装订侧白边宽于切口侧留书脊占位`() {
        // 红点：内白边未叠加书脊占位，或装订侧不比切口侧宽。
        val result = PageTrimBleed.compose(spec())
        val gutter = when (result) {
            is TrimBleedResult.Composed -> result.gutter
            else -> error("期望 Composed，实得 $result")
        }
        assertTrue(gutter.innerWhite > gutter.outerWhite)
        assertEquals(10f, gutter.outerWhite, PageTrimBleed.SQUEEZE_EPSILON)
        assertEquals(24f, gutter.innerWhite, PageTrimBleed.SQUEEZE_EPSILON)
    }

    @Test
    fun `内外白边之差等于书脊占位`() {
        // 红点：内白边 - 外白边不等于申请的 gutter，装订占位被吃掉或重复叠加。
        val result = PageTrimBleed.compose(spec(gutter = 16f))
        val gutter = (result as TrimBleedResult.Composed).gutter
        assertEquals(gutter.gutterRequested, gutter.gutterApplied, PageTrimBleed.SQUEEZE_EPSILON)
        assertEquals(
            gutter.gutterApplied,
            gutter.innerWhite - gutter.outerWhite,
            PageTrimBleed.SQUEEZE_EPSILON,
        )
    }

    @Test
    fun `左右对页版心按书脊方位镜像翻转`() {
        // 红点：左右页版心落在同一侧（未镜像），或书脊方位未翻到相邻侧。
        val left = PageTrimBleed.compose(spec(side = PageSide.LEFT)) as TrimBleedResult.Mirrored
        val right = PageTrimBleed.compose(spec(side = PageSide.RIGHT)) as TrimBleedResult.Mirrored
        assertEquals(PageSide.LEFT, left.side)
        assertEquals(PageSide.RIGHT, right.side)
        assertEquals(PageSide.RIGHT, left.gutter.spineSide)
        assertEquals(PageSide.LEFT, right.gutter.spineSide)

        val lb = left.boxes.bodyBox
        val rb = right.boxes.bodyBox
        // 镜像核对：左右页版心宽高一致，左右边关于安全框中轴对称。
        assertEquals(lb.width, rb.width, PageTrimBleed.SQUEEZE_EPSILON)
        assertEquals(lb.height, rb.height, PageTrimBleed.SQUEEZE_EPSILON)
        val safeCenter = (left.boxes.safeBox.x + left.boxes.safeBox.right) / 2f
        assertEquals(safeCenter * 2 - lb.right, rb.x, PageTrimBleed.SQUEEZE_EPSILON)
        assertEquals(safeCenter * 2 - lb.x, rb.right, PageTrimBleed.SQUEEZE_EPSILON)
    }

    @Test
    fun `装饰溢出到出血环归类待裁并给出裁切段`() {
        // 红点：出血环内装饰被误判为成品内不裁，或待裁矩形为空。
        val boxes = boxesOf(PageTrimBleed.compose(spec()))
        // 候选装饰跨在成品框右边外侧的出血环带内。
        val ringDeco = RectTrim(
            x = boxes.trimBox.right - 2f,
            y = boxes.trimBox.y + 20f,
            width = 8f,
            height = 20f,
        )
        val mark = PageTrimBleed.inspectDecoration(ringDeco, boxes)
        assertEquals(OverflowZone.BLEED_RING, mark.zone)
        assertTrue(mark.cutRect != null)
    }

    @Test
    fun `裁切矩形即成品框成品内装饰不裁`() {
        // 红点：裁切矩形不等于成品框；成品框内装饰被误标待裁。
        val boxes = boxesOf(PageTrimBleed.compose(spec()))
        // 裁切矩形即成品框：出血 6 内缩后起点 (6,6)，宽高等于成品 100×140。
        assertEquals(6f, boxes.trimBox.x, PageTrimBleed.SQUEEZE_EPSILON)
        assertEquals(6f, boxes.trimBox.y, PageTrimBleed.SQUEEZE_EPSILON)
        assertEquals(100f, boxes.trimBox.width, PageTrimBleed.SQUEEZE_EPSILON)
        assertEquals(140f, boxes.trimBox.height, PageTrimBleed.SQUEEZE_EPSILON)
        val innerDeco = RectTrim(
            x = boxes.safeBox.x + 5f,
            y = boxes.safeBox.y + 5f,
            width = 12f,
            height = 12f,
        )
        val mark = PageTrimBleed.inspectDecoration(innerDeco, boxes)
        assertEquals(OverflowZone.INSIDE_TRIM, mark.zone)
        assertNull(mark.cutRect)
    }

    @Test
    fun `越出出血框的装饰夹回出血框并标越界`() {
        // 红点：出血框外装饰未被夹回，或仍按出血环归类。
        val boxes = boxesOf(PageTrimBleed.compose(spec()))
        val beyond = RectTrim(
            x = boxes.bleedBox.right + 10f,
            y = boxes.bleedBox.y + 10f,
            width = 20f,
            height = 20f,
        )
        val mark = PageTrimBleed.inspectDecoration(beyond, boxes)
        assertEquals(OverflowZone.BEYOND_BLEED, mark.zone)
        assertTrue(mark.rect.isWithin(boxes.bleedBox))
    }

    @Test
    fun `成品尺寸为零显式拒绝不落套盒`() {
        // 红点：成品宽 ≤ 0 仍算套盒，或抛运行时异常而非 InsufficientData。
        val result = PageTrimBleed.compose(spec(finishedW = 0f))
        assertTrue(result is TrimBleedResult.InsufficientData)
        assertTrue((result as TrimBleedResult.InsufficientData).reason.contains("成品尺寸"))
    }

    @Test
    fun `出血边为负显式拒绝`() {
        // 红点：负出血边被静默按 0 铺开，未走拒绝分支。
        val result = PageTrimBleed.compose(spec(bleed = -1f))
        assertTrue(result is TrimBleedResult.InsufficientData)
        assertTrue((result as TrimBleedResult.InsufficientData).reason.contains("出血边为负"))
    }

    @Test
    fun `安全边超成品半幅显式拒绝`() {
        // 红点：安全边 ≥ 半幅仍算出退化安全框，未走拒绝分支。
        val result = PageTrimBleed.compose(spec(safety = 55f))
        assertTrue(result is TrimBleedResult.InsufficientData)
        assertTrue((result as TrimBleedResult.InsufficientData).reason.contains("安全边超成品"))
    }

    @Test
    fun `装订占位为负按装订宽越界拒绝`() {
        // 红点：负 gutter 被当成 0 并入白边，未标装订宽越界。
        val result = PageTrimBleed.compose(spec(gutter = -4f))
        assertTrue(result is TrimBleedResult.InsufficientData)
        assertTrue((result as TrimBleedResult.InsufficientData).reason.contains("装订宽越界"))
    }

    @Test
    fun `白边吃光安全区版心算负显式拒绝`() {
        // 红点：版心宽被扣成 ≤ 0 仍返回套盒，未走版心算负分支。
        val result = PageTrimBleed.compose(spec(outer = 30f, gutter = 30f))
        assertTrue(result is TrimBleedResult.InsufficientData)
        assertTrue((result as TrimBleedResult.InsufficientData).reason.contains("版心算负"))
    }

    @Test
    fun `出血边超比例上限夹取落 Clamped 并记原因`() {
        // 红点：超上限出血被按申请值铺开，或夹取后未标 Clamped。
        val result = PageTrimBleed.compose(spec(bleed = 30f))
        assertTrue(result is TrimBleedResult.Clamped)
        val clamped = result as TrimBleedResult.Clamped
        assertTrue(clamped.reason.contains("出血边"))
        val cap = minOf(100f, 140f) * PageTrimBleed.MAX_BLEED_RATIO
        assertEquals(cap, clamped.boxes.trimBox.x, PageTrimBleed.SQUEEZE_EPSILON)
    }

    @Test
    fun `输入含非有限值显式拒绝`() {
        // 红点：NaN / Infinity 参与几何计算产生退化框，未走数据不足分支。
        val result = PageTrimBleed.compose(spec(finishedW = Float.NaN))
        assertTrue(result is TrimBleedResult.InsufficientData)
        assertTrue((result as TrimBleedResult.InsufficientData).reason.contains("非有限值"))
    }

    @Test
    fun `同规格两次求解结果确定一致`() {
        // 红点：求解含无序遍历 / 时钟依赖，同规格两次结果几何不一致。
        val first = boxesOf(PageTrimBleed.compose(spec()))
        val second = boxesOf(PageTrimBleed.compose(spec()))
        assertEquals(first.bleedBox, second.bleedBox)
        assertEquals(first.trimBox, second.trimBox)
        assertEquals(first.safeBox, second.safeBox)
        assertEquals(first.bodyBox, second.bodyBox)
    }
}
