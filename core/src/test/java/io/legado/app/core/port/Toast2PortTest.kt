package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [Toast2Port] 契约语义单测（纯 JVM，零 Android / ui 依赖）。
 *
 * 本端口只有方法签名、无默认实现：下面的 [FakeToastPort] 仅是接契约的测试缝假实现，
 * 不是生产件。每条断言都必须能失败：不断言恒真、不只断非空。
 *
 * 覆盖口径：主路径（首次投递 / 去重压住 / 异文不互压）+ 单位与顺序契约（时刻为 epoch
 * 毫秒、记录按调用序排列、`ms` 为展示毫秒、500ms 去重窗边界）+ 边界（空白消息 / 窗满复发 /
 * 去重条目仍留痕）。
 */
class Toast2PortTest {

    /** 测试缝假实现：注入脚本时钟；去重窗判定与端口契约一致，投递记录在内存留痕。 */
    private class FakeToastPort(
        private val clock: ClockPort,
    ) : Toast2Port {

        /** 同文上次投递时刻（epoch 毫秒）。 */
        private val lastShownAt = mutableMapOf<String, Long>()

        /** 全部调用留痕，按调用顺序排列。 */
        val records = mutableListOf<ToastRecord>()

        /** 实际投递（非去重）时透传的展示毫秒；供时长口径断言。 */
        val deliveredMs = mutableListOf<Int>()

        override fun show(msg: String, ms: Int): ToastRecord {
            val now = clock.nowMillis()
            if (msg.isBlank()) {
                val record = ToastRecord(msg, now, deduped = false)
                records.add(record)
                return record
            }
            val previous = lastShownAt[msg]
            val deduped = previous != null && now - previous < Toast2Port.DEDUP_WINDOW_MS
            if (!deduped) {
                lastShownAt[msg] = now
                deliveredMs.add(ms)
            }
            val record = ToastRecord(msg, now, deduped)
            records.add(record)
            return record
        }
    }

    @Test
    fun `first show is delivered and marked not deduped`() {
        val port: Toast2Port = FakeToastPort(ScriptedClock(listOf(1_000_000L)))
        val record = port.show("已加入生字本", 2_000)
        assertFalse(record.deduped)
    }

    @Test
    fun `repeat within 500ms window is deduped`() {
        // 边界契约：距上次 499ms（< 500ms）判重，第二次起不再投递。
        val port: Toast2Port = FakeToastPort(ScriptedClock(listOf(1_000_000L, 1_000_499L)))
        port.show("保存成功", 2_000)
        val repeat = port.show("保存成功", 2_000)
        assertTrue(repeat.deduped)
        assertEquals(1, port.deliveredMs.size)
    }

    @Test
    fun `show exactly 500ms later is not deduped`() {
        // 边界契约：窗口按 `< 500ms` 判重；恰好 500ms 不算重，再次投递。
        val port: Toast2Port = FakeToastPort(ScriptedClock(listOf(1_000_000L, 1_000_500L)))
        port.show("保存成功", 2_000)
        val repeat = port.show("保存成功", 2_000)
        assertFalse(repeat.deduped)
        assertEquals(2, port.deliveredMs.size)
    }

    @Test
    fun `show 501ms later is not deduped`() {
        val port: Toast2Port = FakeToastPort(ScriptedClock(listOf(1_000_000L, 1_000_501L)))
        port.show("保存成功", 2_000)
        val repeat = port.show("保存成功", 2_000)
        assertFalse(repeat.deduped)
    }

    @Test
    fun `different messages are not deduped against each other`() {
        val port: Toast2Port = FakeToastPort(ScriptedClock(listOf(1_000_000L, 1_000_001L)))
        val first = port.show("A 提示", 2_000)
        val second = port.show("B 提示", 2_000)
        assertFalse(first.deduped)
        assertFalse(second.deduped)
        assertEquals(2, port.deliveredMs.size)
    }

    @Test
    fun `blank message is recorded but not delivered`() {
        val port: Toast2Port = FakeToastPort(ScriptedClock(listOf(1_000_000L)))
        val record = port.show("   ", 2_000)
        assertFalse(record.deduped)
        assertTrue(port.deliveredMs.isEmpty())
        assertEquals(1, port.records.size)
    }

    @Test
    fun `shownAtMs comes from the injected clock epoch millis`() {
        // 单位契约：记录时刻是 epoch 毫秒，直接回读注入时钟给定值。
        val port: Toast2Port = FakeToastPort(ScriptedClock(listOf(1_700_000_000_123L)))
        assertEquals(1_700_000_000_123L, port.show("提示", 2_000).shownAtMs)
    }

    @Test
    fun `records are kept in call order`() {
        // 顺序契约：留痕清单按调用先后排列，不按消息或时刻重排。
        val port: Toast2Port = FakeToastPort(
            ScriptedClock(listOf(1_000_000L, 1_000_100L, 1_000_200L)),
        )
        port.show("第一条", 2_000)
        port.show("第二条", 2_000)
        port.show("第三条", 2_000)
        assertEquals(listOf("第一条", "第二条", "第三条"), port.records.map { it.msg })
    }

    @Test
    fun `each message keeps its own dedup window`() {
        val port: Toast2Port = FakeToastPort(
            ScriptedClock(listOf(1_000_000L, 1_000_050L, 1_000_060L)),
        )
        port.show("甲", 2_000)
        port.show("乙", 2_000)
        val repeatJia = port.show("甲", 2_000)
        assertTrue(repeatJia.deduped)
    }

    @Test
    fun `deduped record is still appended to the snapshot`() {
        val port: Toast2Port = FakeToastPort(ScriptedClock(listOf(1_000_000L, 1_000_100L)))
        port.show("保存成功", 2_000)
        port.show("保存成功", 2_000)
        assertEquals(2, port.records.size)
        assertTrue(port.records.last().deduped)
    }

    @Test
    fun `after window expiry the same message is delivered again`() {
        val port: Toast2Port = FakeToastPort(
            ScriptedClock(listOf(1_000_000L, 1_000_600L)),
        )
        port.show("保存成功", 2_000)
        val afterExpiry = port.show("保存成功", 2_000)
        assertFalse(afterExpiry.deduped)
        assertEquals(2, port.deliveredMs.size)
    }

    @Test
    fun `show duration ms is passed through to delivery`() {
        // 单位契约：`ms` 形参为展示时长（毫秒），实际投递时原样透传。
        val port: Toast2Port = FakeToastPort(ScriptedClock(listOf(1_000_000L)))
        port.show("长提示", 3_500)
        assertEquals(3_500, port.deliveredMs.first())
    }

    @Test
    fun `platform delivery happens only for non deduped calls`() {
        val port: Toast2Port = FakeToastPort(
            ScriptedClock(listOf(1_000_000L, 1_000_050L, 1_000_900L)),
        )
        port.show("保存成功", 2_000)
        port.show("保存成功", 2_000)
        port.show("保存成功", 2_000)
        assertEquals(2, port.deliveredMs.size)
    }

    @Test
    fun `port is swappable through the interface`() {
        val port: Toast2Port = FakeToastPort(ScriptedClock(listOf(1_000_000L)))
        assertEquals("提示", port.show("提示", 2_000).msg)
    }

    @Test
    fun `record equality is by fields`() {
        val a = ToastRecord("提示", 1_000_000L, deduped = false)
        val b = ToastRecord("提示", 1_000_000L, deduped = false)
        assertEquals(a, b)
    }
}
