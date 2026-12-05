package io.legado.app.core.bubble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [LinkHitResolver] 气泡内点击命中优先级裁决单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：三类型单命中、类型优先级、同类型取短区间、并列取起点小者、区间外无命中、尺寸不足、
 * 非法区间 / 空目标拒绝、幂等、起止边界、三类型混合、歧义列候选不替选。每条用例标注「改坏哪条
 * 规则会让它红」。
 */
class LinkHitResolverTest {

    /** 构造一条合法区间；默认宽高 44 抽象单位，过最小可点尺寸闸。 */
    private fun region(
        start: Int,
        end: Int,
        type: HitRegionType,
        target: String,
        width: Int = 44,
        height: Int = 44,
    ) = HitRegion(
        start = start,
        end = end,
        type = type,
        target = target,
        width = width,
        height = height,
    )

    /** 取 Hit 分支；非 Hit 直接红，避免空断言冒充通过。 */
    private fun hit(state: LinkHitState): LinkHitState.Hit {
        assertTrue(state is LinkHitState.Hit)
        return state as LinkHitState.Hit
    }

    /** 取 Ambiguous 分支；非该态直接红。 */
    private fun ambiguous(state: LinkHitState): LinkHitState.Ambiguous {
        assertTrue(state is LinkHitState.Ambiguous)
        return state as LinkHitState.Ambiguous
    }

    /** 取 TooSmall 分支；非该态直接红。 */
    private fun tooSmall(state: LinkHitState): LinkHitState.TooSmall {
        assertTrue(state is LinkHitState.TooSmall)
        return state as LinkHitState.TooSmall
    }

    /** 取 Rejected 分支；非该态直接红。 */
    private fun rejected(state: LinkHitState): LinkHitState.Rejected {
        assertTrue(state is LinkHitState.Rejected)
        return state as LinkHitState.Rejected
    }

    /** 取 NoHit 分支；非该态直接红。 */
    private fun noHit(state: LinkHitState): LinkHitState.NoHit {
        assertTrue(state is LinkHitState.NoHit)
        return state as LinkHitState.NoHit
    }

    // ---- 三类型单命中 ----

    @Test
    fun `链接单区间命中`() {
        val state = LinkHitResolver.resolve(
            point = 5,
            regions = listOf(region(3, 8, HitRegionType.LINK, "https://example.com/a")),
        )
        val win = hit(state)
        assertEquals(HitRegionType.LINK, win.region.type)
        assertEquals("https://example.com/a", win.region.target)
    }

    @Test
    fun `引用单区间命中`() {
        val state = LinkHitResolver.resolve(
            point = 2,
            regions = listOf(region(0, 4, HitRegionType.REFERENCE, "《左传·隐公元年》")),
        )
        val win = hit(state)
        assertEquals(HitRegionType.REFERENCE, win.region.type)
        assertEquals("《左传·隐公元年》", win.region.target)
    }

    @Test
    fun `强调单区间命中`() {
        val state = LinkHitResolver.resolve(
            point = 9,
            regions = listOf(region(7, 10, HitRegionType.EMPHASIS, "着重词-1")),
        )
        val win = hit(state)
        assertEquals(HitRegionType.EMPHASIS, win.region.type)
        assertEquals("着重词-1", win.region.target)
    }

    // ---- 类型优先级 ----

    @Test
    fun `多候选类型优先级链接压引用`() {
        val state = LinkHitResolver.resolve(
            point = 5,
            regions = listOf(
                region(2, 8, HitRegionType.REFERENCE, "出处-甲"),
                region(3, 7, HitRegionType.LINK, "链接-乙"),
            ),
        )
        assertEquals(HitRegionType.LINK, hit(state).region.type)
    }

    @Test
    fun `多候选类型优先级引用压强调`() {
        val state = LinkHitResolver.resolve(
            point = 5,
            regions = listOf(
                region(2, 8, HitRegionType.EMPHASIS, "强调-丙"),
                region(3, 7, HitRegionType.REFERENCE, "引用-丁"),
            ),
        )
        assertEquals(HitRegionType.REFERENCE, hit(state).region.type)
    }

    @Test
    fun `三类型混合链接胜出`() {
        val state = LinkHitResolver.resolve(
            point = 6,
            regions = listOf(
                region(1, 12, HitRegionType.EMPHASIS, "强调-宽"),
                region(4, 9, HitRegionType.REFERENCE, "引用-中"),
                region(5, 7, HitRegionType.LINK, "链接-窄"),
            ),
        )
        val win = hit(state)
        assertEquals(HitRegionType.LINK, win.region.type)
        assertEquals("链接-窄", win.region.target)
    }

    // ---- 同类型排序收口 ----

    @Test
    fun `同类型取更短区间为更精确命中`() {
        val state = LinkHitResolver.resolve(
            point = 5,
            regions = listOf(
                region(0, 10, HitRegionType.LINK, "链接-长段"),
                region(4, 6, HitRegionType.LINK, "链接-短段"),
            ),
        )
        val win = hit(state)
        assertEquals("链接-短段", win.region.target)
        assertEquals(3, win.region.length)
    }

    @Test
    fun `同类型同长度并列取起点更小者`() {
        val state = LinkHitResolver.resolve(
            point = 3,
            regions = listOf(
                region(3, 5, HitRegionType.REFERENCE, "引用-后起"),
                region(1, 3, HitRegionType.REFERENCE, "引用-先起"),
            ),
        )
        // 点 3 同时落在两区间；长度同为 3，起点 1 小于 3，先起者胜出。
        assertEquals("引用-先起", hit(state).region.target)
    }

    @Test
    fun `类型长度起点全并列落歧义并保留双候选`() {
        val state = LinkHitResolver.resolve(
            point = 5,
            regions = listOf(
                region(4, 6, HitRegionType.LINK, "链接-乙"),
                region(4, 6, HitRegionType.LINK, "链接-甲"),
            ),
        )
        val amb = ambiguous(state)
        assertEquals(2, amb.candidates.size)
        // 歧义不替选：两条都在；末位收口按目标名码点字典序，乙(4E59)前甲(7532)后。
        assertEquals("链接-乙", amb.candidates[0].target)
        assertEquals("链接-甲", amb.candidates[1].target)
    }

    // ---- 区间外无命中 ----

    @Test
    fun `点落在区间外返回无命中`() {
        val state = LinkHitResolver.resolve(
            point = 20,
            regions = listOf(
                region(3, 8, HitRegionType.LINK, "链接-甲"),
                region(10, 12, HitRegionType.REFERENCE, "引用-乙"),
            ),
        )
        val miss = noHit(state)
        assertTrue(miss.reason.contains("未落在任何合法区间"))
    }

    @Test
    fun `空候选清单返回无命中`() {
        val state = LinkHitResolver.resolve(point = 0, regions = emptyList())
        assertTrue(noHit(state).reason.isNotBlank())
    }

    // ---- 尺寸不足 ----

    @Test
    fun `宽高低于最小阈值落尺寸不足`() {
        val state = LinkHitResolver.resolve(
            point = 5,
            regions = listOf(region(3, 8, HitRegionType.LINK, "链接-窄热区", width = 20, height = 44)),
        )
        val small = tooSmall(state)
        assertEquals(LinkHitBudget.MIN_TAP_UNITS, small.minUnits)
        assertEquals(20, small.actualWidth)
    }

    @Test
    fun `尺寸不足不丢弃候选`() {
        val state = LinkHitResolver.resolve(
            point = 5,
            regions = listOf(
                region(3, 8, HitRegionType.REFERENCE, "引用-小甲", width = 30, height = 30),
                region(4, 7, HitRegionType.LINK, "链接-小乙", width = 10, height = 44),
            ),
        )
        val small = tooSmall(state)
        assertEquals(2, small.candidates.size)
        // 候选仍按类型优先级序排列，链接在前。
        assertEquals(HitRegionType.LINK, small.candidates[0].type)
    }

    // ---- 拒绝分支 ----

    @Test
    fun `起点大于止点拒绝并附原因码`() {
        val state = LinkHitResolver.resolve(
            point = 5,
            regions = listOf(region(8, 3, HitRegionType.LINK, "链接-倒置")),
        )
        val rej = rejected(state)
        assertEquals(LinkHitRejectReason.INTERVAL_INVALID, rej.reason)
        assertEquals(1, rej.rejected.size)
    }

    @Test
    fun `负偏移拒绝`() {
        val state = LinkHitResolver.resolve(
            point = 0,
            regions = listOf(region(-1, 4, HitRegionType.REFERENCE, "引用-负起点")),
        )
        assertEquals(LinkHitRejectReason.INTERVAL_INVALID, rejected(state).reason)
    }

    @Test
    fun `目标空白拒绝`() {
        val state = LinkHitResolver.resolve(
            point = 5,
            regions = listOf(region(3, 8, HitRegionType.LINK, "   ")),
        )
        val rej = rejected(state)
        assertEquals(LinkHitRejectReason.TARGET_BLANK, rej.reason)
        assertTrue(rej.message.isNotBlank())
    }

    // ---- 边界点 ----

    @Test
    fun `点击点正好在起点算命中`() {
        val state = LinkHitResolver.resolve(
            point = 3,
            regions = listOf(region(3, 8, HitRegionType.LINK, "链接-起点")),
        )
        assertEquals("链接-起点", hit(state).region.target)
    }

    @Test
    fun `点击点正好在止点算命中`() {
        val state = LinkHitResolver.resolve(
            point = 8,
            regions = listOf(region(3, 8, HitRegionType.REFERENCE, "引用-止点")),
        )
        assertEquals("引用-止点", hit(state).region.target)
    }

    // ---- 幂等 ----

    @Test
    fun `同输入两次裁决逐字段一致`() {
        val regions = listOf(
            region(0, 10, HitRegionType.LINK, "链接-长段"),
            region(4, 6, HitRegionType.LINK, "链接-短段"),
            region(2, 8, HitRegionType.EMPHASIS, "强调-宽"),
        )
        val first = LinkHitResolver.resolve(5, regions)
        val second = LinkHitResolver.resolve(5, regions)
        assertTrue(first == second)
        assertEquals("链接-短段", hit(second).region.target)
    }

    @Test
    fun `混合非法与合法区间时合法区间照常裁决`() {
        val state = LinkHitResolver.resolve(
            point = 5,
            regions = listOf(
                region(9, 2, HitRegionType.LINK, "链接-倒置-非法"),
                region(3, 8, HitRegionType.LINK, "链接-合法"),
            ),
        )
        assertEquals("链接-合法", hit(state).region.target)
    }
}
