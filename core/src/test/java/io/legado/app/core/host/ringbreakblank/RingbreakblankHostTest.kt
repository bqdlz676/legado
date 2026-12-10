package io.legado.app.core.host.ringbreakblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// 兜底包测试：六种情形各一正例，外加非空、确定性、夹取边界与状态迁移。

class RingbreakblankHostTest {

    private val host = RingbreakblankHost()

    // 情形一：空笼屉——三项全缺，记 Empty，按默认口径占位。
    @Test
    fun `空笼屉返回 Empty`() {
        val r = host.resolve(BlankInput(null, null, null))
        assertTrue(r is BlankResult.Empty)
        val record = (r as BlankResult.Empty).record
        assertEquals("B-EMPTY", record.caseKey)
    }

    // 情形二：零笼高——记零笼高档，高度压回下限。
    @Test
    fun `零笼高返回降级`() {
        val r = host.resolve(BlankInput(28.0, 0.0, 2))
        assertTrue(r is BlankResult.Degraded)
        assertEquals("B-ZH", (r as BlankResult.Degraded).record.caseKey)
        assertEquals(BlankBounds.MIN_HEIGHT_CM, r.record.heightCm, 0.0)
    }

    // 情形三：负笼径——记负径档，直径压回下限。
    @Test
    fun `负笼径返回降级`() {
        val r = host.resolve(BlankInput(-6.0, 5.0, 2))
        assertEquals("B-NEG", (r as BlankResult.Degraded).record.caseKey)
        assertEquals(BlankBounds.MIN_DIAMETER_CM, r.record.diameterCm, 0.0)
    }

    // 情形四：直径 NaN——记全 NaN 档。
    @Test
    fun `直径 NaN 返回降级`() {
        val r = host.resolve(BlankInput(Double.NaN, 5.0, 2))
        assertEquals("B-NAN", (r as BlankResult.Degraded).record.caseKey)
    }

    // 情形四：高度 NaN 同样归全 NaN 档。
    @Test
    fun `高度 NaN 返回降级`() {
        val r = host.resolve(BlankInput(28.0, Double.NaN, 2))
        assertEquals("B-NAN", (r as BlankResult.Degraded).record.caseKey)
    }

    // 情形五：极巨——直径压回上限。
    @Test
    fun `极巨压回上限`() {
        val r = host.resolve(BlankInput(200.0, 5.0, 2))
        val record = (r as BlankResult.Degraded).record
        assertEquals("B-BIG", record.caseKey)
        assertEquals(BlankBounds.MAX_DIAMETER_CM, record.diameterCm, 0.0)
    }

    // 情形六：极微——直径压回下限。
    @Test
    fun `极微压回下限`() {
        val r = host.resolve(BlankInput(0.05, 5.0, 2))
        val record = (r as BlankResult.Degraded).record
        assertEquals("B-TINY", record.caseKey)
        assertEquals(BlankBounds.MIN_DIAMETER_CM, record.diameterCm, 0.0)
    }

    // 记录非空：六类情形的键、名、说明均非空，无 null 逃逸。
    @Test
    fun `记录字段非空`() {
        val cases = listOf(
            BlankInput(null, null, null),
            BlankInput(28.0, 0.0, 2),
            BlankInput(-6.0, 5.0, 2),
            BlankInput(Double.NaN, 5.0, 2),
            BlankInput(200.0, 5.0, 2),
            BlankInput(0.05, 5.0, 2),
        )
        for (input in cases) {
            val record = host.resolve(input).let {
                when (it) {
                    is BlankResult.Ready -> it.record
                    is BlankResult.Degraded -> it.record
                    is BlankResult.Empty -> it.record
                    is BlankResult.Failed -> it.record
                }
            }
            assertTrue(record.caseKey.isNotEmpty())
            assertTrue(record.caseLabel.isNotEmpty())
            assertTrue(record.note.isNotEmpty())
        }
    }

    // 确定性：同一入参解析两次，记录逐字相等。
    @Test
    fun `同一入参两次结果一致`() {
        val input = BlankInput(-6.0, 0.0, null)
        assertEquals(host.resolve(input), host.resolve(input))
    }

    // 可恢复标记：降级与空态记录均标可恢复。
    @Test
    fun `降级记录标记可恢复`() {
        val r = host.resolve(BlankInput(-6.0, 5.0, 2))
        assertTrue((r as BlankResult.Degraded).record.recoverable)
    }

    // 空态默认口径：直径 28、高 4、一层。
    @Test
    fun `空态默认口径`() {
        val record = (host.resolve(BlankInput(null, null, null)) as BlankResult.Empty).record
        assertEquals(BlankBounds.DEFAULT_DIAMETER_CM, record.diameterCm, 0.0)
        assertEquals(BlankBounds.DEFAULT_HEIGHT_CM, record.heightCm, 0.0)
        assertEquals(BlankBounds.DEFAULT_LAYERS, record.layers)
    }

    // 正常入参：记 Ready，情形键为 B-OK。
    @Test
    fun `正常入参返回 Ready`() {
        val r = host.resolve(BlankInput(28.0, 5.0, 2))
        assertTrue(r is BlankResult.Ready)
        assertEquals("B-OK", (r as BlankResult.Ready).record.caseKey)
    }

    // 圈数缺省：null 层位取默认一层。
    @Test
    fun `缺省圈数取默认`() {
        val record = host.resolve(BlankInput(28.0, 5.0, null)).let {
            (it as BlankResult.Ready).record
        }
        assertEquals(BlankBounds.DEFAULT_LAYERS, record.layers)
    }

    // 统计累计：六种情形各一条，分别落位计数。
    @Test
    fun `统计累计六种情形`() {
        val acc = BlankStatsAccumulator()
        acc.record(host.resolve(BlankInput(null, null, null)))
        acc.record(host.resolve(BlankInput(28.0, 0.0, 2)))
        acc.record(host.resolve(BlankInput(-6.0, 5.0, 2)))
        acc.record(host.resolve(BlankInput(Double.NaN, 5.0, 2)))
        acc.record(host.resolve(BlankInput(200.0, 5.0, 2)))
        acc.record(host.resolve(BlankInput(0.05, 5.0, 2)))
        val snap = acc.snapshot()
        assertEquals(1, snap.emptyCount)
        assertEquals(1, snap.zeroHeightCount)
        assertEquals(1, snap.negativeCount)
        assertEquals(1, snap.nanCount)
        assertEquals(1, snap.oversizeCount)
        assertEquals(1, snap.tinyCount)
    }

    // 事件驱动：解析后迁移到 Resolved，Reset 回到 Idle。
    @Test
    fun `事件迁移 Resolved 后复位 Idle`() {
        val s1 = host.handle(BlankHostEvent.ResolveRequested(BlankInput(28.0, 5.0, 2), 1000L))
        assertTrue(s1 is BlankState.Resolved)
        val s2 = host.handle(BlankHostEvent.Reset)
        assertTrue(s2 is BlankState.Idle)
    }

    // 批量解析：六项输入逐项出结果，条数与入参一致。
    @Test
    fun `批量解析条数对齐`() {
        val inputs = listOf(
            BlankInput(null, null, null),
            BlankInput(28.0, 0.0, 2),
            BlankInput(-6.0, 5.0, 2),
        )
        val results = host.resolveAll(inputs)
        assertEquals(3, results.size)
    }

    // 下限等号：直径/高度/圈数贴下限原样接受，落 Ready 不夹取。
    @Test
    fun `lower bound endpoints stay ready without clamp`() {
        val r = host.resolve(
            BlankInput(BlankBounds.MIN_DIAMETER_CM, BlankBounds.MIN_HEIGHT_CM, BlankBounds.MIN_LAYERS)
        )
        assertTrue(r is BlankResult.Ready)
        val rec = (r as BlankResult.Ready).record
        assertEquals(BlankBounds.MIN_DIAMETER_CM, rec.diameterCm, 0.0)
        assertEquals(BlankBounds.MIN_HEIGHT_CM, rec.heightCm, 0.0)
        assertEquals(BlankBounds.MIN_LAYERS, rec.layers)
    }

    // 上限等号：直径/高度/圈数贴上限原样接受，落 Ready 不夹取。
    @Test
    fun `upper bound endpoints stay ready without clamp`() {
        val r = host.resolve(
            BlankInput(BlankBounds.MAX_DIAMETER_CM, BlankBounds.MAX_HEIGHT_CM, BlankBounds.MAX_LAYERS)
        )
        assertTrue(r is BlankResult.Ready)
        val rec = (r as BlankResult.Ready).record
        assertEquals(BlankBounds.MAX_DIAMETER_CM, rec.diameterCm, 0.0)
        assertEquals(BlankBounds.MAX_HEIGHT_CM, rec.heightCm, 0.0)
        assertEquals(BlankBounds.MAX_LAYERS, rec.layers)
    }
}
