package io.legado.app.core.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InkEraser] 橡皮命中与局部切段纯函数单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：单点整笔擦除、部分命中切两段、中间两次命中切三段、边界点正好在半径上（本件为闭区间含
 * 边界）、半径外邻点未命中、无命中未命中、多笔中命中一笔保序、半径 0 / 负数 / 超上限 / 无穷拒绝、
 * 笔迹点 NaN 拒绝、探针中心 NaN 拒绝、空笔迹拒绝、幂等、闭笔与开笔同分段、首点命中留尾段、
 * 末点命中留头段、多点全命中整笔擦除、两笔同时命中计数 2、保留段保序、原笔 id 与段数回带。
 * 每条用例标注「改坏哪条生产规则会让它红」；断言均为可失败断言，禁 `assertTrue(true)` 式空转。
 *
 * 命中口径：平方距离 ≤ 半径平方为命中（闭区间，边界点算命中）；半径合法区间为
 * (0, [InkEraseConfig.DEFAULT_MAX_RADIUS]]。
 */
class InkEraserTest {

    /** 夹具探针中心：坐标原点；半径默认 5 坐标当量。 */
    private val defaultRadius = 5f

    /** 快捷构造坐标点。 */
    private fun pt(x: Float, y: Float): InkErasePoint = InkErasePoint(x, y)

    /** 快捷构造笔迹。 */
    private fun stroke(id: String, points: List<InkErasePoint>, closed: Boolean = false): InkEraseStroke =
        InkEraseStroke(id = id, points = points, closed = closed)

    /** 快捷构造探针；中心默认原点。 */
    private fun probe(
        cx: Float = 0f,
        cy: Float = 0f,
        radius: Float = defaultRadius,
    ): InkEraseEvent.EraseProbe = InkEraseEvent.EraseProbe(cx = cx, cy = cy, radius = radius)

    /** 单笔裁决快捷入口。 */
    private fun eraseOne(stroke: InkEraseStroke, p: InkEraseEvent.EraseProbe): InkEraseState =
        InkEraser.eraseOne(stroke, p.cx, p.cy, p.radius)

    /** 取整笔擦除态；非该态时断言失败，避免空计数继续往下断。 */
    private fun requireWhole(state: InkEraseState): InkEraseState.WholeErased {
        assertTrue("应为 WholeErased 整笔擦除态，实得 $state", state is InkEraseState.WholeErased)
        return state as InkEraseState.WholeErased
    }

    /** 取局部切段态；非该态时断言失败。 */
    private fun requirePartial(state: InkEraseState): InkEraseState.PartiallyCut {
        assertTrue("应为 PartiallyCut 局部切段态，实得 $state", state is InkEraseState.PartiallyCut)
        return state as InkEraseState.PartiallyCut
    }

    /** 取拒绝态；非该态时断言失败。 */
    private fun requireRejected(state: InkEraseState): InkEraseState.Rejected {
        assertTrue("应为 Rejected 拒绝态，实得 $state", state is InkEraseState.Rejected)
        return state as InkEraseState.Rejected
    }

    /**
     * 单点落进半径内：整笔擦除；单笔口径命中笔数记 1。
     * 改坏「全命中才整笔擦除」（单点被误判切段）会让类型不符而红。
     */
    @Test
    fun singlePointInside_isWholeErased() {
        val state = eraseOne(stroke("s1", listOf(pt(0f, 0f))), probe())
        val whole = requireWhole(state)
        assertEquals(1, whole.hitStrokeCount)
    }

    /**
     * 部分命中：两端未命中、中间命中，切成两个连续保留段，段序与原笔一致。
     * 改坏切段（把未命中点也删掉 / 段序颠倒）会让段数或点列不符而红。
     */
    @Test
    fun partialHit_splitsTwoSegments() {
        val s = stroke("s1", listOf(pt(-10f, 0f), pt(0f, 0f), pt(10f, 0f)))
        val state = eraseOne(s, probe())
        val partial = requirePartial(state)
        assertEquals("s1", partial.originalStrokeId)
        assertEquals(2, partial.segmentCount)
        assertEquals(2, partial.segments.size)
        assertEquals(listOf(pt(-10f, 0f)), partial.segments[0])
        assertEquals(listOf(pt(10f, 0f)), partial.segments[1])
    }

    /**
     * 中间两次命中：未命中—命中—未命中—命中—未命中，切成三段保留段。
     * 改坏「命中点收口当前段」（两段被并成一段）会让段数不足而红。
     */
    @Test
    fun middleHitTwice_splitsThreeSegments() {
        val s = stroke(
            "s1",
            listOf(pt(-10f, 0f), pt(0f, 0f), pt(10f, 0f), pt(0f, 0f), pt(-10f, 0f)),
        )
        val partial = requirePartial(eraseOne(s, probe()))
        assertEquals(3, partial.segmentCount)
        assertEquals(listOf(pt(-10f, 0f)), partial.segments[0])
        assertEquals(listOf(pt(10f, 0f)), partial.segments[1])
        assertEquals(listOf(pt(-10f, 0f)), partial.segments[2])
    }

    /**
     * 边界点正好落在半径上：本件为闭区间，平方距离 = 半径平方判命中；单点笔据此整笔擦除。
     * 改坏边界口径（改成开区间不含边界）会让该点漏判成未命中而红。
     */
    @Test
    fun boundaryPointExactlyOnRadius_isHit_inclusive() {
        val onBoundary = stroke("s1", listOf(pt(5f, 0f)))
        val state = eraseOne(onBoundary, probe())
        assertTrue("边界点应判命中（闭区间），实得 $state", state is InkEraseState.WholeErased)
    }

    /**
     * 半径外邻点：距离略大于半径，判未命中；与上一用例的闭区间口径成对钉住边界两侧。
     * 改坏距离比较（把 > 写成 ≥ 或放宽阈值）会让外邻点误命中而红。
     */
    @Test
    fun pointJustOutsideRadius_isMissed() {
        val outside = stroke("s1", listOf(pt(5.01f, 0f)))
        assertTrue(eraseOne(outside, probe()) is InkEraseState.Missed)
    }

    /**
     * 无任何落点落进半径：未命中态，原笔保留。
     * 改坏命中掩码（全 false 被误当全 true）会让类型不符而红。
     */
    @Test
    fun noHit_isMissed() {
        val s = stroke("s1", listOf(pt(-10f, 0f), pt(10f, 0f)))
        assertTrue(eraseOne(s, probe()) is InkEraseState.Missed)
    }

    /**
     * 多笔中命中一笔：未命中笔在前、整笔擦除笔在后，结论顺序与入参一一对应。
     * 改坏批量保序（按 hash / 按命中重排）会让下标类型错位而红。
     */
    @Test
    fun twoStrokes_oneHitOneMiss_orderPreserved() {
        val strokes = listOf(
            stroke("miss", listOf(pt(-10f, 0f))),
            stroke("hit", listOf(pt(0f, 0f))),
        )
        val states = InkEraser.eraseAll(strokes, probe())
        assertEquals(2, states.size)
        assertTrue(states[0] is InkEraseState.Missed)
        requireWhole(states[1])
    }

    /**
     * 半径为 0：落半径非法拒绝态；零半径不解释成「只擦中心点」。
     * 改坏下界闸（0 被放行）会让类型不符而红。
     */
    @Test
    fun radiusZero_isRejected() {
        val s = stroke("s1", listOf(pt(0f, 0f)))
        val rejected = requireRejected(eraseOne(s, probe(radius = 0f)))
        assertEquals(InkEraseRejectReason.RADIUS_INVALID, rejected.reason)
        assertTrue(rejected.detail.isNotEmpty())
    }

    /**
     * 半径超过上界：落半径非法拒绝态。
     * 改坏上界闸（超上限被放行）会让类型不符而红。
     */
    @Test
    fun radiusOverMax_isRejected() {
        val s = stroke("s1", listOf(pt(0f, 0f)))
        val rejected = requireRejected(
            eraseOne(s, probe(radius = InkEraseConfig.DEFAULT_MAX_RADIUS + 1f)),
        )
        assertEquals(InkEraseRejectReason.RADIUS_INVALID, rejected.reason)
    }

    /**
     * 半径为负：同属半径非法拒绝态。
     */
    @Test
    fun radiusNegative_isRejected() {
        val s = stroke("s1", listOf(pt(0f, 0f)))
        val rejected = requireRejected(eraseOne(s, probe(radius = -3f)))
        assertEquals(InkEraseRejectReason.RADIUS_INVALID, rejected.reason)
    }

    /**
     * 半径为无穷：非有限值落半径非法拒绝态，不参与距离比较。
     */
    @Test
    fun radiusInfinite_isRejected() {
        val s = stroke("s1", listOf(pt(0f, 0f)))
        val rejected = requireRejected(eraseOne(s, probe(radius = Float.POSITIVE_INFINITY)))
        assertEquals(InkEraseRejectReason.RADIUS_INVALID, rejected.reason)
    }

    /**
     * 笔迹点坐标 NaN：落坐标非有限拒绝态，并回带定位说明。
     * 改坏有限性闸（NaN 参与距离比较被静默判未命中）会让类型不符而红。
     */
    @Test
    fun strokePointNaN_isRejected() {
        val s = stroke("s1", listOf(pt(Float.NaN, 0f)))
        val rejected = requireRejected(eraseOne(s, probe()))
        assertEquals(InkEraseRejectReason.NON_FINITE_COORD, rejected.reason)
        assertTrue(rejected.detail.contains("s1"))
    }

    /**
     * 探针中心 NaN：整笔落坐标非有限拒绝态；批量口径下同因由整批拒绝。
     */
    @Test
    fun probeCenterNaN_isRejected() {
        val s = stroke("s1", listOf(pt(0f, 0f)))
        val rejected = requireRejected(eraseOne(s, probe(cx = Float.NaN)))
        assertEquals(InkEraseRejectReason.NON_FINITE_COORD, rejected.reason)
    }

    /**
     * 空笔迹：点序列为空落空笔迹拒绝态，不允许静默擦除或静默保留。
     * 改坏空序列闸（空笔被判未命中）会让类型不符而红。
     */
    @Test
    fun emptyStroke_isRejected() {
        val rejected = requireRejected(eraseOne(stroke("s1", emptyList()), probe()))
        assertEquals(InkEraseRejectReason.EMPTY_STROKE, rejected.reason)
        assertTrue(rejected.detail.contains("s1"))
    }

    /**
     * 同输入重复裁决结果一致：幂等；裁决器不持有可变状态。
     * 改坏确定性（引入遍历序 / 可变成员残留）会让两次结果不等而红。
     */
    @Test
    fun eraseAll_isIdempotent() {
        val strokes = listOf(
            stroke("a", listOf(pt(-10f, 0f), pt(0f, 0f), pt(10f, 0f))),
            stroke("b", listOf(pt(0f, 0f))),
            stroke("c", listOf(pt(20f, 20f))),
        )
        val first = InkEraser.eraseAll(strokes, probe())
        val second = InkEraser.eraseAll(strokes, probe())
        assertEquals(first, second)
    }

    /**
     * 闭笔与开笔同几何：切段结果一致；闭笔标记本件只透传，不改变命中分段。
     * 改坏闭笔分支（按闭合回绕重算首尾）会让两种口径段数不符而红。
     */
    @Test
    fun closedAndOpenStroke_sameSplitting() {
        val points = listOf(pt(-10f, 0f), pt(0f, 0f), pt(10f, 0f))
        val open = requirePartial(eraseOne(stroke("open", points, closed = false), probe()))
        val closed = requirePartial(eraseOne(stroke("closed", points, closed = true), probe()))
        assertEquals(open.segmentCount, closed.segmentCount)
        assertEquals(open.segments, closed.segments)
    }

    /**
     * 闭笔整笔落进半径：整笔擦除；闭笔不影响全命中判定。
     */
    @Test
    fun closedStrokeWholeErased() {
        val s = stroke("c", listOf(pt(0f, 0f), pt(1f, 0f), pt(-1f, 0f)), closed = true)
        assertTrue(eraseOne(s, probe()) is InkEraseState.WholeErased)
    }

    /**
     * 首点命中：命中点在笔首，未命中的尾段整体保留为一段。
     * 改坏头部切段（首点命中把其后未命中点一并删掉）会让段列缺失而红。
     */
    @Test
    fun firstPointHit_retainsTailSegment() {
        val s = stroke("s1", listOf(pt(0f, 0f), pt(-10f, 0f), pt(10f, 0f)))
        val partial = requirePartial(eraseOne(s, probe()))
        assertEquals(1, partial.segmentCount)
        assertEquals(listOf(pt(-10f, 0f), pt(10f, 0f)), partial.segments[0])
    }

    /**
     * 末点命中：命中点在笔尾，未命中的头段整体保留为一段。
     */
    @Test
    fun lastPointHit_retainsHeadSegment() {
        val s = stroke("s1", listOf(pt(-10f, 0f), pt(10f, 0f), pt(0f, 0f)))
        val partial = requirePartial(eraseOne(s, probe()))
        assertEquals(1, partial.segmentCount)
        assertEquals(listOf(pt(-10f, 0f), pt(10f, 0f)), partial.segments[0])
    }

    /**
     * 多点全部落进半径：整笔擦除，不按点切段。
     * 改坏「全命中才整笔擦除」（多点笔被拆段）会让类型不符而红。
     */
    @Test
    fun allPointsHit_isWholeErased() {
        val s = stroke("s1", listOf(pt(0f, 0f), pt(1f, 0f), pt(-1f, 0f), pt(0f, 1f)))
        requireWhole(eraseOne(s, probe()))
    }

    /**
     * 两笔同时整笔命中：批量整笔计数回带 2。
     * 改坏批计数（单笔口径记 1）会让计数不符而红。
     */
    @Test
    fun twoStrokesBothHit_wholeCountIsTwo() {
        val strokes = listOf(
            stroke("a", listOf(pt(0f, 0f))),
            stroke("b", listOf(pt(1f, 1f))),
        )
        val states = InkEraser.eraseAll(strokes, probe())
        assertEquals(2, requireWhole(states[0]).hitStrokeCount)
        assertEquals(2, requireWhole(states[1]).hitStrokeCount)
    }

    /**
     * 保留段保序：段间按原笔先后排列，段内点序不重排。
     * 改坏分段遍历序（反向累加 / hash 序）会让点列顺序不符而红。
     */
    @Test
    fun retainedSegments_keepOriginalOrder() {
        val s = stroke(
            "s1",
            listOf(pt(-10f, 0f), pt(-9f, 0f), pt(0f, 0f), pt(9f, 0f), pt(10f, 0f)),
        )
        val partial = requirePartial(eraseOne(s, probe()))
        assertEquals(2, partial.segmentCount)
        assertEquals(listOf(pt(-10f, 0f), pt(-9f, 0f)), partial.segments[0])
        assertEquals(listOf(pt(9f, 0f), pt(10f, 0f)), partial.segments[1])
    }

    /**
     * 局部切段回带原笔 id 与段数：段数与段列大小一致，供上层配对原笔。
     * 改坏 id 透传（丢 id / 换笔 id）会让断言不符而红。
     */
    @Test
    fun partialCut_reportsOriginalStrokeIdAndCount() {
        val s = stroke("keep-me", listOf(pt(-10f, 0f), pt(0f, 0f), pt(10f, 0f)))
        val partial = requirePartial(eraseOne(s, probe()))
        assertEquals("keep-me", partial.originalStrokeId)
        assertEquals(partial.segments.size, partial.segmentCount)
        assertFalse(partial.segments.isEmpty())
    }
}
