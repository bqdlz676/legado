package io.legado.app.core.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InkPageSplitter] 页底切分与跨页续写纯函数单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：无越界不切、尾部越界切两段、中点越界、插值端点两段共享、下一页段续画标记、来源笔 id
 * 透传、尾段过短并入前段、多点越界点数回报、页高非正 / 非有限拒绝、页顶负值拒绝、坐标 NaN
 * 拒绝、空笔迹拒绝、起笔即越界拒绝、幂等、单点笔迹、跨多页越界、批量保序、段点数守恒、
 * 页底闭边界归入下一页、最小段点数配置下调后成段。每条用例标注「改坏哪条生产规则会让它红」；
 * 断言均为可失败断言，禁 `assertTrue(true)` 式空转。
 *
 * 页界口径：默认页高 200、页顶偏移 0，页底 boundaryY=200；越界判定 `y ≥ 200 + 容差`（闭边界，
 * 正好落在页底上的点归入下一页）。
 */
class InkPageSplitterTest {

    /** 默认页界：页高 200、页顶偏移 0，页底 200。 */
    private val defaultBounds = InkPageBounds(pageHeight = 200f, pageTopOffset = 0f)

    /** 快捷构造坐标点。 */
    private fun pt(x: Float, y: Float): InkContinuationPoint = InkContinuationPoint(x, y)

    /** 快捷构造笔迹。 */
    private fun stroke(id: String, points: List<InkContinuationPoint>): InkContinuationStroke =
        InkContinuationStroke(id = id, points = points)

    /** 单笔裁决快捷入口。 */
    private fun splitOne(
        stroke: InkContinuationStroke,
        bounds: InkPageBounds = defaultBounds,
        config: InkContinuationConfig = InkContinuationConfig.Default,
    ): ContinuationState = InkPageSplitter.split(stroke, bounds, config)

    /** 取未越界态；非该态时断言失败，避免空点列继续往下断。 */
    private fun requireOnPage(state: ContinuationState): ContinuationState.OnPage {
        assertTrue("应为 OnPage 未越界态，实得 $state", state is ContinuationState.OnPage)
        return state as ContinuationState.OnPage
    }

    /** 取已切分态；非该态时断言失败。 */
    private fun requireSplit(state: ContinuationState): ContinuationState.Split {
        assertTrue("应为 Split 已切分态，实得 $state", state is ContinuationState.Split)
        return state as ContinuationState.Split
    }

    /** 取拒绝态；非该态时断言失败。 */
    private fun requireRejected(state: ContinuationState): ContinuationState.Rejected {
        assertTrue("应为 Rejected 拒绝态，实得 $state", state is ContinuationState.Rejected)
        return state as ContinuationState.Rejected
    }

    /** 取已越界拒绝态；非该态时断言失败。 */
    private fun requireOverflow(state: ContinuationState): ContinuationState.OverflowRejected {
        assertTrue("应为 OverflowRejected 已越界拒绝态，实得 $state", state is ContinuationState.OverflowRejected)
        return state as ContinuationState.OverflowRejected
    }

    /**
     * 全部落点都在页内：未越界，原笔点列原样保留，不做切分。
     * 改坏越界掩码（页内点被误判越界切段）会让类型不符而红。
     */
    @Test
    fun noOverflow_remainsOnPage() {
        val s = stroke("s1", listOf(pt(0f, 0f), pt(50f, 100f), pt(100f, 150f)))
        val onPage = requireOnPage(splitOne(s))
        assertEquals("s1", onPage.strokeId)
        assertEquals(s.points, onPage.points)
    }

    /**
     * 尾部越界：前两点在页内、末点越过页底，切成本页段与下一页段两段。
     * 改坏切段（越界点被丢进本页段 / 整笔误判未越界）会让类型或段列不符而红。
     */
    @Test
    fun tailOverflow_splitsIntoTwoSegments() {
        // 两个原始越界点才达默认最小段点数；本页段 = 页内前缀 + 共享插值端点，下一页段 = 共享端点 + 越界后缀。
        val s = stroke("s1", listOf(pt(0f, 0f), pt(50f, 150f), pt(100f, 250f), pt(150f, 300f)))
        val split = requireSplit(splitOne(s))
        assertEquals(3, split.currentPageCount)
        assertEquals(3, split.nextPageCount)
        assertEquals(200f, split.currentPagePoints.last().y, 1e-6f)
        assertEquals(pt(150f, 300f), split.nextPagePoints.last())
    }

    /**
     * 中点越界： crossing 发生在点列中段，切点两侧各保留页内前缀与越界后缀。
     * 改坏首越界定位（取错相邻点插值）会让切点坐标或段列不符而红。
     */
    @Test
    fun middleCrossing_splitsAroundMiddle() {
        val s = stroke(
            "s1",
            listOf(pt(0f, 50f), pt(50f, 150f), pt(100f, 250f), pt(150f, 280f)),
        )
        val split = requireSplit(splitOne(s))
        assertEquals(3, split.currentPageCount)
        assertEquals(3, split.nextPageCount)
        assertEquals(pt(0f, 50f), split.currentPagePoints.first())
        assertEquals(pt(150f, 280f), split.nextPagePoints.last())
    }

    /**
     * 插值端点存在：两段共享同一切点，本页段末点即下一页段首点，y 落在页底 200。
     * 改坏插值（两段端点不一致 / 切点 y 漂移）会让相等断言或边界值不符而红。
     */
    @Test
    fun cutEndpoint_sharedByBothSegments() {
        val s = stroke("s1", listOf(pt(0f, 0f), pt(50f, 150f), pt(100f, 250f), pt(150f, 300f)))
        val split = requireSplit(splitOne(s))
        assertEquals(split.currentPagePoints.last(), split.nextPagePoints.first())
        assertEquals(200f, split.currentPagePoints.last().y, 1e-6f)
        // 线性插值：t=(200-150)/(250-150)=0.5，x=50+0.5×50=75。
        assertEquals(75f, split.currentPagePoints.last().x, 1e-6f)
    }

    /**
     * 下一页段续画标记：跨页段恒带 `continuation = true`，供新页配对原笔续画。
     * 改坏续画标记（切分段被标成 false）会让标记断言不符而红。
     */
    @Test
    fun nextSegment_carriesContinuationMark() {
        val s = stroke("s1", listOf(pt(0f, 0f), pt(50f, 150f), pt(100f, 250f), pt(150f, 300f)))
        val split = requireSplit(splitOne(s))
        assertTrue(split.continuation)
    }

    /**
     * 来源笔 id 透传：切分结论原样回带原笔 id，不丢 id、不换笔 id。
     * 改坏 id 透传（段列重配时丢 id）会让断言不符而红。
     */
    @Test
    fun split_preservesSourceStrokeId() {
        val s = stroke("keep-me", listOf(pt(0f, 0f), pt(50f, 150f), pt(100f, 250f), pt(150f, 300f)))
        val split = requireSplit(splitOne(s))
        assertEquals("keep-me", split.originalStrokeId)
    }

    /**
     * 尾段过短并入前段：仅一个越界点、不足最小段点数 2 时不单独成段，整笔保留在本页。
     * 改坏短段并入（单点尾段被硬切成段）会让类型不符而红。
     */
    @Test
    fun shortTail_mergedIntoPreviousSegment() {
        val s = stroke("s1", listOf(pt(0f, 0f), pt(50f, 150f), pt(100f, 250f)))
        val onPage = requireOnPage(splitOne(s))
        assertEquals(s.points, onPage.points)
    }

    /**
     * 多点越界点数回报：越过页底的原始点数（不含插值端点）按实回报为 3。
     * 改坏越界计数（把插值端点算进 / 漏算越界点）会让计数不符而红。
     */
    @Test
    fun multiPointOverflow_reportsOverflowCount() {
        val s = stroke(
            "s1",
            listOf(pt(0f, 0f), pt(50f, 150f), pt(100f, 250f), pt(150f, 300f), pt(200f, 350f)),
        )
        val split = requireSplit(splitOne(s))
        assertEquals(3, split.overflowCount)
    }

    /**
     * 页高为 0：落页高非法拒绝态；零页高不解释成「页底在页顶」。
     * 改坏页高下界闸（0 被放行）会让类型不符而红。
     */
    @Test
    fun nonPositiveHeight_isRejected() {
        val s = stroke("s1", listOf(pt(0f, 0f)))
        val rejected = requireRejected(
            splitOne(s, bounds = InkPageBounds(pageHeight = 0f, pageTopOffset = 0f)),
        )
        assertEquals(ContinuationRejectReason.PAGE_HEIGHT_INVALID, rejected.reason)
        assertTrue(rejected.detail.isNotEmpty())
    }

    /**
     * 页高为负：同属页高非法拒绝态。
     */
    @Test
    fun negativeHeight_isRejected() {
        val s = stroke("s1", listOf(pt(0f, 0f)))
        val rejected = requireRejected(
            splitOne(s, bounds = InkPageBounds(pageHeight = -4f, pageTopOffset = 0f)),
        )
        assertEquals(ContinuationRejectReason.PAGE_HEIGHT_INVALID, rejected.reason)
    }

    /**
     * 页顶偏移为负：落页顶非法拒绝态，页界起点不允许向上越出画布原点。
     * 改坏页顶闸（负值被静默夹成 0）会让类型不符而红。
     */
    @Test
    fun negativeTopOffset_isRejected() {
        val s = stroke("s1", listOf(pt(0f, 0f)))
        val rejected = requireRejected(
            splitOne(s, bounds = InkPageBounds(pageHeight = 200f, pageTopOffset = -1f)),
        )
        assertEquals(ContinuationRejectReason.PAGE_TOP_INVALID, rejected.reason)
        assertTrue(rejected.detail.contains("-1"))
    }

    /**
     * 笔迹坐标 NaN：落坐标非有限拒绝态，并回带定位说明。
     * 改坏有限性闸（NaN 参与页界比较被静默判未越界）会让类型不符而红。
     */
    @Test
    fun nonFiniteCoordinate_isRejected() {
        val s = stroke("s1", listOf(pt(Float.NaN, 0f)))
        val rejected = requireRejected(splitOne(s))
        assertEquals(ContinuationRejectReason.NON_FINITE_COORD, rejected.reason)
        assertTrue(rejected.detail.contains("s1"))
    }

    /**
     * 同输入重复裁决结果一致：幂等；裁决器不持有可变状态。
     * 改坏确定性（引入遍历序 / 可变成员残留）会让两次结果不等而红。
     */
    @Test
    fun split_isIdempotent() {
        val s = stroke("s1", listOf(pt(0f, 0f), pt(50f, 150f), pt(100f, 250f), pt(150f, 300f)))
        val first = splitOne(s)
        val second = splitOne(s)
        assertEquals(first, second)
    }

    /**
     * 单点笔迹且在页内：未越界，单点整笔保留。
     * 改坏单点准入（单点被误判空序列 / 切段）会让类型不符而红。
     */
    @Test
    fun singlePointInside_remainsOnPage() {
        val s = stroke("s1", listOf(pt(30f, 60f)))
        val onPage = requireOnPage(splitOne(s))
        assertEquals(1, onPage.points.size)
        assertEquals(pt(30f, 60f), onPage.points.first())
    }

    /**
     * 跨多页越界：页内前缀之后多个点深越页底，全部进下一页段；本件只切本页页底一道，
     * 更深页的续排由后续页接线再判。
     * 改坏深点归集（深越界点被截留在本页段）会让下一段列不符而红。
     */
    @Test
    fun crossesDeepBeyondBoundary_nextSegmentCarriesDeepPoints() {
        val s = stroke(
            "s1",
            listOf(pt(0f, 0f), pt(50f, 100f), pt(100f, 250f), pt(150f, 350f), pt(200f, 450f)),
        )
        val split = requireSplit(splitOne(s))
        assertEquals(4, split.nextPageCount)
        assertEquals(pt(200f, 450f), split.nextPagePoints.last())
        // 本页段除末位插值端点外，不留任何页内原始点越界。
        assertFalse(split.currentPagePoints.dropLast(1).any { it.y >= 200f })
    }

    /**
     * 批量保序：两条笔迹结论顺序与入参一一对应，不按越界程度 / hash 重排。
     * 改坏批量遍历序（按段列大小重排）会让下标类型错位而红。
     */
    @Test
    fun splitAll_preservesInputOrder() {
        val strokes = listOf(
            stroke("inside", listOf(pt(0f, 0f), pt(10f, 80f))),
            stroke(
                "overflow",
                listOf(pt(0f, 0f), pt(50f, 150f), pt(100f, 250f), pt(150f, 300f)),
            ),
        )
        val states = InkPageSplitter.splitAll(strokes, defaultBounds)
        assertEquals(2, states.size)
        assertTrue(states[0] is ContinuationState.OnPage)
        requireSplit(states[1])
    }

    /**
     * 段点数守恒：切分不丢原始点——页内原点全在本页段、越界原点全在下一页段；插值端点在两段
     * 各出现一次，故段点数之和 = 原始点数 + 2。
     * 改坏切段丢点（原始点被插值端点顶掉 / 段列漏点）会让守恒等式或归属断言不符而红。
     */
    @Test
    fun split_pointCountConserved_noOriginalPointLost() {
        val original = listOf(pt(0f, 0f), pt(50f, 150f), pt(100f, 250f), pt(150f, 300f))
        val split = requireSplit(splitOne(stroke("s1", original)))
        assertEquals(original.size + 2, split.currentPageCount + split.nextPageCount)
        assertTrue(split.currentPagePoints.contains(original[0]))
        assertTrue(split.currentPagePoints.contains(original[1]))
        assertTrue(split.nextPagePoints.contains(original[2]))
        assertTrue(split.nextPagePoints.contains(original[3]))
        assertEquals(split.currentPagePoints.last(), split.nextPagePoints.first())
    }

    /**
     * 起笔即在页界之外：本页无可保留段，落已越界拒绝态并回报越界点数；不把整笔硬裁进本页。
     * 改坏起笔越界分支（首点在外仍按部分越界切段）会让类型不符而红。
     */
    @Test
    fun startsOutside_isOverflowRejected() {
        val s = stroke("s1", listOf(pt(0f, 250f), pt(50f, 300f)))
        val overflow = requireOverflow(splitOne(s))
        assertEquals(2, overflow.overflowCount)
        assertTrue(overflow.detail.isNotEmpty())
    }

    /**
     * 空笔迹：点序列为空落空笔迹拒绝态，不允许静默保留或静默丢弃。
     * 改坏空序列闸（空笔被判未越界）会让类型不符而红。
     */
    @Test
    fun emptyStroke_isRejected() {
        val rejected = requireRejected(splitOne(stroke("s1", emptyList())))
        assertEquals(ContinuationRejectReason.EMPTY_STROKE, rejected.reason)
        assertTrue(rejected.detail.contains("s1"))
    }

    /**
     * 页底闭边界：点正好落在页底 y=200 上判越界，归入下一页段。
     * 改坏边界口径（改成开区间不含边界）会让该点误留本页段而红。
     */
    @Test
    fun boundaryPointExactlyOnBottom_goesToNextSegment() {
        val s = stroke(
            "s1",
            listOf(pt(0f, 100f), pt(50f, 200f), pt(100f, 220f)),
        )
        val split = requireSplit(splitOne(s))
        // 落在页底上的原始点归入下一页段；本页段末点为插值端点，不截留该原始点。
        assertTrue(split.nextPagePoints.contains(pt(50f, 200f)))
        assertEquals(2, split.currentPageCount)
    }

    /**
     * 页高为 NaN：非有限值落页高非法拒绝态，不参与页界加法。
     */
    @Test
    fun nonFiniteHeight_isRejected() {
        val s = stroke("s1", listOf(pt(0f, 0f)))
        val rejected = requireRejected(
            splitOne(s, bounds = InkPageBounds(pageHeight = Float.NaN, pageTopOffset = 0f)),
        )
        assertEquals(ContinuationRejectReason.PAGE_HEIGHT_INVALID, rejected.reason)
    }

    /**
     * 最小段点数配置下调为 1：单个越界点也允许成段切分；配置口径可调，不写死在实现里。
     * 改坏配置注入（无视 config 仍按默认 2 并入）会让类型不符而红。
     */
    @Test
    fun shortTailConfigLowered_splitsAnyway() {
        val s = stroke("s1", listOf(pt(0f, 0f), pt(50f, 150f), pt(100f, 250f)))
        val loose = InkContinuationConfig(minSegmentPoints = 1)
        val split = requireSplit(splitOne(s, config = loose))
        assertEquals(2, split.nextPageCount)
        assertEquals(1, split.overflowCount)
    }
}
