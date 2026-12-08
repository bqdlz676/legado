package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * 翻角卷曲几何契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：进度 0 平展全 z=0；进度 0.5 曲面成形有拱起高度；进度 1 卷到 90°；
 * 卷曲轴严格垂直拖拽方向且为单位向量；半径随进度单调收窄；网格顶点数 = 行列乘积；
 * 背面镜像翻转 u、保持 v；厚度带随页厚变宽并封上界；局部投影落点在卷边背向拖拽侧、
 * 柔度随角抬升；拖拽点越界夹取到页内；行列 0、半径 ≤0、角越 90°、顶点超上限落
 * Unsupported；非有限输入落 InsufficientData；同输入两次求解确定。
 */
class PageCurlGeometryTest {

    private fun resolve(
        progress: Double = 0.5,
        rows: Int = 8,
        cols: Int = 8,
        dragPoint: PageCurlGeometryContract.CurlPoint =
            PageCurlGeometryContract.CurlPoint(160.0, 120.0),
        anchor: PageCurlGeometryContract.CurlPoint =
            PageCurlGeometryContract.CurlPoint(300.0, 0.0),
        pageWidth: Double = 300.0,
        pageHeight: Double = 400.0,
        thickness: Double = 1.0,
        baseRadius: Double = 24.0,
        desiredAngleDeg: Double? = null,
    ) = PageCurlGeometry.resolve(
        PageCurlGeometryContract.CurlRequest(
            pageWidthDp = pageWidth,
            pageHeightDp = pageHeight,
            anchor = anchor,
            dragPoint = dragPoint,
            progress = progress,
            rows = rows,
            cols = cols,
            pageThicknessDp = thickness,
            baseRadiusDp = baseRadius,
            desiredAngleDeg = desiredAngleDeg,
        ),
    )

    /** 从 Curled 态取曲面结果；非 Curled 直接断言失败，避免解包空指针掩盖真因。 */
    private fun requireCurled(outcome: PageCurlGeometryContract.CurlOutcome):
        PageCurlGeometryContract.CurlOutcome.Curled {
        assertTrue("应卷曲成形，实得 $outcome",
            outcome is PageCurlGeometryContract.CurlOutcome.Curled)
        return outcome as PageCurlGeometryContract.CurlOutcome.Curled
    }

    /** 从 Flattened 态取平展网格；非 Flattened 断言失败。 */
    private fun requireFlattened(outcome: PageCurlGeometryContract.CurlOutcome):
        PageCurlGeometryContract.CurlOutcome.Flattened {
        assertTrue("应平展，实得 $outcome",
            outcome is PageCurlGeometryContract.CurlOutcome.Flattened)
        return outcome as PageCurlGeometryContract.CurlOutcome.Flattened
    }

    /** 复算拖拽单位方向，供轴垂直性核对。 */
    private fun dragUnit(
        anchor: PageCurlGeometryContract.CurlPoint,
        drag: PageCurlGeometryContract.CurlPoint,
    ): PageCurlGeometryContract.CurlPoint {
        val vx = drag.x - anchor.x
        val vy = drag.y - anchor.y
        val len = sqrt(vx * vx + vy * vy)
        return PageCurlGeometryContract.CurlPoint(vx / len, vy / len)
    }

    @Test
    fun `progress zero flattens page with zero height mesh`() {
        // 静止原页：落 Flattened，整张网格贴 z=0 平面，卷曲角为 0。
        val flattened = requireFlattened(resolve(progress = 0.0))
        assertTrue("平展网格全部顶点高度为 0",
            flattened.mesh.vertices.all { abs(it.z) < 1e-9 })
        assertEquals("平展态卷曲角为 0", 0.0, flattened.mesh.curlAngleDeg, 1e-9)
        assertTrue("平展理由须点明未起卷", flattened.reason.contains("平"))
    }

    @Test
    fun `progress midpoint forms curled surface with raised height`() {
        // 翻页中段：落 Curled，存在拱起顶点（z > 0），卷曲角为进度 × 90°。
        val curled = requireCurled(resolve(progress = 0.5))
        assertTrue("中段网格存在拱起顶点", curled.mesh.vertices.any { it.z > 1e-9 })
        assertEquals("中段卷曲角 45°", 45.0, curled.mesh.curlAngleDeg, 1e-9)
        assertTrue("中段卷边高度为正", curled.mesh.rolledRadiusDp > 0.0)
    }

    @Test
    fun `progress one completes full ninety degree curl`() {
        // 收尾：落 Curled，卷曲角到峰值 90°，背面镜像映射随网格一并交付。
        val curled = requireCurled(resolve(progress = 1.0))
        assertEquals("收尾卷曲角 90°",
            PageCurlGeometryContract.Contract.MAX_CURL_ANGLE_DEG,
            curled.mesh.curlAngleDeg, 1e-9)
        assertTrue("收尾网格带背面镜像映射", curled.mesh.mirror.backU in 0.0..1.0)
    }

    @Test
    fun `curl axis is perpendicular to drag direction and unit length`() {
        // 轴方向与拖拽方向点积为 0；自身模长为 1，不含缩放分量。
        val anchor = PageCurlGeometryContract.CurlPoint(300.0, 0.0)
        val drag = PageCurlGeometryContract.CurlPoint(160.0, 120.0)
        val curled = requireCurled(resolve(dragPoint = drag, anchor = anchor))
        val dragDir = dragUnit(anchor, drag)
        val axis = curled.axis.direction
        val dot = axis.x * dragDir.x + axis.y * dragDir.y
        assertEquals("轴与拖拽方向垂直（点积为 0）", 0.0, dot, 1e-9)
        val axisLen = sqrt(axis.x * axis.x + axis.y * axis.y)
        assertEquals("轴方向为单位向量", 1.0, axisLen, 1e-9)
    }

    @Test
    fun `radius narrows monotonically as progress advances`() {
        // 半径随进度收窄：低进度半径 > 中进度 > 高进度，且三者都 > 0（留纸卷芯）。
        val early = requireCurled(resolve(progress = 0.25))
        val mid = requireCurled(resolve(progress = 0.5))
        val late = requireCurled(resolve(progress = 0.75))
        assertTrue("半径随进度收窄（早 > 中）",
            early.mesh.rolledRadiusDp > mid.mesh.rolledRadiusDp)
        assertTrue("半径随进度收窄（中 > 晚）",
            mid.mesh.rolledRadiusDp > late.mesh.rolledRadiusDp)
        assertTrue("收窄后半径仍为正", late.mesh.rolledRadiusDp > 0.0)
    }

    @Test
    fun `mesh vertex count equals rows times cols`() {
        // 顶点表规模：行列确定即顶点数确定，不缺角点、不多重复点。
        val curled = requireCurled(resolve(rows = 6, cols = 10))
        assertEquals("网格行数", 6, curled.mesh.rows)
        assertEquals("网格列数", 10, curled.mesh.cols)
        assertEquals("顶点数 = 行 × 列", 60, curled.mesh.vertices.size)
    }

    @Test
    fun `back mirror flips u coordinate while keeping v`() {
        // 背面镜像：法向参数 u 绕轴翻转（backU = 1 - frontU），轴向 v 不变；镜像轴即卷曲轴。
        val curled = requireCurled(resolve(progress = 0.5))
        val mirror = curled.mesh.mirror
        assertEquals("背面 u = 1 - 正面 u",
            1.0 - mirror.frontU, mirror.backU, 1e-9)
        assertEquals("背面 v = 正面 v", mirror.frontV, mirror.backV, 1e-9)
        assertEquals("镜像轴与卷曲轴一致", curled.axis, mirror.mirrorAxis)
    }

    @Test
    fun `thickness band widens with page thickness and respects cap`() {
        // 厚度带：厚页边条宽于薄页；宽度不超上界，法向与拖拽方向同向。
        val thin = requireCurled(resolve(thickness = 0.5))
        val thick = requireCurled(resolve(thickness = 2.0))
        assertTrue("厚页厚度带宽于薄页", thick.band.widthDp > thin.band.widthDp)
        assertTrue("厚度带不超宽度上界",
            thick.band.widthDp <= PageCurlGeometryContract.Contract.MAX_BAND_WIDTH_DP)
        val dragDir = dragUnit(
            PageCurlGeometryContract.CurlPoint(300.0, 0.0),
            PageCurlGeometryContract.CurlPoint(160.0, 120.0),
        )
        assertEquals("厚度带外法向取拖拽方向", dragDir, thick.band.normal)
    }

    @Test
    fun `curl shadow lands behind peeled edge with raised softness`() {
        // 局部投影：落点在卷曲轴背向拖拽方向一个固定距离处；柔度随卷曲角抬升；中段强度为正。
        val curled = requireCurled(resolve(progress = 0.5))
        val dragDir = dragUnit(
            PageCurlGeometryContract.CurlPoint(300.0, 0.0),
            PageCurlGeometryContract.CurlPoint(160.0, 120.0),
        )
        val expectedLanding = PageCurlGeometryContract.CurlPoint(
            x = curled.axis.anchor.x - dragDir.x *
                PageCurlGeometryContract.Contract.SHADOW_DROP_DP,
            y = curled.axis.anchor.y - dragDir.y *
                PageCurlGeometryContract.Contract.SHADOW_DROP_DP,
        )
        assertEquals("投影落点 x", expectedLanding.x, curled.shadow.landing.x, 1e-9)
        assertEquals("投影落点 y", expectedLanding.y, curled.shadow.landing.y, 1e-9)
        assertTrue("柔度高于基准值",
            curled.shadow.softnessDp >
                PageCurlGeometryContract.Contract.BASE_SOFTNESS_DP)
        assertTrue("中段局部投影强度为正", curled.shadow.intensity > 0.0)
    }

    @Test
    fun `drag point outside page is clamped into rect`() {
        // 拖拽点越界：夹取到页面矩形内，轴锚点不越界；note 写明夹取处置。
        val outOfPage = PageCurlGeometryContract.CurlPoint(5000.0, 5000.0)
        val curled = requireCurled(resolve(dragPoint = outOfPage, pageWidth = 300.0,
            pageHeight = 400.0))
        assertTrue("夹取后轴锚点 x 在页宽内", curled.axis.anchor.x in 0.0..300.0)
        assertTrue("夹取后轴锚点 y 在页高内", curled.axis.anchor.y in 0.0..400.0)
        val note = assertNotNull("note 须点明夹取", curled.note)
        assertTrue(note.contains("夹取"))
    }

    @Test
    fun `zero mesh rows or cols rejected`() {
        // 行列 0：铺不出可成面的顶点表，落 Unsupported，不按单行 / 单列兜底。
        val zeroRows = resolve(rows = 0, cols = 8)
        val zeroCols = resolve(rows = 8, cols = 0)
        assertTrue("0 行应落 Unsupported",
            zeroRows is PageCurlGeometryContract.CurlOutcome.Unsupported)
        assertTrue("0 列应落 Unsupported",
            zeroCols is PageCurlGeometryContract.CurlOutcome.Unsupported)
        assertTrue("理由须点明网格行列",
            (zeroRows as PageCurlGeometryContract.CurlOutcome.Unsupported).reason
                .contains("行列"))
    }

    @Test
    fun `zero or negative base radius rejected`() {
        // 基准半径 ≤ 0：圆柱段退化，落 Unsupported，不截断成最小半径。
        val zero = resolve(baseRadius = 0.0)
        val negative = resolve(baseRadius = -3.0)
        assertTrue("半径 0 应落 Unsupported",
            zero is PageCurlGeometryContract.CurlOutcome.Unsupported)
        assertTrue("负半径应落 Unsupported",
            negative is PageCurlGeometryContract.CurlOutcome.Unsupported)
        assertTrue("理由须点明半径",
            (zero as PageCurlGeometryContract.CurlOutcome.Unsupported).reason
                .contains("半径"))
    }

    @Test
    fun `non finite inputs yield insufficient data`() {
        // 非有限输入：NaN / ±Infinity 参与几何计算无意义，落 InsufficientData。
        val nanProgress = resolve(progress = Double.NaN)
        val infWidth = resolve(pageWidth = Double.POSITIVE_INFINITY)
        val nanAngle = resolve(desiredAngleDeg = Double.NaN)
        assertTrue("进度 NaN 应未定",
            nanProgress is PageCurlGeometryContract.CurlOutcome.InsufficientData)
        assertTrue("页宽 Inf 应未定",
            infWidth is PageCurlGeometryContract.CurlOutcome.InsufficientData)
        assertTrue("角度 NaN 应未定",
            nanAngle is PageCurlGeometryContract.CurlOutcome.InsufficientData)
    }

    @Test
    fun `curl angle beyond ninety degrees rejected`() {
        // 角越 90°：圆柱卷模型自相交，落 Unsupported，不就近截到 90°。
        val outcome = resolve(desiredAngleDeg = 120.0)
        assertTrue("角 120° 应落 Unsupported",
            outcome is PageCurlGeometryContract.CurlOutcome.Unsupported)
        assertTrue("理由须点明卷曲角",
            (outcome as PageCurlGeometryContract.CurlOutcome.Unsupported).reason
                .contains("角"))
    }

    @Test
    fun `progress out of range is clamped and noted`() {
        // 进度越界：有限值夹取到 0 / 1 端点，理由 / note 写明夹取，不就近猜值。
        val over = resolve(progress = 1.4)
        val under = resolve(progress = -0.3)
        val overNote = when (over) {
            is PageCurlGeometryContract.CurlOutcome.Curled -> over.note
            is PageCurlGeometryContract.CurlOutcome.Flattened -> over.reason
            else -> null
        }
        val underNote = when (under) {
            is PageCurlGeometryContract.CurlOutcome.Curled -> under.note
            is PageCurlGeometryContract.CurlOutcome.Flattened -> under.reason
            else -> null
        }
        val overNoteGuard = assertNotNull("上越界须落夹取说明", overNote)
        assertTrue(overNoteGuard.contains("夹取"))
        val underNoteGuard = assertNotNull("下越界须落夹取说明", underNote)
        assertTrue(underNoteGuard.contains("夹取"))
    }

    @Test
    fun `oversized vertex grid rejected by cap`() {
        // 顶点超上限：行列乘积超过 MAX_VERTICES 直接拒绝，不静默抽稀。
        val outcome = resolve(rows = 100, cols = 100)
        assertTrue("超上限网格应落 Unsupported",
            outcome is PageCurlGeometryContract.CurlOutcome.Unsupported)
        assertTrue("理由须点明顶点上限",
            (outcome as PageCurlGeometryContract.CurlOutcome.Unsupported).reason
                .contains("上限"))
    }

    @Test
    fun `repeated calls with same input are deterministic`() {
        // 确定性：纯函数同输入两次求解，网格 / 轴 / 厚度带 / 投影逐项相等，不夹带随机 / 时序。
        val first = requireCurled(resolve(
            progress = 0.6,
            thickness = 1.4,
            baseRadius = 20.0,
        ))
        val second = requireCurled(resolve(
            progress = 0.6,
            thickness = 1.4,
            baseRadius = 20.0,
        ))
        assertEquals("两次求解网格相等", first.mesh, second.mesh)
        assertEquals("两次求解卷曲轴相等", first.axis, second.axis)
        assertEquals("两次求解厚度带相等", first.band, second.band)
        assertEquals("两次求解局部投影相等", first.shadow, second.shadow)
    }
}
