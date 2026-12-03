package io.legado.app.core.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InkMarqueeResolver] 框选命中纯函数单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：全包含命中、部分相交命中、中心点在内命中、三策略结果差异、框外不命中（合法空命中态）、
 * 边界贴合命中（闭区间）、零宽 / 负高退化框拒绝、空笔画集拒绝、点数为零拒绝、坐标超上限拒绝、
 * 非有限坐标拒绝、选框坐标越界拒绝、超笔画上限拒绝、命中键稳定序、幂等、大样本抽样、确定序、
 * 策略切换重算、中心在外但包围盒仍相交。每条用例标注「改坏哪条生产规则会让它红」；断言均为可失败
 * 断言，禁 `assertTrue(true)` 式空转。
 *
 * 命中口径：包围盒与选框的边 / 中心点落在选框边上算命中（闭区间）；合法坐标区间 [0, 4096]。
 */
class InkMarqueeResolverTest {

    /** 夹具选框：[10,10]–[50,50]，宽高均为 40，非退化。 */
    private val box = InkMarqueeRect(left = 10f, top = 10f, right = 50f, bottom = 50f)

    /** 快捷构造坐标点。 */
    private fun pt(x: Float, y: Float): InkMarqueePoint = InkMarqueePoint(x, y)

    /** 快捷构造笔迹；点序列按入参顺序保留。 */
    private fun stroke(id: String, vararg points: InkMarqueePoint): InkMarqueeStroke =
        InkMarqueeStroke(id = id, points = points.toList())

    /** 快捷构造选框。 */
    private fun rect(left: Float, top: Float, right: Float, bottom: Float): InkMarqueeRect =
        InkMarqueeRect(left, top, right, bottom)

    /** 快捷裁决入口；策略默认部分相交。 */
    private fun resolve(
        strokes: List<InkMarqueeStroke>,
        rect: InkMarqueeRect = box,
        strategy: InkMarqueeStrategy = InkMarqueeStrategy.PARTIAL_INTERSECT,
        config: InkMarqueeConfig = InkMarqueeConfig.Default,
    ): InkMarqueeState = InkMarqueeResolver.resolve(strokes, rect, strategy, config)

    /** 取命中态；非该态时断言失败，避免空计数继续往下断。 */
    private fun requireHit(state: InkMarqueeState): InkMarqueeState.Hit {
        assertTrue("应为 Hit 命中态，实得 $state", state is InkMarqueeState.Hit)
        return state as InkMarqueeState.Hit
    }

    /** 取拒绝态；非该态时断言失败。 */
    private fun requireRejected(state: InkMarqueeState): InkMarqueeState.Rejected {
        assertTrue("应为 Rejected 拒绝态，实得 $state", state is InkMarqueeState.Rejected)
        return state as InkMarqueeState.Rejected
    }

    /**
     * 全包含：整笔包围盒落在选框内部，[InkMarqueeStrategy.FULLY_CONTAINED] 判命中。
     * 改坏包含口径（把 ≥ / ≤ 放宽成交集即中）会让相交笔也混进来而红。
     */
    @Test
    fun fullyContained_strokeInside_isHit() {
        val strokes = listOf(stroke("s1", pt(20f, 20f), pt(30f, 30f)))
        val hit = requireHit(resolve(strokes, strategy = InkMarqueeStrategy.FULLY_CONTAINED))
        assertEquals(listOf("s1"), hit.hitStrokeIds)
        assertEquals(1, hit.hitStrokeCount)
    }

    /**
     * 部分相交：包围盒跨在选框边上，[InkMarqueeStrategy.PARTIAL_INTERSECT] 判命中。
     * 改坏相交判定（要求整笔进框才算中）会让该笔漏判而红。
     */
    @Test
    fun partialIntersect_strokeCrossingBorder_isHit() {
        val strokes = listOf(stroke("s1", pt(40f, 40f), pt(60f, 60f)))
        val hit = requireHit(resolve(strokes, strategy = InkMarqueeStrategy.PARTIAL_INTERSECT))
        assertEquals(listOf("s1"), hit.hitStrokeIds)
    }

    /**
     * 中心点在内：包围盒伸出框外但中心落在框内，[InkMarqueeStrategy.CENTER_INSIDE] 判命中。
     * 改坏中心口径（退回包围盒相交）会让整笔外延被误算而红。
     */
    @Test
    fun centerInside_centerWithin_isHit() {
        val strokes = listOf(stroke("s1", pt(0f, 0f), pt(60f, 60f)))
        val hit = requireHit(resolve(strokes, strategy = InkMarqueeStrategy.CENTER_INSIDE))
        assertEquals(listOf("s1"), hit.hitStrokeIds)
    }

    /**
     * 三策略结果差异：同一支跨框笔，部分相交与中心点在内命中、全包含不命中。
     * 改坏任一策略分支（三档共用一条相交口径）会让计数趋同而红。
     */
    @Test
    fun threeStrategies_differOnCrossingStroke() {
        val strokes = listOf(stroke("s1", pt(0f, 0f), pt(60f, 60f)))
        val partial = requireHit(resolve(strokes, strategy = InkMarqueeStrategy.PARTIAL_INTERSECT))
        val center = requireHit(resolve(strokes, strategy = InkMarqueeStrategy.CENTER_INSIDE))
        val full = requireHit(resolve(strokes, strategy = InkMarqueeStrategy.FULLY_CONTAINED))
        assertEquals(1, partial.hitStrokeCount)
        assertEquals(1, center.hitStrokeCount)
        assertEquals(0, full.hitStrokeCount)
        assertTrue(full.hitStrokeIds.isEmpty())
    }

    /**
     * 框外不命中：笔迹完全在选框外，三策略均为空命中列表；这是合法命中态（计数 0），不是拒绝态。
     * 改坏空命中口径（把零命中降级成拒绝）会让类型不符而红。
     */
    @Test
    fun outsideBox_noHit_isEmptyHitState() {
        val strokes = listOf(stroke("s1", pt(200f, 200f), pt(210f, 210f)))
        InkMarqueeStrategy.values().forEach { strategy ->
            val hit = requireHit(resolve(strokes, strategy = strategy))
            assertEquals(0, hit.hitStrokeCount)
            assertTrue(hit.hitStrokeIds.isEmpty())
        }
    }

    /**
     * 边界贴合命中：包围盒最小边正好压在选框左边 / 上边，闭区间口径下全包含判命中。
     * 改坏边界口径（改成开区间不含边线）会让贴边笔漏判而红。
     */
    @Test
    fun boundaryTouch_isHit_inclusive() {
        val strokes = listOf(stroke("s1", pt(10f, 10f), pt(20f, 20f)))
        val hit = requireHit(resolve(strokes, strategy = InkMarqueeStrategy.FULLY_CONTAINED))
        assertEquals(listOf("s1"), hit.hitStrokeIds)
    }

    /**
     * 零宽选框：宽为 0 无面积，落退化框拒绝态，不静默返回空命中。
     * 改坏退化闸（零宽框被当成竖线选中）会让类型不符而红。
     */
    @Test
    fun degenerateBox_zeroWidth_isRejected() {
        val strokes = listOf(stroke("s1", pt(20f, 20f)))
        val rejected = requireRejected(resolve(strokes, rect(10f, 10f, 10f, 50f)))
        assertEquals(InkMarqueeRejectReason.DEGENERATE_BOX, rejected.reason)
        assertTrue(rejected.detail.isNotEmpty())
    }

    /**
     * 负高选框：角点上下颠倒成负边长，同属退化框拒绝态。
     */
    @Test
    fun degenerateBox_negativeHeight_isRejected() {
        val strokes = listOf(stroke("s1", pt(20f, 20f)))
        val rejected = requireRejected(resolve(strokes, rect(10f, 50f, 50f, 10f)))
        assertEquals(InkMarqueeRejectReason.DEGENERATE_BOX, rejected.reason)
    }

    /**
     * 空笔画集：整批无可判定对象，落空笔画集拒绝态，不允许静默返回空命中列表。
     * 改坏空集闸（空集被当成零命中合法态）会让类型不符而红。
     */
    @Test
    fun emptyStrokes_isRejected() {
        val rejected = requireRejected(resolve(emptyList()))
        assertEquals(InkMarqueeRejectReason.EMPTY_STROKES, rejected.reason)
        assertTrue(rejected.detail.isNotEmpty())
    }

    /**
     * 点数为零：某笔采样点序列为空，落点数为零拒绝态并回带笔 id。
     * 改坏点数闸（空笔被静默跳过）会让类型不符而红。
     */
    @Test
    fun zeroPoints_isRejected() {
        val strokes = listOf(stroke("empty-me"))
        val rejected = requireRejected(resolve(strokes))
        assertEquals(InkMarqueeRejectReason.ZERO_POINTS, rejected.reason)
        assertTrue(rejected.detail.contains("empty-me"))
    }

    /**
     * 坐标超上限：笔迹点横坐标超过坐标上界，落坐标越界拒绝态。
     * 改坏上界闸（超界点被静默夹取）会让类型不符而红。
     */
    @Test
    fun coordOverLimit_isRejected() {
        val strokes = listOf(stroke("s1", pt(InkMarqueeConfig.DEFAULT_MAX_COORDINATE + 1f, 20f)))
        val rejected = requireRejected(resolve(strokes))
        assertEquals(InkMarqueeRejectReason.COORD_OUT_OF_RANGE, rejected.reason)
    }

    /**
     * 非有限坐标：笔迹点为 NaN，落坐标越界拒绝态，不参与几何比较。
     */
    @Test
    fun nonFiniteCoord_isRejected() {
        val strokes = listOf(stroke("s1", pt(Float.NaN, 20f)))
        val rejected = requireRejected(resolve(strokes))
        assertEquals(InkMarqueeRejectReason.COORD_OUT_OF_RANGE, rejected.reason)
    }

    /**
     * 选框坐标越界：选框右边界超过坐标上界，整批落坐标越界拒绝态。
     */
    @Test
    fun rectCoordOutOfRange_isRejected() {
        val strokes = listOf(stroke("s1", pt(20f, 20f)))
        val rejected = requireRejected(resolve(strokes, rect(10f, 10f, 5000f, 50f)))
        assertEquals(InkMarqueeRejectReason.COORD_OUT_OF_RANGE, rejected.reason)
    }

    /**
     * 超笔画上限：批次条数超过配置上限，整批拒绝，不裁掉靠后条目。
     * 改坏批次闸（超限后静默截断）会让类型不符而红。
     */
    @Test
    fun tooManyStrokes_isRejected() {
        val config = InkMarqueeConfig(maxStrokes = 2)
        val strokes = listOf(
            stroke("a", pt(20f, 20f)),
            stroke("b", pt(20f, 20f)),
            stroke("c", pt(20f, 20f)),
        )
        val rejected = requireRejected(resolve(strokes, config = config))
        assertEquals(InkMarqueeRejectReason.TOO_MANY_STROKES, rejected.reason)
    }

    /**
     * 稳定序：命中键列表按笔画键字典序排列，与入参先后无关；不依赖 hash 序。
     * 改坏排序（保留入参序 / 走 hash 序）会让列表顺序不符而红。
     */
    @Test
    fun hitIds_areSortedByKey_stableOrder() {
        val strokes = listOf(
            stroke("b", pt(20f, 20f)),
            stroke("a", pt(20f, 20f)),
            stroke("c", pt(20f, 20f)),
        )
        val hit = requireHit(resolve(strokes))
        assertEquals(listOf("a", "b", "c"), hit.hitStrokeIds)
    }

    /**
     * 幂等：同一入参重复裁决两次，结论完全一致；裁决器不持有可变状态。
     * 改坏确定性（引入遍历序 / 可变成员残留）会让两次结果不等而红。
     */
    @Test
    fun resolve_isIdempotent() {
        val strokes = listOf(
            stroke("a", pt(20f, 20f), pt(30f, 30f)),
            stroke("b", pt(200f, 200f)),
            stroke("c", pt(40f, 40f), pt(60f, 60f)),
        )
        val first = resolve(strokes)
        val second = resolve(strokes)
        assertEquals(first, second)
    }

    /**
     * 大样本抽样：200 笔中 100 笔在框内、100 笔在框外，命中数与命中键集合符合预期。
     * 改坏粗筛（漏判 / 多判）会让计数不符而红。
     */
    @Test
    fun largeSample_halfInside_halfOutside() {
        val strokes = (0 until 200).map { index ->
            if (index % 2 == 0) {
                stroke("s%03d".format(index), pt(20f, 20f), pt(30f, 30f))
            } else {
                stroke("s%03d".format(index), pt(500f, 500f))
            }
        }
        val hit = requireHit(resolve(strokes, rect(10f, 10f, 90f, 90f)))
        val expected = (0 until 200).filter { it % 2 == 0 }.map { "s%03d".format(it) }
        assertEquals(100, hit.hitStrokeCount)
        assertEquals(expected, hit.hitStrokeIds)
    }

    /**
     * 确定序：入参反向排列与自然排列裁决结果一致；输出只由笔画键决定，不由遍历序决定。
     * 改坏确定性（保留入参相对序）会让两种排列结果不等而红。
     */
    @Test
    fun reversedInput_sameDeterministicOrder() {
        val natural = listOf(
            stroke("a", pt(20f, 20f)),
            stroke("b", pt(20f, 20f)),
            stroke("c", pt(20f, 20f)),
        )
        val reversed = natural.reversed()
        assertEquals(requireHit(resolve(natural)).hitStrokeIds, requireHit(resolve(reversed)).hitStrokeIds)
    }

    /**
     * 策略切换重算：同一批笔迹，部分相交命中数 ≥ 全包含命中数；切策略后结论随之改变。
     * 改坏策略分支（切换后仍沿用上一策略缓存）会让两档计数趋同而红。
     */
    @Test
    fun strategySwitch_recomputesResult() {
        val strokes = listOf(
            stroke("inside", pt(20f, 20f), pt(30f, 30f)),
            stroke("crossing", pt(40f, 40f), pt(60f, 60f)),
        )
        val partial = requireHit(resolve(strokes, strategy = InkMarqueeStrategy.PARTIAL_INTERSECT))
        val full = requireHit(resolve(strokes, strategy = InkMarqueeStrategy.FULLY_CONTAINED))
        assertEquals(2, partial.hitStrokeCount)
        assertEquals(1, full.hitStrokeCount)
        assertEquals(listOf("inside"), full.hitStrokeIds)
    }

    /**
     * 中心在外但包围盒仍相交：中心点落在框外、局部探入框内，部分相交命中、中心点在内不命中。
     * 改坏中心判定（把相交笔按中心兜底算中）会让中心档多判而红。
     */
    @Test
    fun centerOutside_butPartialIntersects() {
        val strokes = listOf(stroke("s1", pt(40f, 40f), pt(100f, 100f)))
        val partial = requireHit(resolve(strokes, strategy = InkMarqueeStrategy.PARTIAL_INTERSECT))
        val center = requireHit(resolve(strokes, strategy = InkMarqueeStrategy.CENTER_INSIDE))
        assertEquals(1, partial.hitStrokeCount)
        assertEquals(0, center.hitStrokeCount)
    }
}
