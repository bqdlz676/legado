package io.legado.app.core.host.shelfabacus12

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * shelfabacus12 闸门分阶状态机纯 JVM 单测。
 *
 * 判据回源 W623 §A：span [0,20]；v = span * 500；gates = 2500 / 5000 / 7500；
 * 达标进一级，stage 到 3 时 completedCount+1 且 stage 归 0；
 * scoreMilli = 1000 * stage + v / 10（Int 整除）。
 * 断言按快照字段全等比对，改坏即红。
 */
class SpanGateStageHostTest {

    // 空态：stage 0、completed 0、scoreMilli 0、lastValue 0，键序固定。
    @Test
    fun `ab12 empty state zeros and keys`() {
        val host = SpanGateStageHost()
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

    // 首级不达标：span=2，v=1000 < 2500，stage 留 0，scoreMilli = 0 + 100 = 100。
    @Test
    fun `ab12 first gate not reached stays stage zero`() {
        val host = SpanGateStageHost()
        host.dispatch(SpanGateStageEvent.Submit(2))
        assertEquals(1000, host.snapshot()["lastValueMilli"])
        assertEquals(0, host.snapshot()["stageIndex"])
        assertEquals(0, host.snapshot()["completedCount"])
        assertEquals(100, host.snapshot()["scoreMilli"])
    }

    // 首级达标：span=5，v=2500 >= 2500，stage 进 1，scoreMilli = 1000 + 250 = 1250。
    @Test
    fun `ab12 first gate reached advances to stage one`() {
        val host = SpanGateStageHost()
        host.dispatch(SpanGateStageEvent.Submit(5))
        assertEquals(2500, host.snapshot()["lastValueMilli"])
        assertEquals(1, host.snapshot()["stageIndex"])
        assertEquals(0, host.snapshot()["completedCount"])
        assertEquals(1250, host.snapshot()["scoreMilli"])
    }

    // 逐级推进：5 到 stage 1，10 时 v=5000 >= 5000 进 stage 2，scoreMilli = 2000 + 500 = 2500。
    @Test
    fun `ab12 second gate reached advances to stage two`() {
        val host = SpanGateStageHost()
        host.dispatch(SpanGateStageEvent.Submit(5))
        host.dispatch(SpanGateStageEvent.Submit(10))
        assertEquals(5000, host.snapshot()["lastValueMilli"])
        assertEquals(2, host.snapshot()["stageIndex"])
        assertEquals(0, host.snapshot()["completedCount"])
        assertEquals(2500, host.snapshot()["scoreMilli"])
    }

    // 三级贯通归零并计数：15 时 v=7500 >= 7500，stage 到 3 即归零，completedCount=1，
    // scoreMilli = 0 + 750 = 750。
    @Test
    fun `ab12 third gate completion resets stage and counts`() {
        val host = SpanGateStageHost()
        host.dispatch(SpanGateStageEvent.Submit(5))
        host.dispatch(SpanGateStageEvent.Submit(10))
        host.dispatch(SpanGateStageEvent.Submit(15))
        assertEquals(7500, host.snapshot()["lastValueMilli"])
        assertEquals(0, host.snapshot()["stageIndex"])
        assertEquals(1, host.snapshot()["completedCount"])
        assertEquals(750, host.snapshot()["scoreMilli"])
        assertEquals(1, host.statsSnapshot()["completionCount"])
    }

    // 贯通后重新爬升：贯通后再提交 20，v=10000 过首级到 stage 1，completedCount 保持 1。
    @Test
    fun `ab12 after completion reclimbs from stage zero`() {
        val host = SpanGateStageHost()
        host.dispatch(SpanGateStageEvent.Submit(5))
        host.dispatch(SpanGateStageEvent.Submit(10))
        host.dispatch(SpanGateStageEvent.Submit(15))
        host.dispatch(SpanGateStageEvent.Submit(20))
        assertEquals(10000, host.snapshot()["lastValueMilli"])
        assertEquals(1, host.snapshot()["stageIndex"])
        assertEquals(1, host.snapshot()["completedCount"])
        assertEquals(2000, host.snapshot()["scoreMilli"])
    }

    // reset() 归位：置高后 Reset，stage、completedCount、scoreMilli、lastValue 全部归零。
    @Test
    fun `ab12 reset restores empty state`() {
        val host = SpanGateStageHost()
        host.dispatch(SpanGateStageEvent.Submit(20))
        host.dispatch(SpanGateStageEvent.Reset)
        assertEquals(0, host.snapshot()["lastValueMilli"])
        assertEquals(0, host.snapshot()["stageIndex"])
        assertEquals(0, host.snapshot()["completedCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])
    }

    // 上界钳制：span=200 钳到 20，spanClampCount+1，v=10000 过首级到 stage 1。
    @Test
    fun `ab12 clamp upper bound counts`() {
        val host = SpanGateStageHost()
        host.dispatch(SpanGateStageEvent.Submit(200))
        assertEquals(20, host.state().span)
        assertEquals(10000, host.snapshot()["lastValueMilli"])
        assertEquals(1, host.statsSnapshot()["spanClampCount"])
        assertEquals(1, host.snapshot()["stageIndex"])
    }

    // 下界钳制：span=-5 钳到 0，spanClampCount+1，v=0 不达标。
    @Test
    fun `ab12 clamp lower bound counts`() {
        val host = SpanGateStageHost()
        host.dispatch(SpanGateStageEvent.Submit(-5))
        assertEquals(0, host.state().span)
        assertEquals(0, host.snapshot()["lastValueMilli"])
        assertEquals(1, host.statsSnapshot()["spanClampCount"])
        assertEquals(0, host.snapshot()["stageIndex"])
    }

    // 基准序列一：5,10,15,20,3 逐条命中 (v, stage, completedCount, scoreMilli)。
    @Test
    fun `ab12 benchmark sequence one stepwise`() {
        val host = SpanGateStageHost()
        val spans = listOf(5, 10, 15, 20, 3)
        val values = listOf(2500, 5000, 7500, 10000, 1500)
        val stages = listOf(1, 2, 0, 1, 1)
        val completed = listOf(0, 0, 1, 1, 1)
        val scores = listOf(1250, 2500, 750, 2000, 1150)
        spans.forEachIndexed { index, span ->
            host.dispatch(SpanGateStageEvent.Submit(span))
            assertEquals(values[index], host.snapshot()["lastValueMilli"])
            assertEquals(stages[index], host.snapshot()["stageIndex"])
            assertEquals(completed[index], host.snapshot()["completedCount"])
            assertEquals(scores[index], host.snapshot()["scoreMilli"])
        }
    }

    // 基准序列二：2,6,9 逐条命中。
    @Test
    fun `ab12 benchmark sequence two stepwise`() {
        val host = SpanGateStageHost()
        val spans = listOf(2, 6, 9)
        val values = listOf(1000, 3000, 4500)
        val stages = listOf(0, 1, 1)
        val completed = listOf(0, 0, 0)
        val scores = listOf(100, 1300, 1450)
        spans.forEachIndexed { index, span ->
            host.dispatch(SpanGateStageEvent.Submit(span))
            assertEquals(values[index], host.snapshot()["lastValueMilli"])
            assertEquals(stages[index], host.snapshot()["stageIndex"])
            assertEquals(completed[index], host.snapshot()["completedCount"])
            assertEquals(scores[index], host.snapshot()["scoreMilli"])
        }
    }

    // scoreMilli 阶段基数：stage 2 贡献 2000，v 整除部分另计。
    @Test
    fun `ab12 score stage base contributes two thousand`() {
        val host = SpanGateStageHost()
        host.dispatch(SpanGateStageEvent.Submit(5))
        host.dispatch(SpanGateStageEvent.Submit(10))
        assertEquals(2000 + 500, host.snapshot()["scoreMilli"])
    }

    // scoreMilli 整除口径：v=1500，v/10 = 150 截断，不取四舍五入。
    @Test
    fun `ab12 score uses integer division`() {
        val host = SpanGateStageHost()
        host.dispatch(SpanGateStageEvent.Submit(5))
        host.dispatch(SpanGateStageEvent.Submit(10))
        host.dispatch(SpanGateStageEvent.Submit(15))
        host.dispatch(SpanGateStageEvent.Submit(20))
        host.dispatch(SpanGateStageEvent.Submit(3))
        assertEquals(1150, host.snapshot()["scoreMilli"])
    }

    // eventTotal：每次提交与重置都先记一笔。
    @Test
    fun `ab12 event total counts every dispatch`() {
        val host = SpanGateStageHost()
        host.dispatch(SpanGateStageEvent.Submit(5))
        host.dispatch(SpanGateStageEvent.Submit(2))
        host.dispatch(SpanGateStageEvent.Reset)
        assertEquals(3, host.statsSnapshot()["eventTotal"])
    }

    // advanceCount：逐级推进每次晋级 +1，贯通那一级也计入。
    @Test
    fun `ab12 advance count records promotions`() {
        val host = SpanGateStageHost()
        host.dispatch(SpanGateStageEvent.Submit(5))
        host.dispatch(SpanGateStageEvent.Submit(10))
        host.dispatch(SpanGateStageEvent.Submit(15))
        assertEquals(3, host.statsSnapshot()["advanceCount"])
    }

    // completionCount：仅三级贯通时 +1，普通晋级不计。
    @Test
    fun `ab12 completion count records full passages`() {
        val host = SpanGateStageHost()
        host.dispatch(SpanGateStageEvent.Submit(5))
        host.dispatch(SpanGateStageEvent.Submit(10))
        assertEquals(0, host.statsSnapshot()["completionCount"])
        host.dispatch(SpanGateStageEvent.Submit(15))
        assertEquals(1, host.statsSnapshot()["completionCount"])
    }

    // successCount：每次接受的提交都产生状态记录。
    @Test
    fun `ab12 success count records accepted submits`() {
        val host = SpanGateStageHost()
        host.dispatch(SpanGateStageEvent.Submit(2))
        host.dispatch(SpanGateStageEvent.Submit(5))
        host.dispatch(SpanGateStageEvent.Reset)
        assertEquals(2, host.statsSnapshot()["successCount"])
    }

    // 空态连续不达标：低读数反复提交，stage 始终留 0，completedCount 保持 0。
    @Test
    fun `ab12 repeated low readings stay at zero`() {
        val host = SpanGateStageHost()
        host.dispatch(SpanGateStageEvent.Submit(1))
        host.dispatch(SpanGateStageEvent.Submit(2))
        host.dispatch(SpanGateStageEvent.Submit(3))
        assertEquals(0, host.snapshot()["stageIndex"])
        assertEquals(0, host.snapshot()["completedCount"])
        assertEquals(150, host.snapshot()["scoreMilli"])
    }
}
