package io.legado.app.core.globe

import io.legado.app.core.layers.PlanetLayerId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * [LodMorphContinuityResolver] 连续性裁决单测（纯 JVM，只用 org.junit）。
 * 锁定切片-20:29 / :117 morph 2–3 帧、:110 LOD0≤10、:111 战场≤18、:119 无边界不断裂；
 * 覆盖正常过渡两方向、首尾权重精确 0/1、极区锁锚与跨日界线、取消回落两档、缺瓦两条
 * 降级路径、双套预算不翻倍、进度越界与帧序跳变兜底、同档稳态与确定性。无 `@Ignore`、
 * 无恒真断言、无空断言。
 */
class LodMorphContinuityResolverTest {

    private fun request(
        from: GlobeLodLevel = GlobeLodLevel.LOD1,
        to: GlobeLodLevel = GlobeLodLevel.LOD2,
        progress: Double = 0.5,
        frameIndex: Int = LodMorphContinuityResolver.FRAME_INDEX_UNUSED,
        totalFrames: Int = LodMorphContinuityResolver.MORPH_FRAMES_MAX,
        ratio: Double = 0.8,
        lat: Double = 20.0,
        lng: Double = 30.0,
        targetReady: Boolean = true,
        parentReady: Boolean = true,
        coarse: Int = 4,
        fine: Int = 4,
        budget: Int? = null,
        layers: Set<PlanetLayerId> = emptySet(),
        cancelling: Boolean = false,
    ): MorphRequest = MorphRequest(
        from = from,
        to = to,
        progress = progress,
        frameIndex = frameIndex,
        totalFrames = totalFrames,
        cameraDistanceRatio = ratio,
        sightLat = lat,
        sightLng = lng,
        targetGridReady = targetReady,
        parentGridReady = parentReady,
        coarseGridDrawCalls = coarse,
        fineGridDrawCalls = fine,
        budget = budget,
        visibleLayers = layers,
        cancelling = cancelling,
    )

    private fun resolve(r: MorphRequest): MorphVerdict =
        LodMorphContinuityResolver.resolve(r)

    private fun asSafe(v: MorphVerdict): MorphVerdict.TransitionSafe {
        assertTrue("应 TransitionSafe，实得 $v", v is MorphVerdict.TransitionSafe)
        return v as MorphVerdict.TransitionSafe
    }

    private fun asDeferred(v: MorphVerdict): MorphVerdict.Deferred {
        assertTrue("应 Deferred，实得 $v", v is MorphVerdict.Deferred)
        return v as MorphVerdict.Deferred
    }

    private fun asDegraded(v: MorphVerdict): MorphVerdict.DegradedParent {
        assertTrue("应 DegradedParent，实得 $v", v is MorphVerdict.DegradedParent)
        return v as MorphVerdict.DegradedParent
    }

    private fun asCancelled(v: MorphVerdict): MorphVerdict.CancelledFallback {
        assertTrue("应 CancelledFallback，实得 $v", v is MorphVerdict.CancelledFallback)
        return v as MorphVerdict.CancelledFallback
    }

    private fun asInsufficient(v: MorphVerdict): MorphInsufficientReason {
        assertTrue("应 InsufficientData，实得 $v", v is MorphVerdict.InsufficientData)
        return (v as MorphVerdict.InsufficientData).reason
    }

    private fun asUnacceptable(v: MorphVerdict): String {
        assertTrue("应 Unacceptable，实得 $v", v is MorphVerdict.Unacceptable)
        return (v as MorphVerdict.Unacceptable).reason
    }

    // ─────────────────────────── 正常过渡 ───────────────────────────

    /** 近距方向过渡：目标档就绪、预算内，裁为可推进，未收敛时承载上一档。 */
    @Test
    fun `safe morph toward near tier resolves transition safe`() {
        val v = asSafe(resolve(request(progress = 0.5)))
        assertEquals(GlobeLodLevel.LOD1, v.stableLevel)
        assertTrue(v.morphing)
        assertEquals(TileFallbackPath.TARGET_SERVED, v.fallback)
        assertTrue(v.budget.withinBudget)
        assertTrue(v.budget.fullDuplicate)
    }

    /** 远距方向过渡：档位方向不影响连续性裁决，同样可推进。 */
    @Test
    fun `safe morph toward far tier keeps direction independent`() {
        val v = asSafe(
            resolve(
                request(
                    from = GlobeLodLevel.LOD2,
                    to = GlobeLodLevel.LOD1,
                    progress = 0.4,
                    ratio = 2.0,
                ),
            ),
        )
        assertEquals(GlobeLodLevel.LOD2, v.stableLevel)
        assertTrue(v.morphing)
        assertEquals(PolarSeamStrategy.EQUATORIAL_BELT, v.polar)
    }

    /** 进度收敛到 1：承载档切到目标档，morphing 落 false。 */
    @Test
    fun `settled transition hands stable tier to target`() {
        val v = asSafe(resolve(request(progress = 1.0)))
        assertEquals(GlobeLodLevel.LOD2, v.stableLevel)
        assertFalse(v.morphing)
        assertEquals(BlendCurveStage.SETTLED, v.curveStage)
    }

    // ─────────────────────────── 权重曲线首尾精确 ───────────────────────────

    /** 起点权重代数精确等于 0.0，不靠浮点容差凑。 */
    @Test
    fun `blend weight is exactly zero at progress zero`() {
        assertEquals(0.0, LodMorphContinuityResolver.blendWeight(0.0), 0.0)
    }

    /** 终点权重代数精确等于 1.0，不靠浮点容差凑。 */
    @Test
    fun `blend weight is exactly one at progress one`() {
        assertEquals(1.0, LodMorphContinuityResolver.blendWeight(1.0), 0.0)
    }

    /** 曲线关于进度单调不减；抽样区间内后点不低于前点。 */
    @Test
    fun `blend weight is monotonic across samples`() {
        var prev = 0.0
        for (i in 0..20) {
            val w = LodMorphContinuityResolver.blendWeight(i / 20.0)
            assertTrue("权重应单调不减：$prev > $w", w >= prev - 1e-12)
            prev = w
        }
    }

    /** 两套权重和为一（WEIGHT_EPS 内），不变量可判定。 */
    @Test
    fun `weights sum to one within tolerance`() {
        val v = asSafe(resolve(request(progress = 0.6)))
        assertEquals(1.0, v.fineWeight + v.coarseWeight, TileLodContract.WEIGHT_EPS)
        assertTrue(v.fineWeight in 0.0..1.0)
        assertTrue(v.coarseWeight in 0.0..1.0)
    }

    // ─────────────────────────── 极区 / 跨日界线 ───────────────────────────

    /** 北极极区：|lat| ≥ 85°，走极点锁锚，经度不参与 morph 插值。 */
    @Test
    fun `polar fan locked at north pole latitude`() {
        assertEquals(
            PolarSeamStrategy.POLAR_FAN_LOCKED,
            LodMorphContinuityResolver.polarStrategy(89.5, 20.0),
        )
    }

    /** 南极极区：负纬度同判锁锚，避免两极各自出缝。 */
    @Test
    fun `polar fan locked at south pole latitude`() {
        assertEquals(
            PolarSeamStrategy.POLAR_FAN_LOCKED,
            LodMorphContinuityResolver.polarStrategy(-88.0, -40.0),
        )
    }

    /** 邻近 +180° 经线：走跨日界线短弧，不在 179.9 与 -179.9 之间拉缝。 */
    @Test
    fun `dateline short arc near positive 180`() {
        assertEquals(
            PolarSeamStrategy.CROSS_DATELINE,
            LodMorphContinuityResolver.polarStrategy(10.0, 179.95),
        )
    }

    /** 邻近 -180° 经线：负侧同判短弧回绕。 */
    @Test
    fun `dateline short arc near negative 180`() {
        assertEquals(
            PolarSeamStrategy.CROSS_DATELINE,
            LodMorphContinuityResolver.polarStrategy(-12.0, -179.9),
        )
    }

    /** 赤道常规带：远离两极与日界线，经纬双向线性插值。 */
    @Test
    fun `equatorial belt away from poles and dateline`() {
        assertEquals(
            PolarSeamStrategy.EQUATORIAL_BELT,
            LodMorphContinuityResolver.polarStrategy(20.0, 30.0),
        )
    }

    // ─────────────────────────── 取消回落 ───────────────────────────

    /** 低进度取消：直接落回上一档稳定态，不生成反向 morph。 */
    @Test
    fun `cancel at low progress settles directly on previous tier`() {
        val v = asCancelled(resolve(request(progress = 0.2, cancelling = true)))
        assertEquals(GlobeLodLevel.LOD1, v.settleLevel)
        assertTrue(v.directSettle)
        assertEquals(CancelReason.LOW_PROGRESS_DIRECT_SETTLE, v.reason)
    }

    /** 高进度取消：先收敛再反向落稳，回退量 = 1 − 进度。 */
    @Test
    fun `cancel at high progress marks revert after settle`() {
        val v = asCancelled(resolve(request(progress = 0.8, cancelling = true)))
        assertEquals(GlobeLodLevel.LOD1, v.settleLevel)
        assertFalse(v.directSettle)
        assertEquals(CancelReason.HIGH_PROGRESS_REVERT_AFTER_SETTLE, v.reason)
        assertEquals(0.2, v.revertProgress, 1e-12)
    }

    // ─────────────────────────── 缺瓦降级两条路径 ───────────────────────────

    /** 目标档缺、父级可顶替：走父级顶替路径，精套不入场，预算只计粗套。 */
    @Test
    fun `missing target grid served by parent standin`() {
        val v = asDegraded(
            resolve(request(targetReady = false, parentReady = true, coarse = 4, fine = 0)),
        )
        assertEquals(GlobeLodLevel.LOD1, v.holdLevel)
        assertEquals(TileFallbackPath.PARENT_STANDIN, v.fallback)
        assertEquals(4, v.budget.totalCalls)
        assertFalse(v.budget.fullDuplicate)
    }

    /** 目标与父级都缺：延后一帧保持上一档，不画空精套。 */
    @Test
    fun `missing both target and parent defers holding previous tier`() {
        val v = asDeferred(
            resolve(request(targetReady = false, parentReady = false)),
        )
        assertEquals(DeferReason.TARGET_AND_PARENT_UNREADY, v.reason)
        assertEquals(GlobeLodLevel.LOD1, v.holdLevel)
        assertEquals(TileFallbackPath.HOLD_PREVIOUS_TIER, v.fallback)
    }

    // ─────────────────────────── 预算不翻倍 ───────────────────────────

    /** 双套合计超当前档上限：延后一帧保持上一档，不在本帧硬画双套。 */
    @Test
    fun `double mesh over draw budget defers to previous tier`() {
        val v = asDeferred(
            resolve(request(coarse = 9, fine = 9, budget = 10)),
        )
        assertEquals(DeferReason.BUDGET_DOUBLE_OVERFLOW, v.reason)
        assertEquals(TileFallbackPath.HOLD_PREVIOUS_TIER, v.fallback)
    }

    /** 预算内双套同绘：允许共存，翻倍标记置位，合计仍在上限内。 */
    @Test
    fun `double mesh within budget keeps duplicate marked`() {
        val v = asSafe(resolve(request(coarse = 5, fine = 5, budget = 10)))
        assertTrue(v.budget.withinBudget)
        assertTrue(v.budget.fullDuplicate)
        assertEquals(10, v.budget.totalCalls)
    }

    /** 档位默认预算：LOD0 ≤10、战场近距 ≤18，对齐切片-20:110 / :111。 */
    @Test
    fun `default budget follows slice lod caps`() {
        assertEquals(LodMorphContinuityResolver.BUDGET_LOD0,
            LodMorphContinuityResolver.defaultBudget(GlobeLodLevel.LOD0))
        assertEquals(LodMorphContinuityResolver.BUDGET_LOD1_FALLBACK,
            LodMorphContinuityResolver.defaultBudget(GlobeLodLevel.LOD1))
        assertEquals(LodMorphContinuityResolver.BUDGET_LOD2_BATTLE,
            LodMorphContinuityResolver.defaultBudget(GlobeLodLevel.LOD2))
    }

    /** 帧序号线性换算进度：0 帧起点 0，末帧收敛 1，越界端点钳住。 */
    @Test
    fun `frame progress maps index within total`() {
        assertEquals(0.0, LodMorphContinuityResolver.progressOfFrame(0, 3), 1e-12)
        assertEquals(1.0 / 3.0, LodMorphContinuityResolver.progressOfFrame(1, 3), 1e-12)
        assertEquals(1.0, LodMorphContinuityResolver.progressOfFrame(3, 3), 1e-12)
    }

    // ─────────────────────────── 越界与帧序兜底 ───────────────────────────

    /** 进度 > 1：显式拒入，不静默夹取到端点。 */
    @Test
    fun `progress above one rejected`() {
        assertEquals(
            MorphInsufficientReason.PROGRESS_OUT_OF_RANGE,
            asInsufficient(resolve(request(progress = 1.2))),
        )
    }

    /** 进度 < 0：显式拒入。 */
    @Test
    fun `progress below zero rejected`() {
        assertEquals(
            MorphInsufficientReason.PROGRESS_OUT_OF_RANGE,
            asInsufficient(resolve(request(progress = -0.1))),
        )
    }

    /** 帧序号越出 [0, totalFrames)：帧序跳变兜底拒入。 */
    @Test
    fun `frame index beyond total rejected`() {
        assertEquals(
            MorphInsufficientReason.FRAME_INDEX_INVALID,
            asInsufficient(
                resolve(request(frameIndex = 5, totalFrames = 3)),
            ),
        )
    }

    /** 总帧数不在 2–3：帧口径非法拒入，对齐切片-20:29 / :117。 */
    @Test
    fun `frame count outside two to three rejected`() {
        assertEquals(
            MorphInsufficientReason.FRAME_COUNT_INVALID,
            asInsufficient(resolve(request(totalFrames = 1))),
        )
    }

    /** 距离比非正：取景远近无定义，拒入。 */
    @Test
    fun `non positive ratio rejected`() {
        assertEquals(
            MorphInsufficientReason.RATIO_INVALID,
            asInsufficient(resolve(request(ratio = 0.0))),
        )
    }

    /** 纬度越出 [-90,90]：显式拒入，不在内核里静默钳制。 */
    @Test
    fun `latitude out of range rejected`() {
        assertEquals(
            MorphInsufficientReason.LAT_OUT_OF_RANGE,
            asInsufficient(resolve(request(lat = 95.0))),
        )
    }

    /** draw call 为负：硬口径违反，走不可受理分支。 */
    @Test
    fun `negative draw call rejected unacceptable`() {
        val reason = asUnacceptable(resolve(request(coarse = -1, fine = 4)))
        assertTrue(reason.isNotEmpty())
    }

    // ─────────────────────────── 稳态与确定性 ───────────────────────────

    /** 同档请求：无过渡可裁，落稳定态结论，唯一承载档即当前档。 */
    @Test
    fun `same level resolves stable without morph`() {
        val v = resolve(request(from = GlobeLodLevel.LOD1, to = GlobeLodLevel.LOD1))
        assertTrue(v is MorphVerdict.Stable)
        assertEquals(GlobeLodLevel.LOD1, (v as MorphVerdict.Stable).level)
    }

    /** 同输入两次求值逐位相同：纯函数无随机、无时钟隐式状态。 */
    @Test
    fun `same input yields identical verdict deterministically`() {
        val r = request(progress = 0.55)
        assertEquals(resolve(r), resolve(r))
    }
}
