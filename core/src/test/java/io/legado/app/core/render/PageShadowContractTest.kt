package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书页厚度与投影阴影参数契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：进度 0 无投影、中段波峰投影最大、进度 1 收尾回落；上下翻方向只翻横向
 * 偏移符号；页厚增大厚度条变宽；背页可见比例随进度单调；多页叠压超上限封顶；夜间
 * 不透明度取独立上限；进度越界夹取落 Clamped；页厚 0、方向未知、叠压 0 页、模糊
 * 上限非法落 Unsupported；非有限输入落 InsufficientData；同输入两次求解确定。
 */
class PageShadowContractTest {

    private fun resolve(
        progress: Double,
        direction: PageShadowContract.ShadowDirection = PageShadowContract.ShadowDirection.FORWARD,
        pageThicknessDp: Double = 1.0,
        stackedPages: Int = 1,
        nightMode: Boolean = false,
        blurRadiusMaxDp: Double? = null,
    ) = PageShadowContract.Contract.resolve(
        progress,
        direction,
        pageThicknessDp,
        stackedPages,
        nightMode,
        blurRadiusMaxDp,
    )

    private fun requireResolved(outcome: PageShadowContract.ShadowOutcome):
        PageShadowContract.ShadowOutcome.Resolved {
        assertTrue("应求解成功，实得 $outcome",
            outcome is PageShadowContract.ShadowOutcome.Resolved)
        return outcome as PageShadowContract.ShadowOutcome.Resolved
    }

    /** 从 Resolved / Clamped 两态取参数集；触顶分支同样带完整参数，可参与逐项比较。 */
    private fun shadowOf(outcome: PageShadowContract.ShadowOutcome):
        PageShadowContract.PageShadowParams {
        return when (outcome) {
            is PageShadowContract.ShadowOutcome.Resolved -> outcome.shadow
            is PageShadowContract.ShadowOutcome.Clamped -> outcome.shadow
            else -> throw AssertionError("应带参数集，实得 $outcome")
        }
    }

    @Test
    fun `progress zero has no projection`() {
        // 静止原页：弯曲角 / 偏移 / 模糊 / 不透明度全归零，背页不可见，暗角只留基准。
        val resolved = requireResolved(resolve(progress = 0.0))
        val shadow = resolved.shadow
        assertEquals("进度 0 弯曲角为 0", 0.0, shadow.bendAngleDeg, 1e-9)
        assertEquals("进度 0 横向偏移为 0", 0.0, shadow.shadowOffsetXDp, 1e-9)
        assertEquals("进度 0 纵向偏移为 0", 0.0, shadow.shadowOffsetYDp, 1e-9)
        assertEquals("进度 0 模糊半径为 0", 0.0, shadow.blurRadiusDp, 1e-9)
        assertEquals("进度 0 阴影不透明度为 0", 0.0, shadow.shadowOpacity, 1e-9)
        assertEquals("进度 0 背页不可见", 0.0, shadow.backPageVisibleRatio, 1e-9)
        assertEquals("进度 0 暗角为基准强度",
            PageShadowContract.Contract.SPINE_VIGNETTE_BASE,
            shadow.spineVignetteStrength, 1e-9)
    }

    @Test
    fun `progress midpoint reaches projection peak`() {
        // 翻页中段：正弦波峰，弯曲角 / 偏移 / 模糊 / 暗角取峰值，背页半露。
        val resolved = requireResolved(resolve(progress = 0.5))
        val shadow = resolved.shadow
        assertEquals("中段弯曲角峰值",
            PageShadowContract.Contract.MAX_BEND_ANGLE_DEG, shadow.bendAngleDeg, 1e-9)
        assertEquals("中段横向偏移峰值",
            PageShadowContract.Contract.MAX_SHADOW_OFFSET_X_DP, shadow.shadowOffsetXDp, 1e-9)
        assertEquals("中段纵向偏移峰值",
            PageShadowContract.Contract.MAX_SHADOW_OFFSET_Y_DP, shadow.shadowOffsetYDp, 1e-9)
        assertEquals("中段模糊半径基准峰值",
            PageShadowContract.Contract.MAX_BLUR_RADIUS_DP, shadow.blurRadiusDp, 1e-9)
        assertEquals("中段暗角峰值",
            PageShadowContract.Contract.SPINE_VIGNETTE_PEAK, shadow.spineVignetteStrength, 1e-9)
        assertEquals("中段背页半露", 0.5, shadow.backPageVisibleRatio, 1e-9)
        assertTrue("中段阴影不透明度大于静止态", shadow.shadowOpacity > 0.0)
    }

    @Test
    fun `progress one tails off projection while back page fully visible`() {
        // 收尾落页：投影类强度回落到近零，但背页已完全翻出，可见比例为 1。
        val resolved = requireResolved(resolve(progress = 1.0))
        val shadow = resolved.shadow
        assertEquals("收尾弯曲角近零", 0.0, shadow.bendAngleDeg, 1e-9)
        assertEquals("收尾横向偏移近零", 0.0, shadow.shadowOffsetXDp, 1e-9)
        assertEquals("收尾模糊半径近零", 0.0, shadow.blurRadiusDp, 1e-9)
        assertEquals("收尾阴影不透明度近零", 0.0, shadow.shadowOpacity, 1e-9)
        assertEquals("收尾背页全露", 1.0, shadow.backPageVisibleRatio, 1e-9)
    }

    @Test
    fun `forward and backward differ only in offset sign`() {
        // 方向差异：同进度下翻投影朝正侧、上翻朝负侧，幅度逐项相等，其余参数一致。
        val forward = requireResolved(resolve(
            progress = 0.5,
            direction = PageShadowContract.ShadowDirection.FORWARD,
        ))
        val backward = requireResolved(resolve(
            progress = 0.5,
            direction = PageShadowContract.ShadowDirection.BACKWARD,
        ))
        assertTrue("下翻横向偏移为正", forward.shadow.shadowOffsetXDp > 0.0)
        assertTrue("上翻横向偏移为负", backward.shadow.shadowOffsetXDp < 0.0)
        assertEquals("两向偏移幅度相等",
            forward.shadow.shadowOffsetXDp, -backward.shadow.shadowOffsetXDp, 1e-9)
        assertEquals("两向纵向偏移一致",
            forward.shadow.shadowOffsetYDp, backward.shadow.shadowOffsetYDp, 1e-9)
        assertEquals("两向弯曲角一致",
            forward.shadow.bendAngleDeg, backward.shadow.bendAngleDeg, 1e-9)
    }

    @Test
    fun `thicker page yields wider thickness strip`() {
        // 页厚单调：薄页厚度条窄、厚页厚度条宽；两例均未触宽度上界。
        val thin = requireResolved(resolve(progress = 0.5, pageThicknessDp = 0.5))
        val thick = requireResolved(resolve(progress = 0.5, pageThicknessDp = 2.0))
        assertTrue("厚页厚度条宽于薄页",
            thick.shadow.thicknessStripWidthDp > thin.shadow.thicknessStripWidthDp)
        assertEquals("薄页厚度条按比例折算", 1.0, thin.shadow.thicknessStripWidthDp, 1e-9)
        assertTrue("厚度条不超上界",
            thick.shadow.thicknessStripWidthDp <= PageShadowContract.Contract.MAX_STRIP_WIDTH_DP)
    }

    @Test
    fun `back page visible ratio tracks progress monotonically`() {
        // 背页可见比例：0.25 / 0.5 / 0.75 逐段单调抬升，取值等于进度本身。
        val q1 = requireResolved(resolve(progress = 0.25))
        val mid = requireResolved(resolve(progress = 0.5))
        val q3 = requireResolved(resolve(progress = 0.75))
        assertEquals("1/4 进度背页可见 1/4", 0.25, q1.shadow.backPageVisibleRatio, 1e-9)
        assertTrue("背页可见比例单调",
            q1.shadow.backPageVisibleRatio < mid.shadow.backPageVisibleRatio &&
                mid.shadow.backPageVisibleRatio < q3.shadow.backPageVisibleRatio)
    }

    @Test
    fun `stacked projection capped at upper page count`() {
        // 叠压封顶：取中段偏前进度避开不透明度 / 模糊上限，1 页 → 3 页增强可观测；
        // 9 页与 3 页参数逐项相等，超出封顶页数后不再叠加。
        val one = shadowOf(resolve(progress = 0.3, stackedPages = 1))
        val three = shadowOf(resolve(progress = 0.3, stackedPages = 3))
        val manyOutcome = resolve(progress = 0.3, stackedPages = 9)
        assertTrue("超封顶页数应落 Clamped",
            manyOutcome is PageShadowContract.ShadowOutcome.Clamped)
        val many = manyOutcome as PageShadowContract.ShadowOutcome.Clamped
        assertTrue("封顶理由须点明叠压上限", many.reason.contains("叠压"))
        assertTrue("三页投影增强强于单页", three.shadowOpacity > one.shadowOpacity)
        assertEquals("9 页与 3 页封顶参数逐项相等", three, many.shadow)
    }

    @Test
    fun `night mode opacity respects lower ceiling`() {
        // 夜间上限：深底上阴影压得更浅；夜间不透明度不超夜间上限，且低于日间同进度。
        val day = requireResolved(resolve(progress = 0.5, nightMode = false))
        val night = requireResolved(resolve(progress = 0.5, nightMode = true))
        assertTrue("夜间标 degraded（夜间压暗配方）", night.degraded)
        assertTrue("日间不透明度高于夜间",
            day.shadow.shadowOpacity > night.shadow.shadowOpacity)
        assertTrue("夜间不透明度不超夜间上限",
            night.shadow.shadowOpacity <= PageShadowContract.Contract.NIGHT_MAX_OPACITY)
        assertTrue("日间不透明度不超日间上限",
            day.shadow.shadowOpacity <= PageShadowContract.Contract.DAY_MAX_OPACITY)
    }

    @Test
    fun `progress out of range is coerced and clamped`() {
        // 进度越界：有限值夹取到 0 / 1 端点，落 Clamped 并带夹取理由，不就近猜值。
        val over = resolve(progress = 1.4)
        val under = resolve(progress = -0.3)
        assertTrue("进度 1.4 越界应落 Clamped",
            over is PageShadowContract.ShadowOutcome.Clamped)
        assertTrue("进度 -0.3 越界应落 Clamped",
            under is PageShadowContract.ShadowOutcome.Clamped)
        val overClamped = over as PageShadowContract.ShadowOutcome.Clamped
        val underClamped = under as PageShadowContract.ShadowOutcome.Clamped
        assertEquals("上越界夹取到进度 1", 1.0, overClamped.shadow.backPageVisibleRatio, 1e-9)
        assertEquals("下越界夹取到进度 0", 0.0, underClamped.shadow.backPageVisibleRatio, 1e-9)
        assertTrue("理由须点明夹取", overClamped.reason.contains("夹取"))
    }

    @Test
    fun `zero or negative page thickness rejected`() {
        // 页厚 ≤ 0：厚度条与书页体量无定义，落 Unsupported，不截断为最小厚度。
        val zero = resolve(progress = 0.5, pageThicknessDp = 0.0)
        val negative = resolve(progress = 0.5, pageThicknessDp = -0.5)
        assertTrue("页厚 0 应落 Unsupported",
            zero is PageShadowContract.ShadowOutcome.Unsupported)
        assertTrue("负页厚应落 Unsupported",
            negative is PageShadowContract.ShadowOutcome.Unsupported)
        assertTrue("理由须点明页厚",
            (zero as PageShadowContract.ShadowOutcome.Unsupported).reason.contains("页厚"))
    }

    @Test
    fun `unknown direction rejected`() {
        // 方向未知：投影左右符号无依据，落 Unsupported，不默认朝一侧投。
        val outcome = resolve(
            progress = 0.5,
            direction = PageShadowContract.ShadowDirection.UNKNOWN,
        )
        assertTrue("方向未知应落 Unsupported",
            outcome is PageShadowContract.ShadowOutcome.Unsupported)
        val unsupported = outcome as PageShadowContract.ShadowOutcome.Unsupported
        assertTrue("理由须点明方向", unsupported.reason.contains("方向"))
    }

    @Test
    fun `illegal blur radius ceiling rejected`() {
        // 模糊上限为负：渲染管线无对应模糊核，落 Unsupported，不就近取 0。
        val outcome = resolve(progress = 0.5, blurRadiusMaxDp = -2.0)
        assertTrue("负模糊上限应落 Unsupported",
            outcome is PageShadowContract.ShadowOutcome.Unsupported)
        val unsupported = outcome as PageShadowContract.ShadowOutcome.Unsupported
        assertTrue("理由须点明模糊半径", unsupported.reason.contains("模糊"))
    }

    @Test
    fun `zero stacked pages rejected`() {
        // 叠压 0 页：不存在可投影的书页，落 Unsupported，不按单页兜底。
        val outcome = resolve(progress = 0.5, stackedPages = 0)
        assertTrue("叠压 0 页应落 Unsupported",
            outcome is PageShadowContract.ShadowOutcome.Unsupported)
        val unsupported = outcome as PageShadowContract.ShadowOutcome.Unsupported
        assertTrue("理由须点明叠压页数", unsupported.reason.contains("叠压页数"))
    }

    @Test
    fun `non finite inputs yield insufficient data`() {
        // 非有限输入：NaN / ±Infinity 参与角度与投影计算无意义，落 InsufficientData。
        val nanProgress = resolve(progress = Double.NaN)
        val infThickness = resolve(progress = 0.5, pageThicknessDp = Double.POSITIVE_INFINITY)
        val nanBlurCap = resolve(progress = 0.5, blurRadiusMaxDp = Double.NaN)
        assertTrue("进度 NaN 应未定",
            nanProgress is PageShadowContract.ShadowOutcome.InsufficientData)
        assertTrue("页厚 Inf 应未定",
            infThickness is PageShadowContract.ShadowOutcome.InsufficientData)
        assertTrue("模糊上限 NaN 应未定",
            nanBlurCap is PageShadowContract.ShadowOutcome.InsufficientData)
    }

    @Test
    fun `boundary progress zero and one both resolve`() {
        // 端点合法性：0.0 与 1.0 都是合法闭区间端点，必须可求解成功，不被当越界。
        val start = requireResolved(resolve(progress = 0.0))
        val end = requireResolved(resolve(progress = 1.0))
        assertTrue("起点参数集完整", start.shadow.backPageVisibleRatio == 0.0)
        assertTrue("终点参数集完整", end.shadow.backPageVisibleRatio == 1.0)
    }

    @Test
    fun `repeated calls with same input are deterministic`() {
        // 确定性：纯函数同输入两次求解，参数集与降级标记必须逐项相等，不夹带随机 / 时序。
        val first = requireResolved(resolve(
            progress = 0.5,
            direction = PageShadowContract.ShadowDirection.BACKWARD,
            pageThicknessDp = 1.4,
            stackedPages = 2,
            nightMode = true,
        ))
        val second = requireResolved(resolve(
            progress = 0.5,
            direction = PageShadowContract.ShadowDirection.BACKWARD,
            pageThicknessDp = 1.4,
            stackedPages = 2,
            nightMode = true,
        ))
        assertEquals("两次求解参数集相等", first.shadow, second.shadow)
        assertEquals("两次求解 degraded 标记一致", first.degraded, second.degraded)
    }
}
