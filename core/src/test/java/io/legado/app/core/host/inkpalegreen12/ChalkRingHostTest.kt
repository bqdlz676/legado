package io.legado.app.core.host.inkpalegreen12

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * inkpalegreen12 四格环形缓冲状态机纯 JVM 单测。
 *
 * 判据回源 W630 §B：chalk [0,9]，sampleMilli = chalk*1000；
 * 固定 4 格，cursor 从 0 起，写 buf[cursor] 后 cursor+1，cursor 到 4 归 0 且 wrapCount+1；
 * sumMilli = 四格之和，scoreMilli = sumMilli / 4（整除）。
 * 断言按快照字段全等比对，改坏即红。
 */
class ChalkRingHostTest {

    // 空态：五格快照全 0，键序固定，事件总数 0。
    @Test
    fun `ip12 empty state snapshot keys and zeros`() {
        val host = ChalkRingHost()
        assertEquals(
            listOf("sampleMilli", "cursor", "wrapCount", "sumMilli", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["cursor"])
        assertEquals(0, host.snapshot()["wrapCount"])
        assertEquals(0, host.snapshot()["sumMilli"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
    }

    // 第 1 次推送：写第 0 格，游标到 1，不环绕。
    @Test
    fun `ip12 first push writes slot zero`() {
        val host = ChalkRingHost()
        host.dispatch(ChalkRingEvent.Fit(1))
        assertEquals(1000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.snapshot()["cursor"])
        assertEquals(0, host.snapshot()["wrapCount"])
        assertEquals(1000, host.snapshot()["sumMilli"])
        assertEquals(250, host.snapshot()["scoreMilli"])
    }

    // 第 2 次推送：写第 1 格，两格累加。
    @Test
    fun `ip12 second push accumulates`() {
        val host = ChalkRingHost()
        host.dispatch(ChalkRingEvent.Fit(1))
        host.dispatch(ChalkRingEvent.Fit(3))
        assertEquals(3000, host.snapshot()["sampleMilli"])
        assertEquals(2, host.snapshot()["cursor"])
        assertEquals(0, host.snapshot()["wrapCount"])
        assertEquals(4000, host.snapshot()["sumMilli"])
        assertEquals(1000, host.snapshot()["scoreMilli"])
    }

    // 第 3 次推送：写第 2 格，仍不环绕。
    @Test
    fun `ip12 third push no wrap`() {
        val host = ChalkRingHost()
        host.dispatch(ChalkRingEvent.Fit(1))
        host.dispatch(ChalkRingEvent.Fit(3))
        host.dispatch(ChalkRingEvent.Fit(5))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(3, host.snapshot()["cursor"])
        assertEquals(0, host.snapshot()["wrapCount"])
        assertEquals(9000, host.snapshot()["sumMilli"])
        assertEquals(2250, host.snapshot()["scoreMilli"])
    }

    // 第 4 次推送：写满第 3 格后游标归 0，wrapCount 置 1。
    @Test
    fun `ip12 fourth push wraps to zero`() {
        val host = ChalkRingHost()
        host.dispatch(ChalkRingEvent.Fit(1))
        host.dispatch(ChalkRingEvent.Fit(3))
        host.dispatch(ChalkRingEvent.Fit(5))
        host.dispatch(ChalkRingEvent.Fit(7))
        assertEquals(7000, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["cursor"])
        assertEquals(1, host.snapshot()["wrapCount"])
        assertEquals(16000, host.snapshot()["sumMilli"])
        assertEquals(4000, host.snapshot()["scoreMilli"])
    }

    // 第 5 次推送：覆盖最旧的第 0 格，和随之重算。
    @Test
    fun `ip12 fifth push overwrites oldest`() {
        val host = ChalkRingHost()
        host.dispatch(ChalkRingEvent.Fit(1))
        host.dispatch(ChalkRingEvent.Fit(3))
        host.dispatch(ChalkRingEvent.Fit(5))
        host.dispatch(ChalkRingEvent.Fit(7))
        host.dispatch(ChalkRingEvent.Fit(9))
        assertEquals(9000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.snapshot()["cursor"])
        assertEquals(1, host.snapshot()["wrapCount"])
        assertEquals(24000, host.snapshot()["sumMilli"])
        assertEquals(6000, host.snapshot()["scoreMilli"])
    }

    // 基准序列一 [1,3,5,7,9]：五步逐条命中权威基准。
    @Test
    fun `ip12 baseline first sequence five steps`() {
        val host = ChalkRingHost()
        host.dispatch(ChalkRingEvent.Fit(1))
        assertEquals(listOf(1000, 1, 0, 1000, 250), host.snapshot().values.toList())
        host.dispatch(ChalkRingEvent.Fit(3))
        assertEquals(listOf(3000, 2, 0, 4000, 1000), host.snapshot().values.toList())
        host.dispatch(ChalkRingEvent.Fit(5))
        assertEquals(listOf(5000, 3, 0, 9000, 2250), host.snapshot().values.toList())
        host.dispatch(ChalkRingEvent.Fit(7))
        assertEquals(listOf(7000, 0, 1, 16000, 4000), host.snapshot().values.toList())
        host.dispatch(ChalkRingEvent.Fit(9))
        assertEquals(listOf(9000, 1, 1, 24000, 6000), host.snapshot().values.toList())
    }

    // 基准序列二 [2,4]：两步命中权威基准。
    @Test
    fun `ip12 baseline second sequence two steps`() {
        val host = ChalkRingHost()
        host.dispatch(ChalkRingEvent.Fit(2))
        assertEquals(listOf(2000, 1, 0, 2000, 500), host.snapshot().values.toList())
        host.dispatch(ChalkRingEvent.Fit(4))
        assertEquals(listOf(4000, 2, 0, 6000, 1500), host.snapshot().values.toList())
    }

    // 钳制上界：99 钳到 9，样本按钳后值 9*1000 计，clamp +1。
    @Test
    fun `ip12 fit upper bound clamps to nine`() {
        val host = ChalkRingHost()
        host.dispatch(ChalkRingEvent.Fit(99))
        assertEquals(9, host.state().chalk)
        assertEquals(9000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.statsSnapshot()["chalkClampCount"])
    }

    // 钳制下界：-3 钳到 0，样本 0，clamp +1。
    @Test
    fun `ip12 fit lower bound clamps to zero`() {
        val host = ChalkRingHost()
        host.dispatch(ChalkRingEvent.Fit(-3))
        assertEquals(0, host.state().chalk)
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(1, host.statsSnapshot()["chalkClampCount"])
    }

    // 增量上界：9 再加 50 钳到 9，clamp +1。
    @Test
    fun `ip12 adjust upper clamp`() {
        val host = ChalkRingHost()
        host.dispatch(ChalkRingEvent.Fit(9))
        host.dispatch(ChalkRingEvent.Adjust(50))
        assertEquals(9, host.state().chalk)
        assertEquals(1, host.statsSnapshot()["chalkClampCount"])
    }

    // 增量下界：5 再减 50 钳到 0，clamp +1。
    @Test
    fun `ip12 adjust lower clamp`() {
        val host = ChalkRingHost()
        host.dispatch(ChalkRingEvent.Fit(5))
        host.dispatch(ChalkRingEvent.Adjust(-50))
        assertEquals(0, host.state().chalk)
        assertEquals(1, host.statsSnapshot()["chalkClampCount"])
    }

    // Reset 复原：三格写入后 Reset，格子、游标、环绕计数、样本全部归零。
    @Test
    fun `ip12 reset clears buffer cursor wrap`() {
        val host = ChalkRingHost()
        host.dispatch(ChalkRingEvent.Fit(1))
        host.dispatch(ChalkRingEvent.Fit(3))
        host.dispatch(ChalkRingEvent.Fit(5))
        host.dispatch(ChalkRingEvent.Reset)
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["cursor"])
        assertEquals(0, host.snapshot()["wrapCount"])
        assertEquals(0, host.snapshot()["sumMilli"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(1, host.statsSnapshot()["resetCount"])
    }

    // eventTotal 同时计入推送与重置：Fit、Reset、Adjust 共 3。
    @Test
    fun `ip12 event total counts push and reset`() {
        val host = ChalkRingHost()
        host.dispatch(ChalkRingEvent.Fit(1))
        host.dispatch(ChalkRingEvent.Reset)
        host.dispatch(ChalkRingEvent.Adjust(2))
        assertEquals(3, host.statsSnapshot()["eventTotal"])
    }

    // 均分口径：scoreMilli 恒等于 sumMilli 整除 4。
    @Test
    fun `ip12 score equals sum divided by four`() {
        val host = ChalkRingHost()
        host.dispatch(ChalkRingEvent.Fit(1))
        host.dispatch(ChalkRingEvent.Fit(3))
        host.dispatch(ChalkRingEvent.Fit(5))
        val sum = host.snapshot()["sumMilli"]!!
        assertEquals(sum / 4, host.snapshot()["scoreMilli"])
    }

    // successCount 只计缓冲写入，Reset 不计入。
    @Test
    fun `ip12 success count equals push events`() {
        val host = ChalkRingHost()
        host.dispatch(ChalkRingEvent.Fit(1))
        host.dispatch(ChalkRingEvent.Fit(3))
        host.dispatch(ChalkRingEvent.Reset)
        assertEquals(2, host.statsSnapshot()["successCount"])
        assertEquals(1, host.statsSnapshot()["resetCount"])
    }

    // 空态 Reset 不写缓冲：success 0、sum 0，只记 resetCount。
    @Test
    fun `ip12 reset on empty does not write buffer`() {
        val host = ChalkRingHost()
        host.dispatch(ChalkRingEvent.Reset)
        assertEquals(0, host.statsSnapshot()["successCount"])
        assertEquals(0, host.snapshot()["sumMilli"])
        assertEquals(1, host.statsSnapshot()["resetCount"])
    }

    // 连续环绕：八次推送后 wrapCount=2，游标按模 4 回绕。
    @Test
    fun `ip12 two wraps after eight pushes`() {
        val host = ChalkRingHost()
        for (i in 0 until 8) {
            host.dispatch(ChalkRingEvent.Fit(1))
        }
        assertEquals(2, host.snapshot()["wrapCount"])
        assertEquals(0, host.snapshot()["cursor"])
        assertEquals(4000, host.snapshot()["sumMilli"])
        assertEquals(1000, host.snapshot()["scoreMilli"])
    }
}
