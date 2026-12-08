package io.legado.app.core.host.inkchromeoxide9

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * inkchromeoxide9 闸门分阶状态机纯 JVM 单测。
 *
 * 判据回源 W623 §B：chalk [0,9]；v = chalk * 1000；gates = 3000 / 6000 / 8000；
 * 达标进一级，stage 到 3 时 completedCount+1 且 stage 归 0；
 * scoreMilli = 1000 * stage + v / 10（Int 整除）。
 * 断言按快照字段全等比对，改坏即红。
 */
class ChalkGateStageHostTest {

    // 空态：stage 0、completed 0、scoreMilli 0、lastValue 0，键序固定。
    @Test
    fun `ic9 empty state zeros and keys`() {
        val host = ChalkGateStageHost()
        assertEquals(0, host.snapshot()["lastValueMilli"])
        assertEquals(0, host.snapshot()["stageIndex"])
        assertEquals(0, host.snapshot()["completedCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(
            listOf("lastValueMilli", "stageIndex", "completedCount", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
        assertEquals(0, host.statsSnapshot()["eventTotal"])
    }

    // 首级不达标：chalk=2，v=2000 < 3000，stage 留 0，scoreMilli = 0 + 200 = 200。
    @Test
    fun `ic9 first gate not reached stays stage zero`() {
        val host = ChalkGateStageHost()
        host.dispatch(ChalkGateStageEvent.Submit(2))
        assertEquals(2000, host.snapshot()["lastValueMilli"])
        assertEquals(0, host.snapshot()["stageIndex"])
        assertEquals(0, host.snapshot()["completedCount"])
        assertEquals(200, host.snapshot()["scoreMilli"])
    }

    // 首级达标：chalk=3，v=3000 >= 3000，stage 进 1，scoreMilli = 1000 + 300 = 1300。
    @Test
    fun `ic9 first gate reached advances to stage one`() {
        val host = ChalkGateStageHost()
        host.dispatch(ChalkGateStageEvent.Submit(3))
        assertEquals(3000, host.snapshot()["lastValueMilli"])
        assertEquals(1, host.snapshot()["stageIndex"])
        assertEquals(0, host.snapshot()["completedCount"])
        assertEquals(1300, host.snapshot()["scoreMilli"])
    }

    // 逐级推进：3 到 stage 1，6 时 v=6000 >= 6000 进 stage 2，scoreMilli = 2000 + 600 = 2600。
    @Test
    fun `ic9 second gate reached advances to stage two`() {
        val host = ChalkGateStageHost()
        host.dispatch(ChalkGateStageEvent.Submit(3))
        host.dispatch(ChalkGateStageEvent.Submit(6))
        assertEquals(6000, host.snapshot()["lastValueMilli"])
        assertEquals(2, host.snapshot()["stageIndex"])
        assertEquals(0, host.snapshot()["completedCount"])
        assertEquals(2600, host.snapshot()["scoreMilli"])
    }

    // 三级贯通归零并计数：8 时 v=8000 >= 8000，stage 到 3 即归零，completedCount=1，
    // scoreMilli = 0 + 800 = 800。
    @Test
    fun `ic9 third gate completion resets stage and counts`() {
        val host = ChalkGateStageHost()
        host.dispatch(ChalkGateStageEvent.Submit(3))
        host.dispatch(ChalkGateStageEvent.Submit(6))
        host.dispatch(ChalkGateStageEvent.Submit(8))
        assertEquals(8000, host.snapshot()["lastValueMilli"])
        assertEquals(0, host.snapshot()["stageIndex"])
        assertEquals(1, host.snapshot()["completedCount"])
        assertEquals(800, host.snapshot()["scoreMilli"])
        assertEquals(1, host.statsSnapshot()["completionCount"])
    }

    // 贯通后重新爬升：贯通后再提交 9，v=9000 过首级到 stage 1，completedCount 保持 1。
    @Test
    fun `ic9 after completion reclimbs from stage zero`() {
        val host = ChalkGateStageHost()
        host.dispatch(ChalkGateStageEvent.Submit(3))
        host.dispatch(ChalkGateStageEvent.Submit(6))
        host.dispatch(ChalkGateStageEvent.Submit(8))
        host.dispatch(ChalkGateStageEvent.Submit(9))
        assertEquals(9000, host.snapshot()["lastValueMilli"])
        assertEquals(1, host.snapshot()["stageIndex"])
        assertEquals(1, host.snapshot()["completedCount"])
        assertEquals(1900, host.snapshot()["scoreMilli"])
    }

    // reset() 归位：置高后 Reset，stage、completedCount、scoreMilli、lastValue 全部归零。
    @Test
    fun `ic9 reset restores empty state`() {
        val host = ChalkGateStageHost()
        host.dispatch(ChalkGateStageEvent.Submit(9))
        host.dispatch(ChalkGateStageEvent.Reset)
        assertEquals(0, host.snapshot()["lastValueMilli"])
        assertEquals(0, host.snapshot()["stageIndex"])
        assertEquals(0, host.snapshot()["completedCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])
    }

    // 上界钳制：chalk=200 钳到 9，chalkClampCount+1，v=9000 过首级到 stage 1。
    @Test
    fun `ic9 clamp upper bound counts`() {
        val host = ChalkGateStageHost()
        host.dispatch(ChalkGateStageEvent.Submit(200))
        assertEquals(9, host.state().chalk)
        assertEquals(9000, host.snapshot()["lastValueMilli"])
        assertEquals(1, host.statsSnapshot()["chalkClampCount"])
        assertEquals(1, host.snapshot()["stageIndex"])
    }

    // 下界钳制：chalk=-5 钳到 0，chalkClampCount+1，v=0 不达标。
    @Test
    fun `ic9 clamp lower bound counts`() {
        val host = ChalkGateStageHost()
        host.dispatch(ChalkGateStageEvent.Submit(-5))
        assertEquals(0, host.state().chalk)
        assertEquals(0, host.snapshot()["lastValueMilli"])
        assertEquals(1, host.statsSnapshot()["chalkClampCount"])
        assertEquals(0, host.snapshot()["stageIndex"])
    }

    // 基准序列一：3,6,8,1,9 逐条命中 (v, stage, completedCount, scoreMilli)。
    @Test
    fun `ic9 benchmark sequence one stepwise`() {
        val host = ChalkGateStageHost()
        val chalks = listOf(3, 6, 8, 1, 9)
        val values = listOf(3000, 6000, 8000, 1000, 9000)
        val stages = listOf(1, 2, 0, 0, 1)
        val completed = listOf(0, 0, 1, 1, 1)
        val scores = listOf(1300, 2600, 800, 100, 1900)
        chalks.forEachIndexed { index, chalk ->
            host.dispatch(ChalkGateStageEvent.Submit(chalk))
            assertEquals(values[index], host.snapshot()["lastValueMilli"])
            assertEquals(stages[index], host.snapshot()["stageIndex"])
            assertEquals(completed[index], host.snapshot()["completedCount"])
            assertEquals(scores[index], host.snapshot()["scoreMilli"])
        }
    }

    // 基准序列二：2,4,9 逐条命中。
    @Test
    fun `ic9 benchmark sequence two stepwise`() {
        val host = ChalkGateStageHost()
        val chalks = listOf(2, 4, 9)
        val values = listOf(2000, 4000, 9000)
        val stages = listOf(0, 1, 2)
        val completed = listOf(0, 0, 0)
        val scores = listOf(200, 1400, 2900)
        chalks.forEachIndexed { index, chalk ->
            host.dispatch(ChalkGateStageEvent.Submit(chalk))
            assertEquals(values[index], host.snapshot()["lastValueMilli"])
            assertEquals(stages[index], host.snapshot()["stageIndex"])
            assertEquals(completed[index], host.snapshot()["completedCount"])
            assertEquals(scores[index], host.snapshot()["scoreMilli"])
        }
    }

    // scoreMilli 阶段基数：stage 2 贡献 2000，v 整除部分另计。
    @Test
    fun `ic9 score stage base contributes two thousand`() {
        val host = ChalkGateStageHost()
        host.dispatch(ChalkGateStageEvent.Submit(3))
        host.dispatch(ChalkGateStageEvent.Submit(6))
        assertEquals(2000 + 600, host.snapshot()["scoreMilli"])
    }

    // scoreMilli 整除口径：v=1000，v/10 = 100 截断，不取四舍五入。
    @Test
    fun `ic9 score uses integer division`() {
        val host = ChalkGateStageHost()
        host.dispatch(ChalkGateStageEvent.Submit(3))
        host.dispatch(ChalkGateStageEvent.Submit(6))
        host.dispatch(ChalkGateStageEvent.Submit(8))
        host.dispatch(ChalkGateStageEvent.Submit(1))
        assertEquals(100, host.snapshot()["scoreMilli"])
    }

    // eventTotal：每次提交与重置都先记一笔。
    @Test
    fun `ic9 event total counts every dispatch`() {
        val host = ChalkGateStageHost()
        host.dispatch(ChalkGateStageEvent.Submit(3))
        host.dispatch(ChalkGateStageEvent.Submit(2))
        host.dispatch(ChalkGateStageEvent.Reset)
        assertEquals(3, host.statsSnapshot()["eventTotal"])
    }

    // advanceCount：逐级推进每次晋级 +1，贯通那一级也计入。
    @Test
    fun `ic9 advance count records promotions`() {
        val host = ChalkGateStageHost()
        host.dispatch(ChalkGateStageEvent.Submit(3))
        host.dispatch(ChalkGateStageEvent.Submit(6))
        host.dispatch(ChalkGateStageEvent.Submit(8))
        assertEquals(3, host.statsSnapshot()["advanceCount"])
    }

    // completionCount：仅三级贯通时 +1，普通晋级不计。
    @Test
    fun `ic9 completion count records full passages`() {
        val host = ChalkGateStageHost()
        host.dispatch(ChalkGateStageEvent.Submit(3))
        host.dispatch(ChalkGateStageEvent.Submit(6))
        assertEquals(0, host.statsSnapshot()["completionCount"])
        host.dispatch(ChalkGateStageEvent.Submit(8))
        assertEquals(1, host.statsSnapshot()["completionCount"])
    }

    // successCount：每次接受的提交都产生状态记录。
    @Test
    fun `ic9 success count records accepted submits`() {
        val host = ChalkGateStageHost()
        host.dispatch(ChalkGateStageEvent.Submit(2))
        host.dispatch(ChalkGateStageEvent.Submit(3))
        host.dispatch(ChalkGateStageEvent.Reset)
        assertEquals(2, host.statsSnapshot()["successCount"])
    }

    // 空态连续不达标：低读数反复提交，stage 始终留 0，completedCount 保持 0。
    @Test
    fun `ic9 repeated low readings stay at zero`() {
        val host = ChalkGateStageHost()
        host.dispatch(ChalkGateStageEvent.Submit(1))
        host.dispatch(ChalkGateStageEvent.Submit(2))
        host.dispatch(ChalkGateStageEvent.Submit(2))
        assertEquals(0, host.snapshot()["stageIndex"])
        assertEquals(0, host.snapshot()["completedCount"])
        assertEquals(200, host.snapshot()["scoreMilli"])
    }
}
