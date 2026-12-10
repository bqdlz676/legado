package io.legado.app.core.host.readingpinax9

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * readingpinax9 闸门分阶状态机纯 JVM 单测。
 *
 * 判据回源 W623 §C：slips [0,36]；v = slips * 250；gates = 2000 / 4000 / 7000；
 * 达标进一级，stage 到 3 时 completedCount+1 且 stage 归 0；
 * scoreMilli = 1000 * stage + v / 10（Int 整除）。
 * 断言按快照字段全等比对，改坏即红。
 */
class SlipGateStageHostTest {

    // 空态：stage 0、completed 0、scoreMilli 0、lastValue 0，键序固定。
    @Test
    fun `rp9 empty state zeros and keys`() {
        val host = SlipGateStageHost()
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

    // 首级不达标：slips=1，v=250 < 2000，stage 留 0，scoreMilli = 0 + 25 = 25。
    @Test
    fun `rp9 first gate not reached stays stage zero`() {
        val host = SlipGateStageHost()
        host.dispatch(SlipGateStageEvent.Submit(1))
        assertEquals(250, host.snapshot()["lastValueMilli"])
        assertEquals(0, host.snapshot()["stageIndex"])
        assertEquals(0, host.snapshot()["completedCount"])
        assertEquals(25, host.snapshot()["scoreMilli"])
    }

    // 首级达标：slips=8，v=2000 >= 2000，stage 进 1，scoreMilli = 1000 + 200 = 1200。
    @Test
    fun `rp9 first gate reached advances to stage one`() {
        val host = SlipGateStageHost()
        host.dispatch(SlipGateStageEvent.Submit(8))
        assertEquals(2000, host.snapshot()["lastValueMilli"])
        assertEquals(1, host.snapshot()["stageIndex"])
        assertEquals(0, host.snapshot()["completedCount"])
        assertEquals(1200, host.snapshot()["scoreMilli"])
    }

    // 逐级推进：8 到 stage 1，16 时 v=4000 >= 4000 进 stage 2，scoreMilli = 2000 + 400 = 2400。
    @Test
    fun `rp9 second gate reached advances to stage two`() {
        val host = SlipGateStageHost()
        host.dispatch(SlipGateStageEvent.Submit(8))
        host.dispatch(SlipGateStageEvent.Submit(16))
        assertEquals(4000, host.snapshot()["lastValueMilli"])
        assertEquals(2, host.snapshot()["stageIndex"])
        assertEquals(0, host.snapshot()["completedCount"])
        assertEquals(2400, host.snapshot()["scoreMilli"])
    }

    // 三级贯通归零并计数：28 时 v=7000 >= 7000，stage 到 3 即归零，completedCount=1，
    // scoreMilli = 0 + 700 = 700。
    @Test
    fun `rp9 third gate completion resets stage and counts`() {
        val host = SlipGateStageHost()
        host.dispatch(SlipGateStageEvent.Submit(8))
        host.dispatch(SlipGateStageEvent.Submit(16))
        host.dispatch(SlipGateStageEvent.Submit(28))
        assertEquals(7000, host.snapshot()["lastValueMilli"])
        assertEquals(0, host.snapshot()["stageIndex"])
        assertEquals(1, host.snapshot()["completedCount"])
        assertEquals(700, host.snapshot()["scoreMilli"])
        assertEquals(1, host.statsSnapshot()["completionCount"])
    }

    // 贯通后重新爬升：贯通后再提交 32，v=8000 过首级到 stage 1，completedCount 保持 1。
    @Test
    fun `rp9 after completion reclimbs from stage zero`() {
        val host = SlipGateStageHost()
        host.dispatch(SlipGateStageEvent.Submit(8))
        host.dispatch(SlipGateStageEvent.Submit(16))
        host.dispatch(SlipGateStageEvent.Submit(28))
        host.dispatch(SlipGateStageEvent.Submit(32))
        assertEquals(8000, host.snapshot()["lastValueMilli"])
        assertEquals(1, host.snapshot()["stageIndex"])
        assertEquals(1, host.snapshot()["completedCount"])
        assertEquals(1800, host.snapshot()["scoreMilli"])
    }

    // reset() 归位：置高后 Reset，stage、completedCount、scoreMilli、lastValue 全部归零。
    @Test
    fun `rp9 reset restores empty state`() {
        val host = SlipGateStageHost()
        host.dispatch(SlipGateStageEvent.Submit(32))
        host.dispatch(SlipGateStageEvent.Reset)
        assertEquals(0, host.snapshot()["lastValueMilli"])
        assertEquals(0, host.snapshot()["stageIndex"])
        assertEquals(0, host.snapshot()["completedCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])
    }

    // 上界钳制：slips=200 钳到 36，slipsClampCount+1，v=9000。
    @Test
    fun `rp9 clamp upper bound counts`() {
        val host = SlipGateStageHost()
        host.dispatch(SlipGateStageEvent.Submit(200))
        assertEquals(36, host.state().slips)
        assertEquals(9000, host.snapshot()["lastValueMilli"])
        assertEquals(1, host.statsSnapshot()["slipsClampCount"])
        assertEquals(1, host.snapshot()["stageIndex"])
    }

    // 下界钳制：slips=-5 钳到 0，slipsClampCount+1，v=0 不达标。
    @Test
    fun `rp9 clamp lower bound counts`() {
        val host = SlipGateStageHost()
        host.dispatch(SlipGateStageEvent.Submit(-5))
        assertEquals(0, host.state().slips)
        assertEquals(0, host.snapshot()["lastValueMilli"])
        assertEquals(1, host.statsSnapshot()["slipsClampCount"])
        assertEquals(0, host.snapshot()["stageIndex"])
    }

    // 基准序列一：8,16,28,4,32 逐条命中 (v, stage, completedCount, scoreMilli)。
    @Test
    fun `rp9 benchmark sequence one stepwise`() {
        val host = SlipGateStageHost()
        val slipsList = listOf(8, 16, 28, 4, 32)
        val values = listOf(2000, 4000, 7000, 1000, 8000)
        val stages = listOf(1, 2, 0, 0, 1)
        val completed = listOf(0, 0, 1, 1, 1)
        val scores = listOf(1200, 2400, 700, 100, 1800)
        slipsList.forEachIndexed { index, slips ->
            host.dispatch(SlipGateStageEvent.Submit(slips))
            assertEquals(values[index], host.snapshot()["lastValueMilli"])
            assertEquals(stages[index], host.snapshot()["stageIndex"])
            assertEquals(completed[index], host.snapshot()["completedCount"])
            assertEquals(scores[index], host.snapshot()["scoreMilli"])
        }
    }

    // 基准序列二：1,3,32 逐条命中。
    @Test
    fun `rp9 benchmark sequence two stepwise`() {
        val host = SlipGateStageHost()
        val slipsList = listOf(1, 3, 32)
        val values = listOf(250, 750, 8000)
        val stages = listOf(0, 0, 1)
        val completed = listOf(0, 0, 0)
        val scores = listOf(25, 75, 1800)
        slipsList.forEachIndexed { index, slips ->
            host.dispatch(SlipGateStageEvent.Submit(slips))
            assertEquals(values[index], host.snapshot()["lastValueMilli"])
            assertEquals(stages[index], host.snapshot()["stageIndex"])
            assertEquals(completed[index], host.snapshot()["completedCount"])
            assertEquals(scores[index], host.snapshot()["scoreMilli"])
        }
    }

    // scoreMilli 阶段基数：stage 2 贡献 2000，v 整除部分另计。
    @Test
    fun `rp9 score stage base contributes two thousand`() {
        val host = SlipGateStageHost()
        host.dispatch(SlipGateStageEvent.Submit(8))
        host.dispatch(SlipGateStageEvent.Submit(16))
        assertEquals(2000 + 400, host.snapshot()["scoreMilli"])
    }

    // scoreMilli 整除口径：v=1000，v/10 = 100 截断，不取四舍五入。
    @Test
    fun `rp9 score uses integer division`() {
        val host = SlipGateStageHost()
        host.dispatch(SlipGateStageEvent.Submit(8))
        host.dispatch(SlipGateStageEvent.Submit(16))
        host.dispatch(SlipGateStageEvent.Submit(28))
        host.dispatch(SlipGateStageEvent.Submit(4))
        assertEquals(100, host.snapshot()["scoreMilli"])
    }

    // eventTotal：每次提交与重置都先记一笔。
    @Test
    fun `rp9 event total counts every dispatch`() {
        val host = SlipGateStageHost()
        host.dispatch(SlipGateStageEvent.Submit(8))
        host.dispatch(SlipGateStageEvent.Submit(1))
        host.dispatch(SlipGateStageEvent.Reset)
        assertEquals(3, host.statsSnapshot()["eventTotal"])
    }

    // advanceCount：逐级推进每次晋级 +1，贯通那一级也计入。
    @Test
    fun `rp9 advance count records promotions`() {
        val host = SlipGateStageHost()
        host.dispatch(SlipGateStageEvent.Submit(8))
        host.dispatch(SlipGateStageEvent.Submit(16))
        host.dispatch(SlipGateStageEvent.Submit(28))
        assertEquals(3, host.statsSnapshot()["advanceCount"])
    }

    // completionCount：仅三级贯通时 +1，普通晋级不计。
    @Test
    fun `rp9 completion count records full passages`() {
        val host = SlipGateStageHost()
        host.dispatch(SlipGateStageEvent.Submit(8))
        host.dispatch(SlipGateStageEvent.Submit(16))
        assertEquals(0, host.statsSnapshot()["completionCount"])
        host.dispatch(SlipGateStageEvent.Submit(28))
        assertEquals(1, host.statsSnapshot()["completionCount"])
    }

    // successCount：每次接受的提交都产生状态记录。
    @Test
    fun `rp9 success count records accepted submits`() {
        val host = SlipGateStageHost()
        host.dispatch(SlipGateStageEvent.Submit(1))
        host.dispatch(SlipGateStageEvent.Submit(8))
        host.dispatch(SlipGateStageEvent.Reset)
        assertEquals(2, host.statsSnapshot()["successCount"])
    }

    // 空态连续不达标：低读数反复提交，stage 始终留 0，completedCount 保持 0。
    @Test
    fun `rp9 repeated low readings stay at zero`() {
        val host = SlipGateStageHost()
        host.dispatch(SlipGateStageEvent.Submit(1))
        host.dispatch(SlipGateStageEvent.Submit(3))
        host.dispatch(SlipGateStageEvent.Submit(2))
        assertEquals(0, host.snapshot()["stageIndex"])
        assertEquals(0, host.snapshot()["completedCount"])
        assertEquals(50, host.snapshot()["scoreMilli"])
    }
}
