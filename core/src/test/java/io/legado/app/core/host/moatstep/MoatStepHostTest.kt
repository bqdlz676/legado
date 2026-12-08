package io.legado.app.core.host.moatstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 防御五阶判定测试。
 * 覆盖五阶正常落阶、阶边界等值归属、越界兜底、幂等、阶序比较与批次汇总。
 */
class MoatStepHostTest {

    @Test
    fun `零分归夯土阶`() {
        val r = MoatStepHost.assign(0)
        assertEquals(DefenseStage.HANGTU, r.stage)
        assertEquals(MoatStepHost.ERR_OK, r.errorCode)
    }

    @Test
    fun `十九分仍归夯土阶`() {
        assertEquals(DefenseStage.HANGTU, MoatStepHost.assign(19).stage)
    }

    @Test
    fun `二十分归版筑阶等值归属高档`() {
        val r = MoatStepHost.assign(20)
        assertEquals(DefenseStage.BANZHU, r.stage)
        assertTrue(r.boundary.lower == 20 && r.boundary.upper == 39)
    }

    @Test
    fun `三十九分归版筑阶`() {
        assertEquals(DefenseStage.BANZHU, MoatStepHost.assign(39).stage)
    }

    @Test
    fun `四十分归砖包阶`() {
        assertEquals(DefenseStage.ZHUBAO, MoatStepHost.assign(40).stage)
    }

    @Test
    fun `五十九分归砖包阶`() {
        assertEquals(DefenseStage.ZHUBAO, MoatStepHost.assign(59).stage)
    }

    @Test
    fun `六十分归瓮城阶`() {
        assertEquals(DefenseStage.WENGCHENG, MoatStepHost.assign(60).stage)
    }

    @Test
    fun `七十九分归瓮城阶`() {
        assertEquals(DefenseStage.WENGCHENG, MoatStepHost.assign(79).stage)
    }

    @Test
    fun `八十分归多重阶`() {
        assertEquals(DefenseStage.DUOCHONG, MoatStepHost.assign(80).stage)
    }

    @Test
    fun `百分封顶归多重阶`() {
        assertEquals(DefenseStage.DUOCHONG, MoatStepHost.assign(100).stage)
    }

    @Test
    fun `量程上限百分闭合且判合法`() {
        // 主源 validate 为 `score in 0..100` 闭区间，100 不排他；
        // 落阶式 `score >= min && score <= max` 上界含，100 归多重阶且错误码为 OK。
        val r = MoatStepHost.assign(100)
        assertEquals(DefenseStage.DUOCHONG, r.stage)
        assertEquals(MoatStepHost.ERR_OK, r.errorCode)
    }

    @Test
    fun `负分越界兜底夯土并置错误码`() {
        val r = MoatStepHost.assign(-1)
        assertEquals(DefenseStage.HANGTU, r.stage)
        assertEquals(MoatStepHost.ERR_SCORE_OUT_OF_RANGE, r.errorCode)
    }

    @Test
    fun `一百零一分越界兜底夯土并置错误码`() {
        val r = MoatStepHost.assign(101)
        assertEquals(MoatStepHost.ERR_SCORE_OUT_OF_RANGE, r.errorCode)
    }

    @Test
    fun `五阶边界首尾相接不留空档`() {
        val bounds = MoatStepHost.boundaries()
        assertEquals(5, bounds.size)
        for (i in 0 until bounds.size - 1) {
            assertEquals(bounds[i].upper + 1, bounds[i + 1].lower)
        }
        assertEquals(0, bounds.first().lower)
        assertEquals(100, bounds.last().upper)
    }

    @Test
    fun `同分值两次落阶一致幂等`() {
        assertEquals(MoatStepHost.assign(55), MoatStepHost.assign(55))
    }

    @Test
    fun `阶序多重高于夯土`() {
        assertTrue(MoatStepHost.compare(DefenseStage.DUOCHONG, DefenseStage.HANGTU) > 0)
        assertTrue(MoatStepHost.compare(DefenseStage.HANGTU, DefenseStage.DUOCHONG) < 0)
    }

    @Test
    fun `升阶路径含两端共五阶`() {
        val path = MoatStepHost.upgradePath(DefenseStage.HANGTU, DefenseStage.DUOCHONG)
        assertEquals(5, path.size)
        assertEquals(DefenseStage.HANGTU, path.first())
        assertEquals(DefenseStage.DUOCHONG, path.last())
    }

    @Test
    fun `批次汇总阶计数只统计合法样本`() {
        val items = listOf(
            MoatStepHost.assign(10),
            MoatStepHost.assign(25),
            MoatStepHost.assign(80),
            MoatStepHost.assign(200)
        )
        val snap = MoatStepStats.summarize(items)
        assertEquals(4, snap.total)
        assertEquals(3, snap.validCount)
        assertEquals(1, snap.outOfRangeCount)
        assertEquals(1, snap.counts[DefenseStage.HANGTU])
        assertEquals(1, snap.counts[DefenseStage.BANZHU])
        assertEquals(1, snap.counts[DefenseStage.DUOCHONG])
    }

    @Test
    fun `空批次汇总兜底夯土且占比全零`() {
        val snap = MoatStepStats.summarize(emptyList())
        assertEquals(DefenseStage.HANGTU, snap.topStage)
        assertTrue(snap.distribution.values.all { it == 0.0 })
    }

    @Test
    fun `越界占比计算正确`() {
        val items = listOf(MoatStepHost.assign(10), MoatStepHost.assign(-5))
        assertEquals(0.5, MoatStepStats.outOfRangeRate(items), 1.0e-9)
    }

    // 阶表元数据：阶序、名次取值、标签与跨度。
    @Test
    fun `阶表元数据口径`() {
        assertEquals(5, MoatStepHost.stages().size)
        assertEquals(DefenseStage.HANGTU, MoatStepHost.stages().first())
        assertEquals(DefenseStage.DUOCHONG, MoatStepHost.stages().last())
        assertEquals(5, MoatStepHost.stageCount())
        assertEquals(DefenseStage.HANGTU, MoatStepHost.stageAtRank(0))
        assertEquals(DefenseStage.DUOCHONG, MoatStepHost.stageAtRank(4))
        assertEquals(null, MoatStepHost.stageAtRank(5))
        assertEquals(listOf("夯土", "版筑", "砖包", "瓮城", "多重"), MoatStepHost.allLabels())
        assertEquals(29.5, MoatStepHost.scoreCenter(DefenseStage.BANZHU), 1.0e-9)
        assertEquals(19, MoatStepHost.scoreSpan(DefenseStage.HANGTU))
        assertEquals(20, MoatStepHost.scoreSpan(DefenseStage.DUOCHONG))
        assertEquals(49, MoatStepHost.midScore(DefenseStage.ZHUBAO))
        assertEquals(0, MoatStepHost.stageOrder(DefenseStage.HANGTU))
        assertEquals(4, MoatStepHost.stageOrder(DefenseStage.DUOCHONG))
    }

    // 阶邻接与端点判定。
    @Test
    fun `邻接与端点判定`() {
        assertTrue(MoatStepHost.isAdjacent(DefenseStage.HANGTU, DefenseStage.BANZHU))
        assertFalse(MoatStepHost.isAdjacent(DefenseStage.HANGTU, DefenseStage.ZHUBAO))
        assertTrue(MoatStepHost.isTopStage(DefenseStage.DUOCHONG))
        assertTrue(MoatStepHost.isBottomStage(DefenseStage.HANGTU))
        assertTrue(MoatStepHost.isEdgeStage(DefenseStage.HANGTU))
        assertFalse(MoatStepHost.isEdgeStage(DefenseStage.BANZHU))
        assertEquals(4, MoatStepHost.upgradeGap(DefenseStage.HANGTU, DefenseStage.DUOCHONG))
    }

    // 文案与边界取值。
    @Test
    fun `阶名文案与边界取值`() {
        assertEquals("夯土", MoatStepHost.describeStage(DefenseStage.HANGTU))
        assertEquals("第2阶", MoatStepHost.stageRankName(DefenseStage.BANZHU))
        assertEquals("砖包 40–59 分", MoatStepHost.describeBoundary(DefenseStage.ZHUBAO))
        assertEquals(20, MoatStepHost.boundaryOf(DefenseStage.BANZHU).lower)
        assertTrue(MoatStepHost.isValidScore(0))
        assertTrue(MoatStepHost.isValidScore(100))
        assertFalse(MoatStepHost.isValidScore(-1))
        assertFalse(MoatStepHost.isValidScore(101))
        assertEquals(0, MoatStepHost.clampScore(-5))
        assertEquals(100, MoatStepHost.clampScore(150))
        assertEquals(55, MoatStepHost.clampScore(55))
        assertEquals("多重", MoatStepHost.stageLabel(80))
        assertEquals("版筑（20 分）", MoatStepHost.scoreLabel(20))
    }

    // 分值比较、边界分与最近边界。
    @Test
    fun `分值比较与边界识别`() {
        assertTrue(MoatStepHost.compareScore(25, 100) < 0)
        assertEquals(0, MoatStepHost.compareScore(10, 10))
        assertTrue(MoatStepHost.compareScore(55, 40) > 0)
        assertTrue(MoatStepHost.isBoundaryScore(20))
        assertTrue(MoatStepHost.isBoundaryScore(19))
        assertFalse(MoatStepHost.isBoundaryScore(25))
        assertEquals(listOf(0, 19, 20, 39, 40, 59, 60, 79, 80, 100), MoatStepHost.boundaryScores())
        assertEquals(20, MoatStepHost.nearestBoundary(25))
        assertEquals(20, MoatStepHost.nearestBoundary(21))
    }

    // 阶内相对位置与错误码注记。
    @Test
    fun `相对位置与错误码注记`() {
        assertEquals(0.0, MoatStepHost.relativePosition(0), 1.0e-9)
        assertEquals(1.0, MoatStepHost.relativePosition(19), 1.0e-9)
        assertEquals(15.0 / 19.0, MoatStepHost.relativePosition(55), 1.0e-9)
        assertEquals("分值合法", MoatStepHost.describeErrorCode(MoatStepHost.ERR_OK))
        assertEquals("分值越界，兜底最低阶", MoatStepHost.describeErrorCode(MoatStepHost.ERR_SCORE_OUT_OF_RANGE))
        assertEquals("未知错误码", MoatStepHost.describeErrorCode(99))
        assertTrue(MoatStepHost.describeAssignment(MoatStepHost.assign(20)).contains("版筑"))
    }

    // 批次统计：合法/越界分列、阶分布与极值。
    @Test
    fun `批次统计口径`() {
        val items = listOf(
            MoatStepHost.assign(10),
            MoatStepHost.assign(25),
            MoatStepHost.assign(45),
            MoatStepHost.assign(80),
            MoatStepHost.assign(200)
        )
        assertEquals(4, MoatStepStats.validAssignments(items).size)
        assertEquals(40.0, MoatStepStats.averageScore(items), 1.0e-9)
        assertEquals(25.0, MoatStepStats.averageScoreByStage(DefenseStage.BANZHU, items), 1.0e-9)
        assertEquals(0.0, MoatStepStats.averageScoreByStage(DefenseStage.WENGCHENG, items), 1.0e-9)
        assertEquals(DefenseStage.DUOCHONG, MoatStepStats.strongestStage(items))
        assertEquals(DefenseStage.HANGTU, MoatStepStats.weakestStage(items))
        assertEquals(0.8, MoatStepStats.validRate(items), 1.0e-9)
        assertEquals(1, MoatStepStats.outOfRangeCount(items))
        assertEquals(1, MoatStepStats.outOfRangeItems(items).size)
        assertEquals(1, MoatStepStats.boundaryScoreCount(items))
        assertEquals(0.25, MoatStepStats.boundaryRate(items), 1.0e-9)
        assertEquals(listOf(25), MoatStepStats.scoresByStage(DefenseStage.BANZHU, items))
        assertEquals(4, MoatStepStats.stageCountPresent(items))
        assertEquals(80.0, MoatStepStats.strongestScore(items), 1.0e-9)
        assertEquals(10.0, MoatStepStats.weakestScore(items), 1.0e-9)
        assertEquals(10.0 to 80.0, MoatStepStats.scoreRange(items))
        assertEquals(listOf(80), MoatStepStats.boundaryScoreList(items))
        assertEquals(1, MoatStepStats.labelCounts(items)["版筑"])
        // 第 3 轮 was 为旧主件行为，当前实现已修正：四条合法条目各落一阶平票，平票取阶序最低者（HANGTU）
        assertEquals(DefenseStage.HANGTU, MoatStepStats.topStage(items))
        assertEquals("夯土", MoatStepStats.topStageLabel(items))
        assertEquals(DefenseStage.WENGCHENG, MoatStepStats.stageWithFewest(items))
        assertEquals(4, MoatStepStats.stageSpread(items))
        assertEquals(4, MoatStepStats.upgradeNeeded(DefenseStage.HANGTU, DefenseStage.DUOCHONG))
        assertEquals("夯土、版筑、砖包", MoatStepStats.upgradePathText(DefenseStage.HANGTU, DefenseStage.ZHUBAO))
        assertEquals(0.25, MoatStepStats.distribution(items).getValue(DefenseStage.BANZHU), 1.0e-9)
        assertTrue(MoatStepStats.distributionText(items).contains("版筑"))
    }

    // 空批次统计：各口径零值兜底，不出错。
    @Test
    fun `空批次统计零值兜底`() {
        val empty = emptyList<StageAssigned>()
        assertEquals(0.0, MoatStepStats.averageScore(empty), 1.0e-9)
        assertEquals(0.0, MoatStepStats.strongestScore(empty), 1.0e-9)
        assertEquals(0.0, MoatStepStats.weakestScore(empty), 1.0e-9)
        assertEquals(0.0 to 0.0, MoatStepStats.scoreRange(empty))
        assertEquals(0.0, MoatStepStats.validRate(empty), 1.0e-9)
        assertEquals(0, MoatStepStats.stageCountPresent(empty))
        assertEquals(DefenseStage.HANGTU, MoatStepStats.weakestStage(empty))
        assertEquals(DefenseStage.HANGTU, MoatStepStats.strongestStage(empty))
    }
}
