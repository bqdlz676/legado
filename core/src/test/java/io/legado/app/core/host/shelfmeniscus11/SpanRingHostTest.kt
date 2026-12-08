package io.legado.app.core.host.shelfmeniscus11

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * shelfmeniscus11 四格环形缓冲状态机纯 JVM 单测。
 *
 * 判据回源 W630 §A：span [0,20]，sampleMilli = span*500；
 * 固定 4 格，cursor 从 0 起，写 buf[cursor] 后 cursor+1，cursor 到 4 归 0 且 wrapCount+1；
 * sumMilli = 四格之和，scoreMilli = sumMilli / 4（整除）。
 * 断言按快照字段全等比对，改坏即红。
 */
class SpanRingHostTest {

    // 空态：五格快照全 0，键序固定，事件总数 0。
    @Test
    fun `sr11 empty state snapshot keys and zeros`() {
        val host = SpanRingHost()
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
    fun `sr11 first push writes slot zero`() {
        val host = SpanRingHost()
        host.dispatch(SpanRingEvent.Fit(4))
        assertEquals(2000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.snapshot()["cursor"])
        assertEquals(0, host.snapshot()["wrapCount"])
        assertEquals(2000, host.snapshot()["sumMilli"])
        assertEquals(500, host.snapshot()["scoreMilli"])
    }

    // 第 2 次推送：写第 1 格，两格累加。
    @Test
    fun `sr11 second push accumulates`() {
        val host = SpanRingHost()
        host.dispatch(SpanRingEvent.Fit(4))
        host.dispatch(SpanRingEvent.Fit(8))
        assertEquals(4000, host.snapshot()["sampleMilli"])
        assertEquals(2, host.snapshot()["cursor"])
        assertEquals(0, host.snapshot()["wrapCount"])
        assertEquals(6000, host.snapshot()["sumMilli"])
        assertEquals(1500, host.snapshot()["scoreMilli"])
    }

    // 第 3 次推送：写第 2 格，仍不环绕。
    @Test
    fun `sr11 third push no wrap`() {
        val host = SpanRingHost()
        host.dispatch(SpanRingEvent.Fit(4))
        host.dispatch(SpanRingEvent.Fit(8))
        host.dispatch(SpanRingEvent.Fit(12))
        assertEquals(6000, host.snapshot()["sampleMilli"])
        assertEquals(3, host.snapshot()["cursor"])
        assertEquals(0, host.snapshot()["wrapCount"])
        assertEquals(12000, host.snapshot()["sumMilli"])
        assertEquals(3000, host.snapshot()["scoreMilli"])
    }

    // 第 4 次推送：写满第 3 格后游标归 0，wrapCount 置 1。
    @Test
    fun `sr11 fourth push wraps to zero`() {
        val host = SpanRingHost()
        host.dispatch(SpanRingEvent.Fit(4))
        host.dispatch(SpanRingEvent.Fit(8))
        host.dispatch(SpanRingEvent.Fit(12))
        host.dispatch(SpanRingEvent.Fit(16))
        assertEquals(8000, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["cursor"])
        assertEquals(1, host.snapshot()["wrapCount"])
        assertEquals(20000, host.snapshot()["sumMilli"])
        assertEquals(5000, host.snapshot()["scoreMilli"])
    }

    // 第 5 次推送：覆盖最旧的第 0 格，和随之重算。
    @Test
    fun `sr11 fifth push overwrites oldest`() {
        val host = SpanRingHost()
        host.dispatch(SpanRingEvent.Fit(4))
        host.dispatch(SpanRingEvent.Fit(8))
        host.dispatch(SpanRingEvent.Fit(12))
        host.dispatch(SpanRingEvent.Fit(16))
        host.dispatch(SpanRingEvent.Fit(20))
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.snapshot()["cursor"])
        assertEquals(1, host.snapshot()["wrapCount"])
        assertEquals(28000, host.snapshot()["sumMilli"])
        assertEquals(7000, host.snapshot()["scoreMilli"])
    }

    // 基准序列一 [4,8,12,16,20,3]：六步逐条命中权威基准。
    @Test
    fun `sr11 baseline first sequence six steps`() {
        val host = SpanRingHost()
        host.dispatch(SpanRingEvent.Fit(4))
        assertEquals(listOf(2000, 1, 0, 2000, 500), host.snapshot().values.toList())
        host.dispatch(SpanRingEvent.Fit(8))
        assertEquals(listOf(4000, 2, 0, 6000, 1500), host.snapshot().values.toList())
        host.dispatch(SpanRingEvent.Fit(12))
        assertEquals(listOf(6000, 3, 0, 12000, 3000), host.snapshot().values.toList())
        host.dispatch(SpanRingEvent.Fit(16))
        assertEquals(listOf(8000, 0, 1, 20000, 5000), host.snapshot().values.toList())
        host.dispatch(SpanRingEvent.Fit(20))
        assertEquals(listOf(10000, 1, 1, 28000, 7000), host.snapshot().values.toList())
        host.dispatch(SpanRingEvent.Fit(3))
        assertEquals(listOf(1500, 2, 1, 25500, 6375), host.snapshot().values.toList())
    }

    // 基准序列二 [2,6]：两步命中权威基准。
    @Test
    fun `sr11 baseline second sequence two steps`() {
        val host = SpanRingHost()
        host.dispatch(SpanRingEvent.Fit(2))
        assertEquals(listOf(1000, 1, 0, 1000, 250), host.snapshot().values.toList())
        host.dispatch(SpanRingEvent.Fit(6))
        assertEquals(listOf(3000, 2, 0, 4000, 1000), host.snapshot().values.toList())
    }

    // 钳制上界：200 钳到 20，样本按钳后值 20*500 计，clamp +1。
    @Test
    fun `sr11 fit upper bound clamps to twenty`() {
        val host = SpanRingHost()
        host.dispatch(SpanRingEvent.Fit(200))
        assertEquals(20, host.state().span)
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.statsSnapshot()["spanClampCount"])
    }

    // 钳制下界：-5 钳到 0，样本 0，clamp +1。
    @Test
    fun `sr11 fit lower bound clamps to zero`() {
        val host = SpanRingHost()
        host.dispatch(SpanRingEvent.Fit(-5))
        assertEquals(0, host.state().span)
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(1, host.statsSnapshot()["spanClampCount"])
    }

    // 增量上界：20 再加 100 钳到 20，clamp +1。
    @Test
    fun `sr11 adjust upper clamp`() {
        val host = SpanRingHost()
        host.dispatch(SpanRingEvent.Fit(20))
        host.dispatch(SpanRingEvent.Adjust(100))
        assertEquals(20, host.state().span)
        assertEquals(1, host.statsSnapshot()["spanClampCount"])
    }

    // 增量下界：10 再减 100 钳到 0，clamp +1。
    @Test
    fun `sr11 adjust lower clamp`() {
        val host = SpanRingHost()
        host.dispatch(SpanRingEvent.Fit(10))
        host.dispatch(SpanRingEvent.Adjust(-100))
        assertEquals(0, host.state().span)
        assertEquals(1, host.statsSnapshot()["spanClampCount"])
    }

    // Reset 复原：三格写入后 Reset，格子、游标、环绕计数、样本全部归零。
    @Test
    fun `sr11 reset clears buffer cursor wrap`() {
        val host = SpanRingHost()
        host.dispatch(SpanRingEvent.Fit(4))
        host.dispatch(SpanRingEvent.Fit(8))
        host.dispatch(SpanRingEvent.Fit(12))
        host.dispatch(SpanRingEvent.Reset)
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["cursor"])
        assertEquals(0, host.snapshot()["wrapCount"])
        assertEquals(0, host.snapshot()["sumMilli"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(1, host.statsSnapshot()["resetCount"])
    }

    // eventTotal 同时计入推送与重置：Fit、Reset、Adjust 共 3。
    @Test
    fun `sr11 event total counts push and reset`() {
        val host = SpanRingHost()
        host.dispatch(SpanRingEvent.Fit(4))
        host.dispatch(SpanRingEvent.Reset)
        host.dispatch(SpanRingEvent.Adjust(2))
        assertEquals(3, host.statsSnapshot()["eventTotal"])
    }

    // 均分口径：scoreMilli 恒等于 sumMilli 整除 4。
    @Test
    fun `sr11 score equals sum divided by four`() {
        val host = SpanRingHost()
        host.dispatch(SpanRingEvent.Fit(4))
        host.dispatch(SpanRingEvent.Fit(8))
        host.dispatch(SpanRingEvent.Fit(12))
        val sum = host.snapshot()["sumMilli"]!!
        assertEquals(sum / 4, host.snapshot()["scoreMilli"])
    }

    // successCount 只计缓冲写入，Reset 不计入。
    @Test
    fun `sr11 success count equals push events`() {
        val host = SpanRingHost()
        host.dispatch(SpanRingEvent.Fit(4))
        host.dispatch(SpanRingEvent.Fit(8))
        host.dispatch(SpanRingEvent.Reset)
        assertEquals(2, host.statsSnapshot()["successCount"])
        assertEquals(1, host.statsSnapshot()["resetCount"])
    }

    // 空态 Reset 不写缓冲：success 0、sum 0，只记 resetCount。
    @Test
    fun `sr11 reset on empty does not write buffer`() {
        val host = SpanRingHost()
        host.dispatch(SpanRingEvent.Reset)
        assertEquals(0, host.statsSnapshot()["successCount"])
        assertEquals(0, host.snapshot()["sumMilli"])
        assertEquals(1, host.statsSnapshot()["resetCount"])
    }

    // 连续环绕：八次推送后 wrapCount=2，游标按模 4 回绕。
    @Test
    fun `sr11 two wraps after eight pushes`() {
        val host = SpanRingHost()
        for (i in 0 until 8) {
            host.dispatch(SpanRingEvent.Fit(1))
        }
        assertEquals(2, host.snapshot()["wrapCount"])
        assertEquals(0, host.snapshot()["cursor"])
        assertEquals(2000, host.snapshot()["sumMilli"])
        assertEquals(500, host.snapshot()["scoreMilli"])
    }
}
