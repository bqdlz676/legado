package io.legado.app.core.host.moatstep

import org.junit.Assert.assertEquals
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
}
