package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ScrollMountLayout] 卷轴装裱版式与天头地脚决策单测（纯 JVM，只用 org.junit，
 * 不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：横卷 / 立轴自动选式、天头地脚比例分摊、左右隔水扣减、
 * 版心水平居中、轴杆直径随轴面高、展开度 0 / 1 / 中点 / 越界夹取、留白和超 1 拒绝、
 * 轴面宽高 0 拒绝、隔水负拒绝、行数 0 拒绝、行数超容量 Unsupported、包首拖尾占位、
 * 同规格确定性；每条用例标注「改坏哪条规则会让它红」。
 */
class ScrollMountLayoutTest {

    private fun spec(
        width: Float = 60f,
        height: Float = 40f,
        lines: Int = 10,
        topRatio: Float = 0.15f,
        bottomRatio: Float = 0.10f,
        border: Float = 2f,
        head: Float = 4f,
        tail: Float = 6f,
        expansion: Float = 1f,
        form: MountForm? = null,
    ): ScrollMountSpec = ScrollMountSpec(
        axisWidthCells = width,
        axisHeightCells = height,
        bodyLines = lines,
        topMarginRatio = topRatio,
        bottomMarginRatio = bottomRatio,
        borderWidthCells = border,
        headWrapperCells = head,
        tailCells = tail,
        expansion = expansion,
        requestedForm = form,
    )

    @Test
    fun `横宽轴面自动选横卷并落Mounted`() {
        // 红点：横宽轴面被排成立轴，或合法输入未落 Mounted，本断言红。
        val result = ScrollMountLayout.plan(spec())
        assertTrue(result is ScrollMountLayoutResult.Mounted)
        val mounted = result as ScrollMountLayoutResult.Mounted
        assertEquals(MountForm.HAND_SCROLL, mounted.scroll.form)
        assertEquals(1f, mounted.fraction, 1e-6f)
        assertEquals(1.5f, mounted.scroll.aspectRatio, 1e-6f)
    }

    @Test
    fun `竖宽轴面自动选立轴并落Mounted`() {
        // 红点：竖长轴面被排成横卷，本断言红。
        val result = ScrollMountLayout.plan(spec(width = 40f, height = 60f))
        assertTrue(result is ScrollMountLayoutResult.Mounted)
        val mounted = result as ScrollMountLayoutResult.Mounted
        assertEquals(MountForm.HANGING_SCROLL, mounted.scroll.form)
    }

    @Test
    fun `天头地脚比例按轴面高分摊版心高`() {
        // 红点：天头 / 地脚未按比例折算，或版心高未扣减上下留白，本断言红。
        val result = ScrollMountLayout.plan(spec())
        val scroll = (result as ScrollMountLayoutResult.Mounted).scroll
        assertEquals(40f * 0.15f, scroll.topMarginCells, 1e-6f)
        assertEquals(40f * 0.10f, scroll.bottomMarginCells, 1e-6f)
        assertEquals(40f - 40f * 0.15f - 40f * 0.10f, scroll.bodyRect.heightCells, 1e-6f)
        assertEquals(40f * 0.15f, scroll.bodyRect.yCells, 1e-6f)
    }

    @Test
    fun `左右隔水宽双边扣减版心宽`() {
        // 红点：隔水只扣单边，或版心宽未扣减隔水，本断言红。
        val result = ScrollMountLayout.plan(spec())
        val scroll = (result as ScrollMountLayoutResult.Mounted).scroll
        assertEquals(2f, scroll.borderWidthCells, 1e-6f)
        assertEquals(60f - 2f * 2f, scroll.bodyRect.widthCells, 1e-6f)
    }

    @Test
    fun `正文版心在轴面上水平居中`() {
        // 红点：版心靠左 / 靠右贴隔水边，未取剩余宽度中线，本断言红。
        val result = ScrollMountLayout.plan(spec())
        val scroll = (result as ScrollMountLayoutResult.Mounted).scroll
        val expectX = (60f - scroll.bodyRect.widthCells) / 2f
        assertEquals(expectX, scroll.bodyRect.xCells, 1e-6f)
    }

    @Test
    fun `轴杆直径随轴面高缩放且锚点在端边中点`() {
        // 红点：杆径不随轴面高变化，或锚点偏离端边中点，本断言红。
        val short = ScrollMountLayout.plan(spec(height = 40f)) as ScrollMountLayoutResult.Mounted
        val tall = ScrollMountLayout.plan(spec(height = 80f)) as ScrollMountLayoutResult.Mounted
        val shortRod = short.scroll.rods.first()
        val tallRod = tall.scroll.rods.first()
        assertEquals(40f * ScrollMountLayout.ROD_DIAMETER_RATIO, shortRod.diameterCells, 1e-6f)
        assertEquals(80f * ScrollMountLayout.ROD_DIAMETER_RATIO, tallRod.diameterCells, 1e-6f)
        assertEquals(tallRod.diameterCells, shortRod.diameterCells * 2f, 1e-6f)
        assertEquals(2, short.scroll.rods.size)
        assertEquals(60f, shortRod.anchorX, 1e-6f)
        assertEquals(40f / 2f, shortRod.anchorY, 1e-6f)
    }

    @Test
    fun `展开度0可见卷面长度为0`() {
        // 红点：全卷收起时仍露出卷面，本断言红。
        val result = ScrollMountLayout.plan(spec(expansion = 0f))
        val mounted = result as ScrollMountLayoutResult.Mounted
        assertEquals(0f, mounted.fraction, 1e-6f)
        assertEquals(0f, mounted.scroll.visibleBand.lengthCells, 1e-6f)
        assertEquals(0f, mounted.scroll.visibleBand.endCells, 1e-6f)
        assertEquals(0f, mounted.scroll.visibleBand.startCells, 1e-6f)
    }

    @Test
    fun `展开度1全展可见区间等于卷长`() {
        // 红点：全展时可见区间短于卷长（包首 / 正文 / 拖尾任一段未计入），本断言红。
        val result = ScrollMountLayout.plan(spec(expansion = 1f))
        val scroll = (result as ScrollMountLayoutResult.Mounted).scroll
        val band = scroll.visibleBand
        assertEquals(scroll.totalLengthCells, band.lengthCells, 1e-6f)
        assertEquals(scroll.totalLengthCells, band.endCells, 1e-6f)
        assertEquals(0f, band.startCells, 1e-6f)
    }

    @Test
    fun `展开度中点可见长度为卷长一半`() {
        // 红点：展开度与可见长度不成线性比例，本断言红。
        val result = ScrollMountLayout.plan(spec(expansion = 0.5f))
        val scroll = (result as ScrollMountLayoutResult.Mounted).scroll
        assertEquals(scroll.totalLengthCells / 2f, scroll.visibleBand.lengthCells, 1e-6f)
    }

    @Test
    fun `展开度大于1夹取至全展并落Clamped`() {
        // 红点：越界展开度被静默按 1 处理却仍报 Mounted，或夹取后可见卷面超卷长，本断言红。
        val result = ScrollMountLayout.plan(spec(expansion = 1.5f))
        assertTrue(result is ScrollMountLayoutResult.Clamped)
        val clamped = result as ScrollMountLayoutResult.Clamped
        assertTrue(clamped.reason.isNotBlank())
        assertEquals(clamped.scroll.totalLengthCells, clamped.scroll.visibleBand.lengthCells, 1e-6f)
    }

    @Test
    fun `展开度小于0夹取至收起并落Clamped`() {
        // 红点：负展开度被静默按 0 处理却仍报 Mounted，或夹取后仍露出卷面，本断言红。
        val result = ScrollMountLayout.plan(spec(expansion = -0.3f))
        assertTrue(result is ScrollMountLayoutResult.Clamped)
        val clamped = result as ScrollMountLayoutResult.Clamped
        assertTrue(clamped.reason.isNotBlank())
        assertEquals(0f, clamped.scroll.visibleBand.lengthCells, 1e-6f)
    }

    @Test
    fun `天头地脚比例和超1拒绝装裱`() {
        // 红点：留白和 ≥1 仍出布局（版心高被算成负值），本断言红。
        val result = ScrollMountLayout.plan(spec(topRatio = 0.6f, bottomRatio = 0.5f))
        assertTrue(result is ScrollMountLayoutResult.InsufficientData)
        assertTrue((result as ScrollMountLayoutResult.InsufficientData).reason.isNotBlank())
    }

    @Test
    fun `轴面宽为0拒绝且高为0亦拒绝`() {
        // 红点：0 宽 / 0 高轴面被兜底成小面布局，本断言红。
        val zeroWidth = ScrollMountLayout.plan(spec(width = 0f))
        assertTrue(zeroWidth is ScrollMountLayoutResult.InsufficientData)
        val zeroHeight = ScrollMountLayout.plan(spec(height = 0f))
        assertTrue(zeroHeight is ScrollMountLayoutResult.InsufficientData)
    }

    @Test
    fun `竖屏宽高比未指定式别时自动选立轴`() {
        // 红点：竖屏未请求式别时误归横卷，本断言红。
        val result = ScrollMountLayout.plan(spec(width = 30f, height = 60f, form = null))
        val mounted = result as ScrollMountLayoutResult.Mounted
        assertEquals(MountForm.HANGING_SCROLL, mounted.scroll.form)
    }

    @Test
    fun `隔水宽为负拒绝装裱`() {
        // 红点：负隔水被兜底成 0 隔水，本断言红。
        val result = ScrollMountLayout.plan(spec(border = -1f))
        assertTrue(result is ScrollMountLayoutResult.InsufficientData)
    }

    @Test
    fun `正文行数为0拒绝装裱`() {
        // 红点：0 行正文仍产出空卷布局，本断言红。
        val result = ScrollMountLayout.plan(spec(lines = 0))
        assertTrue(result is ScrollMountLayoutResult.InsufficientData)
    }

    @Test
    fun `行数超版心容量落Unsupported`() {
        // 红点：行数超容量仍出 Mounted，或落数据不足而非不可装裱，本断言红。
        val result = ScrollMountLayout.plan(spec(lines = 100))
        assertTrue(result is ScrollMountLayoutResult.Unsupported)
        assertTrue((result as ScrollMountLayoutResult.Unsupported).reason.isNotBlank())
    }

    @Test
    fun `包首拖尾占位落横卷两端`() {
        // 红点：包首 / 拖尾占位宽度或落点错误（左右颠倒 / 凭空占高），本断言红。
        val result = ScrollMountLayout.plan(spec())
        val scroll = (result as ScrollMountLayoutResult.Mounted).scroll
        assertEquals(60f - 4f, scroll.wrapperRect.xCells, 1e-6f)
        assertEquals(4f, scroll.wrapperRect.widthCells, 1e-6f)
        assertEquals(0f, scroll.tailRect.xCells, 1e-6f)
        assertEquals(6f, scroll.tailRect.widthCells, 1e-6f)
        assertEquals(40f, scroll.wrapperRect.heightCells, 1e-6f)
    }

    @Test
    fun `包首拖尾占位落立轴上下两端`() {
        // 红点：立轴包首 / 拖尾沿左右分列（应沿高分列），本断言红。
        val result = ScrollMountLayout.plan(spec(width = 40f, height = 60f))
        val scroll = (result as ScrollMountLayoutResult.Mounted).scroll
        assertEquals(0f, scroll.wrapperRect.yCells, 1e-6f)
        assertEquals(4f, scroll.wrapperRect.heightCells, 1e-6f)
        assertEquals(60f - 6f, scroll.tailRect.yCells, 1e-6f)
        assertEquals(6f, scroll.tailRect.heightCells, 1e-6f)
        assertEquals(40f, scroll.wrapperRect.widthCells, 1e-6f)
    }

    @Test
    fun `同规格两次决策结果确定性一致`() {
        // 红点：同输入两次产出不同几何（混入随机量 / 浮点顺序漂移），本断言红。
        val first = ScrollMountLayout.plan(spec())
        val second = ScrollMountLayout.plan(spec())
        assertEquals(first, second)
        val a = (first as ScrollMountLayoutResult.Mounted).scroll
        val b = (second as ScrollMountLayoutResult.Mounted).scroll
        assertEquals(a.bodyRect, b.bodyRect)
        assertEquals(a.visibleBand, b.visibleBand)
        assertEquals(a.rods, b.rods)
    }
}
