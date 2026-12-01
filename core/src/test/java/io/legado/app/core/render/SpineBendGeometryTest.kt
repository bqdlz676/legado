package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 书脊压脊形变几何契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：闭合 0° 零弯拉平；半开 90° 成弧有拱起、圆心背向阅读面；平摊 180° 拉平归零、
 * 停止加暗；圆弧半径随开合角（上升段）收窄；脊部内收量随弯加深、厚书压窄更明显；
 * 明暗系数随弯曲因子平方加深且封在 [0,1]；高光偏移随弯出现、闭合归零；多层扇形角间距
 * = 总展开角 /（层数 − 1）且层位对称；开合角越界、书厚 ≤0、页数 1 / 0、脊宽 ≤0、
 * 非有限输入落显式拒绝 / 数据不足分支；同输入两次求解确定。
 */
class SpineBendGeometryTest {

    private fun resolve(
        angle: Double = 90.0,
        thickness: Double = 1.2,
        pageCount: Int = 12,
        spineWidth: Double = 8.0,
        pageWidth: Double = 160.0,
        visibleLayers: Int? = null,
    ) = SpineBendGeometry.resolve(
        SpineBendGeometryContract.SpineBendRequest(
            openingAngleDeg = angle,
            bookThicknessDp = thickness,
            pageCount = pageCount,
            spineWidthDp = spineWidth,
            pageWidthDp = pageWidth,
            visibleLayerCount = visibleLayers,
        ),
    )

    /** 从 Bent 态取成弧结果；非 Bent 直接断言失败，避免解包空指针掩盖真因。 */
    private fun requireBent(outcome: SpineBendGeometryContract.SpineBendOutcome):
        SpineBendGeometryContract.SpineBendOutcome.Bent {
        assertTrue("应成弧，实得 $outcome",
            outcome is SpineBendGeometryContract.SpineBendOutcome.Bent)
        return outcome as SpineBendGeometryContract.SpineBendOutcome.Bent
    }

    /** 从 Flattened 态取拉平几何；非 Flattened 断言失败。 */
    private fun requireFlattened(outcome: SpineBendGeometryContract.SpineBendOutcome):
        SpineBendGeometryContract.SpineBendOutcome.Flattened {
        assertTrue("应拉平，实得 $outcome",
            outcome is SpineBendGeometryContract.SpineBendOutcome.Flattened)
        return outcome as SpineBendGeometryContract.SpineBendOutcome.Flattened
    }

    /** 从 OverBent 态取拒绝理由；非 OverBent 断言失败。 */
    private fun requireOverBent(outcome: SpineBendGeometryContract.SpineBendOutcome):
        SpineBendGeometryContract.SpineBendOutcome.OverBent {
        assertTrue("应拒绝受理，实得 $outcome",
            outcome is SpineBendGeometryContract.SpineBendOutcome.OverBent)
        return outcome as SpineBendGeometryContract.SpineBendOutcome.OverBent
    }

    /** 从 InsufficientData 态取数据不足理由；非该态断言失败。 */
    private fun requireInsufficient(outcome: SpineBendGeometryContract.SpineBendOutcome):
        SpineBendGeometryContract.SpineBendOutcome.InsufficientData {
        assertTrue("应数据不足，实得 $outcome",
            outcome is SpineBendGeometryContract.SpineBendOutcome.InsufficientData)
        return outcome as SpineBendGeometryContract.SpineBendOutcome.InsufficientData
    }

    @Test
    fun `closed zero angle flattens spine with zero bend`() {
        // 闭合叠合：落 Flattened，弧角 / 拱高 / 内收 / 高光偏移 / 扇形间距全部归零。
        val flattened = requireFlattened(resolve(angle = 0.0))
        assertEquals("闭合态弧角为 0", 0.0, flattened.shape.arc.arcAngleDeg, 1e-9)
        assertEquals("闭合态拱高为 0", 0.0, flattened.shape.arc.sagittaDp, 1e-9)
        assertEquals("闭合态左页内收为 0", 0.0, flattened.shape.inset.leftPullDp, 1e-9)
        assertEquals("闭合态高光沿脊轴偏移为 0", 0.0,
            flattened.shape.highlight.offsetYDp, 1e-9)
        assertEquals("闭合态扇形角间距为 0", 0.0,
            flattened.shape.fan.spacingDeg, 1e-9)
        assertTrue("拉平理由须点明闭合叠合", flattened.reason.contains("闭合"))
    }

    @Test
    fun `half open angle forms raised arc behind reading plane`() {
        // 半开 90°：落 Bent，弧角为正、存在拱高，圆心在背向阅读面一侧（z < 0）。
        val bent = requireBent(resolve(angle = 90.0))
        assertTrue("中段弧角为正", bent.shape.arc.arcAngleDeg > 1e-9)
        assertTrue("中段存在拱高", bent.shape.arc.sagittaDp > 1e-9)
        assertTrue("圆心在背向阅读面一侧", bent.shape.arc.center.z < 0.0)
        assertTrue("中段明暗系数为正", bent.shade > 0.0)
    }

    @Test
    fun `fully flat angle returns zero bend and stops darkening`() {
        // 平摊 180°：落 Flattened，脊背拉成直线，弧角 / 拱高归零，理由点明停止加暗。
        val flattened = requireFlattened(resolve(angle = 180.0))
        assertTrue("平摊态几何标记拉平", flattened.shape.straight)
        assertEquals("平摊态弧角为 0", 0.0, flattened.shape.arc.arcAngleDeg, 1e-9)
        assertEquals("平摊态拱高为 0", 0.0, flattened.shape.arc.sagittaDp, 1e-9)
        assertTrue("平摊理由须点明拉平停止加暗", flattened.reason.contains("平摊"))
    }

    @Test
    fun `arc radius narrows as opening angle grows on rising side`() {
        // 半径随开合角收窄：上升段 30° 半径 > 60° 半径，且两者都为正（留脊弧芯）。
        val early = requireBent(resolve(angle = 30.0))
        val late = requireBent(resolve(angle = 60.0))
        assertTrue("半径随开合角收窄（30° > 60°）",
            early.shape.arc.radiusDp > late.shape.arc.radiusDp)
        assertTrue("收窄后半径仍为正", late.shape.arc.radiusDp > 0.0)
    }

    @Test
    fun `spine inset narrows inner page width and scales with book thickness`() {
        // 内收：成弧时左右页内收量为正，内侧版面宽窄于原页宽；厚书压窄量大于薄书。
        val bent = requireBent(resolve(angle = 90.0, thickness = 1.2))
        assertTrue("左页脊侧内收为正", bent.shape.inset.leftPullDp > 1e-9)
        assertTrue("右页脊侧内收为正", bent.shape.inset.rightPullDp > 1e-9)
        assertTrue("内侧版面宽窄于原页宽",
            bent.shape.inset.leftInnerWidthDp < 160.0)
        val thin = requireBent(resolve(angle = 90.0, thickness = 0.6))
        val thick = requireBent(resolve(angle = 90.0, thickness = 2.4))
        assertTrue("厚书内收量大于薄书",
            thick.shape.inset.leftPullDp > thin.shape.inset.leftPullDp)
    }

    @Test
    fun `spine shade deepens with bend and stays within unit interval`() {
        // 明暗：上升段 30° 暗度 < 60° 暗度；全部封在 [0,1]；平摊态不出 Bent 暗度。
        val early = requireBent(resolve(angle = 30.0))
        val late = requireBent(resolve(angle = 60.0))
        assertTrue("明暗随弯加深（30° < 60°）", early.shade < late.shade)
        assertTrue("明暗系数不低于下界", late.shade >= 0.0)
        assertTrue("明暗系数不高于上界",
            late.shade <= SpineBendGeometryContract.Contract.SHADE_MAX)
    }

    @Test
    fun `highlight shifts off midline when bent and resets when closed`() {
        // 高光：成弧时横向 / 沿脊轴偏移为正；闭合拉平时偏移全部贴回中线。
        val bent = requireBent(resolve(angle = 90.0))
        assertTrue("高光横向偏移为正", bent.shape.highlight.offsetXDp > 1e-9)
        assertTrue("高光沿脊轴偏移为正", bent.shape.highlight.offsetYDp > 1e-9)
        val closed = requireFlattened(resolve(angle = 0.0))
        assertEquals("闭合态高光横向偏移为 0", 0.0,
            closed.shape.highlight.offsetXDp, 1e-9)
        assertEquals("闭合态高光沿脊轴偏移为 0", 0.0,
            closed.shape.highlight.offsetYDp, 1e-9)
    }

    @Test
    fun `multi layer fan spacing splits total angle evenly and symmetrically`() {
        // 多层展开：4 层扇形总角 > 0，相邻间距 = 总角 /（4 − 1），首末层对称落中线两侧。
        val bent = requireBent(resolve(angle = 90.0, visibleLayers = 4))
        assertEquals("可见层数为 4", 4, bent.shape.fan.layerCount)
        assertTrue("扇形总展开角为正", bent.shape.fan.fanAngleDeg > 1e-9)
        assertEquals("层间距 = 总角 /（层数 − 1）",
            bent.shape.fan.fanAngleDeg / 3.0,
            bent.shape.fan.spacingDeg, 1e-9)
        assertEquals("层位表长度 = 层数", 4, bent.shape.fan.layerAnglesDeg.size)
        val first = bent.shape.fan.layerAnglesDeg.first()
        val last = bent.shape.fan.layerAnglesDeg.last()
        assertEquals("首末层相对中线对称", -first, last, 1e-9)
    }

    @Test
    fun `flat shape carries straight sentinel radius and zero sagitta`() {
        // 拉平快照：半径取直线哨兵值，拱高为 0，扇形总角为 0，不残留中段弧参数。
        val flattened = requireFlattened(resolve(angle = 180.0))
        assertEquals("拉平态半径取直线哨兵",
            SpineBendGeometryContract.Contract.STRAIGHT_RADIUS_DP,
            flattened.shape.arc.radiusDp, 1e-9)
        assertEquals("拉平态拱高为 0", 0.0, flattened.shape.arc.sagittaDp, 1e-9)
        assertEquals("拉平态扇形总角为 0", 0.0,
            flattened.shape.fan.fanAngleDeg, 1e-9)
    }

    @Test
    fun `opening angle outside range is rejected`() {
        // 角度越界：<0 与 >180 均落 OverBent，不就近夹取到端点。
        val under = resolve(angle = -5.0)
        val over = resolve(angle = 200.0)
        val underRej = requireOverBent(under)
        val overRej = requireOverBent(over)
        assertTrue("理由须点明开合角", underRej.reason.contains("开合角"))
        assertTrue("理由须点明开合角", overRej.reason.contains("开合角"))
    }

    @Test
    fun `zero or negative book thickness rejected`() {
        // 书厚 ≤0：纸叠厚度与内收折算无定义，落 OverBent，不按最薄纸兜底。
        val zero = resolve(thickness = 0.0)
        val negative = resolve(thickness = -1.0)
        requireOverBent(zero)
        requireOverBent(negative)
        assertTrue("理由须点明书厚",
            (zero as SpineBendGeometryContract.SpineBendOutcome.OverBent)
                .reason.contains("书厚"))
    }

    @Test
    fun `single page rejected and zero page count insufficient`() {
        // 页数 1：无左右页对照，落 OverBent；页数 0：无版面可压，落 InsufficientData。
        val one = resolve(pageCount = 1)
        val zero = resolve(pageCount = 0)
        requireOverBent(one)
        requireInsufficient(zero)
        assertTrue("单页拒绝理由须点明页数",
            (one as SpineBendGeometryContract.SpineBendOutcome.OverBent)
                .reason.contains("页数"))
    }

    @Test
    fun `non finite inputs yield insufficient data`() {
        // 非有限输入：NaN / ±Infinity 参与几何计算无意义，落 InsufficientData。
        val nanAngle = resolve(angle = Double.NaN)
        val infThickness = resolve(thickness = Double.POSITIVE_INFINITY)
        val nanSpine = resolve(spineWidth = Double.NaN)
        requireInsufficient(nanAngle)
        requireInsufficient(infThickness)
        requireInsufficient(nanSpine)
    }

    @Test
    fun `zero spine width rejected`() {
        // 脊宽 ≤0：内收量与高光偏移无横向预算，落 OverBent，不按一条线兜底。
        val zero = resolve(spineWidth = 0.0)
        val rejected = requireOverBent(zero)
        assertTrue("理由须点明脊宽", rejected.reason.contains("脊宽"))
    }

    @Test
    fun `repeated calls with same input are deterministic`() {
        // 确定性：纯函数同输入两次求解，几何快照与明暗系数逐项相等，不夹带随机 / 时序。
        val first = requireBent(resolve(
            angle = 72.0,
            thickness = 1.6,
            spineWidth = 9.0,
            visibleLayers = 3,
        ))
        val second = requireBent(resolve(
            angle = 72.0,
            thickness = 1.6,
            spineWidth = 9.0,
            visibleLayers = 3,
        ))
        assertEquals("两次求解几何快照相等", first.shape, second.shape)
        assertEquals("两次求解明暗系数相等", first.shade, second.shade, 1e-12)
    }

    @Test
    fun `visible layer count clamps to page count`() {
        // 层数上限：显式层数超过页数时按页数收口，层位表长度不超过页数。
        val bent = requireBent(resolve(angle = 90.0, pageCount = 3, visibleLayers = 8))
        assertEquals("可见层数钳到页数", 3, bent.shape.fan.layerCount)
        assertEquals("层位表长度 = 钳后层数", 3, bent.shape.fan.layerAnglesDeg.size)
    }

    @Test
    fun `closed and flat both report zero shade contribution`() {
        // 两端拉平：闭合与平摊都不出 Bent 暗度，退化几何内收量与偏移逐项为 0。
        val closed = requireFlattened(resolve(angle = 0.0))
        val flat = requireFlattened(resolve(angle = 180.0))
        assertEquals("闭合内收量为 0", 0.0, closed.shape.inset.leftPullDp, 1e-9)
        assertEquals("平摊内收量为 0", 0.0, flat.shape.inset.rightPullDp, 1e-9)
        assertEquals("闭合高光偏移为 0", 0.0,
            abs(closed.shape.highlight.offsetXDp) + abs(closed.shape.highlight.offsetYDp), 1e-9)
        assertEquals("平摊高光偏移为 0", 0.0,
            abs(flat.shape.highlight.offsetXDp) + abs(flat.shape.highlight.offsetYDp), 1e-9)
    }
}
