package io.legado.app.core.bubble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [LinkHitResolver] 回归 pin 契约测试（决策表钉既有行为；纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把 [LinkHitResolver] / [LinkHitState] 既有公开入口的
 * 分支行为逐条钉死：每条断言注释标注被 pin 的源码文件与行号；最小可点边长沿用 [LinkHitBudget]
 * 当前取值，源码常量无注释处写「沿用既有实现，不新增口径」。
 *
 * 〔覆盖〕正常路径（单命中 / 类型优先级 / 同类型取短）、边界值（起止含端、热区阈值等值）、
 * 拒绝分支（区间非法 / 目标空白）、歧义不替选、尺寸不足保留候选、同输入幂等确定序。
 */
class LinkHitPinContractTest {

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

    private fun hit(state: LinkHitState): LinkHitState.Hit {
        assertTrue("应落 Hit，实得 $state", state is LinkHitState.Hit)
        return state as LinkHitState.Hit
    }

    private fun ambiguous(state: LinkHitState): LinkHitState.Ambiguous {
        assertTrue("应落 Ambiguous，实得 $state", state is LinkHitState.Ambiguous)
        return state as LinkHitState.Ambiguous
    }

    private fun tooSmall(state: LinkHitState): LinkHitState.TooSmall {
        assertTrue("应落 TooSmall，实得 $state", state is LinkHitState.TooSmall)
        return state as LinkHitState.TooSmall
    }

    private fun rejected(state: LinkHitState): LinkHitState.Rejected {
        assertTrue("应落 Rejected，实得 $state", state is LinkHitState.Rejected)
        return state as LinkHitState.Rejected
    }

    private fun noHit(state: LinkHitState): LinkHitState.NoHit {
        assertTrue("应落 NoHit，实得 $state", state is LinkHitState.NoHit)
        return state as LinkHitState.NoHit
    }

    // ---- 无命中分支 ----

    /** 清单为空：气泡内无可点子区间，落 NoHit，不造默认目标。 */
    @Test
    fun pin_emptyRegions_noHit() {
        // LinkHitResolver.kt:34-38 regions.isEmpty() → NoHit(留痕)
        val miss = noHit(LinkHitResolver.resolve(point = 0, regions = emptyList()))
        assertTrue(miss.reason.isNotBlank())
    }

    /** 点击点落在所有合法区间之外：落 NoHit。 */
    @Test
    fun pin_pointOutside_noHit() {
        // LinkHitResolver.kt:73-78 落点击点筛选为空 → NoHit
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

    // ---- 边界值：起止含端 ----

    /** 点击点正好落在起点或止点上均算命中（含起点、含止点）。 */
    @Test
    fun pin_inclusiveEndpoints_hitBothEdges() {
        // LinkHitState.kt:68 HitRegion.contains：point in start..end（含两端）
        val atStart = hit(
            LinkHitResolver.resolve(3, listOf(region(3, 8, HitRegionType.LINK, "链接-起点"))),
        )
        assertEquals("链接-起点", atStart.region.target)

        val atEnd = hit(
            LinkHitResolver.resolve(8, listOf(region(3, 8, HitRegionType.REFERENCE, "引用-止点"))),
        )
        assertEquals("引用-止点", atEnd.region.target)
    }

    // ---- 正常路径：优先级排序 ----

    /** 类型优先级：链接 > 引用 > 强调，混排时链接胜出。 */
    @Test
    fun pin_typePriority_linkOverReferenceOverEmphasis() {
        // LinkHitResolver.kt:119-120 比较器首键 type.priority 升序（LINK 0 < REFERENCE 1 < EMPHASIS 2）
        val state = LinkHitResolver.resolve(
            point = 6,
            regions = listOf(
                region(1, 12, HitRegionType.EMPHASIS, "强调-宽"),
                region(4, 9, HitRegionType.REFERENCE, "引用-中"),
                region(5, 7, HitRegionType.LINK, "链接-窄"),
            ),
        )
        assertEquals(HitRegionType.LINK, hit(state).region.type)
    }

    /** 同类型并列：取区间更短者为更精确命中。 */
    @Test
    fun pin_sameTypeShorterRegionWins() {
        // LinkHitResolver.kt:121 次键 length 升序（更短更精确）
        val state = LinkHitResolver.resolve(
            point = 5,
            regions = listOf(
                region(0, 10, HitRegionType.LINK, "链接-长段"),
                region(4, 6, HitRegionType.LINK, "链接-短段"),
            ),
        )
        assertEquals("链接-短段", hit(state).region.target)
        assertEquals(3, hit(state).region.length)
    }

    // ---- 歧义分支 ----

    /** 类型 / 长度 / 起点三项全并列：落 Ambiguous 列全部候选，解析层不替选。 */
    @Test
    fun pin_tiedAllThree_ambiguousKeepsCandidates() {
        // LinkHitResolver.kt:115-116 sameRankKey：类型 + 长度 + 起点三项全同才并列
        // LinkHitResolver.kt:101-105 并列 → Ambiguous(candidates)，不静默挑第一条
        val state = LinkHitResolver.resolve(
            point = 5,
            regions = listOf(
                region(4, 6, HitRegionType.LINK, "链接-乙"),
                region(4, 6, HitRegionType.LINK, "链接-甲"),
            ),
        )
        val amb = ambiguous(state)
        assertEquals(2, amb.candidates.size)
    }

    /** 歧义候选末位按目标名码点字典序收口；同键并列时乙(4E59)前甲(7532)后。 */
    @Test
    fun pin_ambiguousTargetDictOrder() {
        // LinkHitResolver.kt:123 末键 target 字典序，仅做展示排序收口，不参与并列键
        val state = LinkHitResolver.resolve(
            point = 5,
            regions = listOf(
                region(4, 6, HitRegionType.LINK, "链接-乙"),
                region(4, 6, HitRegionType.LINK, "链接-甲"),
            ),
        )
        val amb = ambiguous(state)
        assertEquals("链接-乙", amb.candidates[0].target)
        assertEquals("链接-甲", amb.candidates[1].target)
    }

    // ---- 尺寸不足分支 ----

    /** 宽 / 高低于最小阈值落 TooSmall；候选保留不丢弃，并回报所用阈值。 */
    @Test
    fun pin_tooSmall_retainsCandidatesAndReportsMinUnits() {
        // LinkHitResolver.kt:81-82 尺寸闸：宽高均 ≥ MIN_TAP_UNITS 方可参与裁决
        // LinkHitResolver.kt:83-92 不足 → TooSmall(候选保留, actualWidth, actualHeight, minUnits)
        val state = LinkHitResolver.resolve(
            point = 5,
            regions = listOf(
                region(3, 8, HitRegionType.REFERENCE, "引用-小甲", width = 30, height = 30),
                region(4, 7, HitRegionType.LINK, "链接-小乙", width = 10, height = 44),
            ),
        )
        val small = tooSmall(state)
        assertEquals(2, small.candidates.size)
        assertEquals(LinkHitBudget.MIN_TAP_UNITS, small.minUnits)
        assertEquals(HitRegionType.LINK, small.candidates[0].type)
    }

    /** 热区阈值按「≥」判定：等于 44 放行，低于 43 落尺寸不足。 */
    @Test
    fun pin_sizeBoundary_equalMinUnitsPasses_belowFails() {
        // LinkHitResolver.kt:82 it.width >= minUnits && it.height >= minUnits（等值放行）
        val equal = hit(
            LinkHitResolver.resolve(
                point = 5,
                regions = listOf(region(3, 8, HitRegionType.LINK, "链接-等值", width = 44, height = 44)),
            ),
        )
        assertEquals("链接-等值", equal.region.target)

        val below = tooSmall(
            LinkHitResolver.resolve(
                point = 5,
                regions = listOf(region(3, 8, HitRegionType.LINK, "链接-不足", width = 43, height = 44)),
            ),
        )
        assertEquals(43, below.actualWidth)
    }

    // ---- 拒绝分支 ----

    /** 区间非法优先于目标空白分档：混存时落 INTERVAL_INVALID，出局清单含两类区间。 */
    @Test
    fun pin_rejectIntervalInvalid_winsOverBlankAndKeepsRejectedList() {
        // LinkHitResolver.kt:46-47 起止非法进 invalidInterval；:49 目标空白进 blankTarget
        // LinkHitResolver.kt:57-62 非法区间非空 → Rejected(INTERVAL_INVALID)，rejected = 两类合并
        val state = LinkHitResolver.resolve(
            point = 5,
            regions = listOf(
                region(8, 3, HitRegionType.LINK, "链接-倒置"),
                region(3, 8, HitRegionType.LINK, "   "),
            ),
        )
        val rej = rejected(state)
        assertEquals(LinkHitRejectReason.INTERVAL_INVALID, rej.reason)
        assertEquals(2, rej.rejected.size)
    }

    /** 仅目标为空白：落 Rejected(TARGET_BLANK)，无可跳转对象。 */
    @Test
    fun pin_rejectTargetBlank() {
        // LinkHitResolver.kt:64-68 无非法区间、仅目标空白 → Rejected(TARGET_BLANK)
        val state = LinkHitResolver.resolve(
            point = 5,
            regions = listOf(region(3, 8, HitRegionType.LINK, "   ")),
        )
        val rej = rejected(state)
        assertEquals(LinkHitRejectReason.TARGET_BLANK, rej.reason)
        assertTrue(rej.message.isNotBlank())
    }

    // ---- 幂等 / 确定序 ----

    /** 同输入两次裁决逐字段一致，结论不依赖集合 hash 序。 */
    @Test
    fun pin_idempotent_sameInputSameConclusion() {
        // LinkHitResolver.kt:16-17 纯函数、同输入两次结论逐字段一致（幂等）
        // LinkHitResolver.kt:119-123 并列按类型 → 长度 → 起点 → 目标字典序收口，禁随机
        val regions = listOf(
            region(0, 10, HitRegionType.LINK, "链接-长段"),
            region(4, 6, HitRegionType.LINK, "链接-短段"),
            region(2, 8, HitRegionType.EMPHASIS, "强调-宽"),
        )
        val first = LinkHitResolver.resolve(5, regions)
        val second = LinkHitResolver.resolve(5, regions)
        assertEquals(first, second)
        assertEquals("链接-短段", hit(second).region.target)
    }
}
