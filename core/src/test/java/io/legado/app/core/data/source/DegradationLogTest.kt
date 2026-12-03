package io.legado.app.core.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DegradationLog] 环形缓冲单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：写 300 条后容量仍为 256、最旧条目被挤掉、新条目留在队尾；注入时钟固定时间戳；
 * clear 复位。每条用例标注「改坏哪条环形口径会让它红」。
 */
class DegradationLogTest {

    @Test
    fun `写三百条 环形容量保持二百五十六 最旧被挤掉`() {
        val log = DegradationLog(capacity = 256, clock = { "stamp" })
        repeat(300) { index -> log.record("asset/$index.tsv", "原因 $index") }

        assertEquals("超容量后条数应封顶 256", 256, log.size())
        val snapshot = log.snapshot()
        assertEquals("快照长度应等于容量", 256, snapshot.size)

        // 前 45 条（0..44）已被挤掉；队首应是第 45 条，队尾应是第 299 条。
        assertEquals("队首应为未被挤掉的最旧条目", "asset/45.tsv", snapshot.first().path)
        assertEquals("队尾应为最新条目", "asset/299.tsv", snapshot.last().path)
        assertTrue("旧条目不应残留", snapshot.none { it.path == "asset/0.tsv" })
        assertTrue("旧条目不应残留", snapshot.none { it.path == "asset/44.tsv" })
    }

    @Test
    fun `记录字段 路径原因时间戳逐项回读`() {
        val log = DegradationLog(capacity = 8, clock = { "2026-12-03T09:00:00+08:00" })
        log.record("entity/measure.tsv", "字节数漂移")
        val record = log.snapshot().single()
        assertEquals("路径应回读", "entity/measure.tsv", record.path)
        assertEquals("原因应回读", "字节数漂移", record.reason)
        assertEquals("时间戳应回读注入时钟", "2026-12-03T09:00:00+08:00", record.at)
    }

    @Test
    fun `clear 清空缓冲 条数归零`() {
        val log = DegradationLog(capacity = 4, clock = { "t" })
        log.record("a.txt", "缺件")
        log.record("b.txt", "漂移")
        assertEquals("清空前应有 2 条", 2, log.size())
        log.clear()
        assertEquals("清空后条数应为 0", 0, log.size())
        assertTrue("清空后快照应为空", log.snapshot().isEmpty())
    }

    @Test
    fun `自定义容量 环形按给定容量封顶`() {
        val log = DegradationLog(capacity = 10, clock = { "t" })
        repeat(25) { log.record("x/$it.tsv", "r") }
        assertEquals("自定义容量应封顶 10", 10, log.size())
        assertEquals("队首应为第 15 条", "x/15.tsv", log.snapshot().first().path)
    }
}
