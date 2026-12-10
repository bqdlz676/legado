// 文件：DeskstoneblankHostTest.kt
// 职责：六种兜底场景验收；覆盖空态、零席、负面、NaN、极巨、极微、幂等与非空约束。
package io.legado.app.core.host.deskstoneblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 兜底 Host 验收集。
 * 为什么每场景同时断言场景码与安全值：只验场景码不验归一化值，可能出现场景对了字段仍非法。
 */
class DeskstoneblankHostTest {

    private val host = DeskstoneblankHost()

    // 场景一：空讲堂回确定对象，兜底标记为真
    @Test
    fun `空讲堂回兜底对象`() {
        val stats = host.emptyHall()
        assertNotNull(stats)
        assertEquals(DeskstoneblankScenario.EMPTY_HALL.code, stats.scenarioCode)
        assertTrue(stats.fallback)
        assertEquals(DeskstoneblankModel.DEFAULT_SEATS, stats.seats)
    }

    // 场景二：零座席保留空席口径，尺寸藏书归一化
    @Test
    fun `零座席席位记零`() {
        val stats = host.zeroSeats(10.0, 8.0, 300)
        assertEquals(DeskstoneblankScenario.ZERO_SEATS.code, stats.scenarioCode)
        assertEquals(0, stats.seats)
        assertEquals(300, stats.books)
    }

    // 场景三：负席负藏截零，不保留负贡献
    @Test
    fun `负面影响截零归正`() {
        val stats = host.negativeImpact(-4.0, -3.0, -20, -50)
        assertEquals(DeskstoneblankScenario.NEGATIVE.code, stats.scenarioCode)
        assertEquals(0, stats.seats)
        assertEquals(0, stats.books)
        assertTrue(stats.width > 0.0)
    }

    // 场景四：全 NaN 归默认安全值
    @Test
    fun `全NaN归默认值`() {
        val stats = host.allNaN()
        assertEquals(DeskstoneblankScenario.ALL_NAN.code, stats.scenarioCode)
        assertEquals(DeskstoneblankModel.DEFAULT_DIMENSION, stats.width, 1e-9)
        assertEquals(DeskstoneblankModel.DEFAULT_SEATS, stats.seats)
    }

    // 场景五：极巨值压到上限
    @Test
    fun `极巨值截断上限`() {
        val stats = host.huge(10000.0, 8000.0, 999999, 99999999)
        assertEquals(DeskstoneblankScenario.HUGE.code, stats.scenarioCode)
        assertEquals(DeskstoneblankModel.MAX_DIMENSION, stats.width, 1e-9)
        assertEquals(DeskstoneblankModel.MAX_SEATS, stats.seats)
        assertEquals(DeskstoneblankModel.MAX_BOOKS, stats.books)
    }

    // 场景六：极微值提到下限
    @Test
    fun `极微值提到下限`() {
        val stats = host.tiny(0.01, 0.02, 0, 0)
        assertEquals(DeskstoneblankScenario.TINY.code, stats.scenarioCode)
        assertEquals(DeskstoneblankModel.MIN_DIMENSION, stats.width, 1e-9)
        assertEquals(DeskstoneblankModel.MIN_DIMENSION, stats.depth, 1e-9)
    }

    // 统一入口：全零模型归空讲堂
    @Test
    fun `入口全零归空讲堂`() {
        val stats = host.resolve(DeskstoneblankModel(0.0, 0.0, 0, 0))
        assertEquals(DeskstoneblankScenario.EMPTY_HALL.code, stats.scenarioCode)
    }

    // 统一入口：尺寸有效而零席归零座席
    @Test
    fun `入口零席归零座席`() {
        val stats = host.resolve(DeskstoneblankModel(10.0, 8.0, 0, 120))
        assertEquals(DeskstoneblankScenario.ZERO_SEATS.code, stats.scenarioCode)
    }

    // 统一入口：负值归负面影响
    @Test
    fun `入口负值归负面影响`() {
        val stats = host.resolve(DeskstoneblankModel(10.0, -8.0, 20, 120))
        assertEquals(DeskstoneblankScenario.NEGATIVE.code, stats.scenarioCode)
    }

    // 统一入口：NaN 尺寸归全 NaN 场景
    @Test
    fun `入口NaN归全NaN`() {
        val stats = host.resolve(DeskstoneblankModel(Double.NaN, 8.0, 20, 120))
        assertEquals(DeskstoneblankScenario.ALL_NAN.code, stats.scenarioCode)
    }

    // 统一入口：超上限归极巨
    @Test
    fun `入口超限归极巨`() {
        val stats = host.resolve(DeskstoneblankModel(600.0, 8.0, 20, 120))
        assertEquals(DeskstoneblankScenario.HUGE.code, stats.scenarioCode)
    }

    // 统一入口：低于下限归极微
    @Test
    fun `入口不足归极微`() {
        val stats = host.resolve(DeskstoneblankModel(0.1, 8.0, 20, 120))
        assertEquals(DeskstoneblankScenario.TINY.code, stats.scenarioCode)
    }

    // 统一入口：合法口径落 NORMAL，兜底标记为假
    @Test
    fun `合法口径落正常`() {
        val stats = host.resolve(DeskstoneblankModel(10.0, 8.0, 40, 300))
        assertEquals(DeskstoneblankScenario.NORMAL.code, stats.scenarioCode)
        assertFalse(stats.fallback)
        assertTrue(stats.valid)
    }

    // 幂等：同一模型重复 resolve，场景与安全值一致
    @Test
    fun `重复 resolve 结果一致`() {
        val raw = DeskstoneblankModel(10.0, 8.0, 40, 300)
        val first = host.resolve(raw)
        val second = host.resolve(raw)
        assertEquals(first.scenarioCode, second.scenarioCode)
        assertEquals(first.seats, second.seats)
        assertEquals(first.books, second.books)
    }

    // 六种工厂方法均回非空对象
    @Test
    fun `六场景均回非空`() {
        assertNotNull(host.emptyHall())
        assertNotNull(host.zeroSeats(10.0, 8.0, 10))
        assertNotNull(host.negativeImpact(1.0, 1.0, 1, 1))
        assertNotNull(host.allNaN())
        assertNotNull(host.huge(10.0, 8.0, 20, 30))
        assertNotNull(host.tiny(1.0, 1.0, 20, 30))
    }

    // 负尺寸在负面场景归默认小讲堂，不保留负值
    @Test
    fun `负尺寸归默认尺寸`() {
        val stats = host.negativeImpact(-10.0, 8.0, 20, 30)
        assertEquals(DeskstoneblankModel.DEFAULT_DIMENSION, stats.width, 1e-9)
        assertTrue(stats.depth > 0.0)
    }

    // 极巨藏书压到藏书上限
    @Test
    fun `极巨藏书截断上限`() {
        val stats = host.huge(10.0, 8.0, 20, Int.MAX_VALUE)
        assertEquals(DeskstoneblankModel.MAX_BOOKS, stats.books)
    }

    // 兜底结果各字段均为有限非负值
    @Test
    fun `兜底字段有限非负`() {
        val stats = host.allNaN()
        assertTrue(stats.width.isFinite())
        assertTrue(stats.depth.isFinite())
        assertTrue(stats.seats >= 0)
        assertTrue(stats.books >= 0)
    }

    // 模型谓词：常制入区间、零席零藏标记、超限与不足判定；正常结果码位与计数安全。
    @Test
    fun `模型谓词与安全结果字段`() {
        val normal = DeskstoneblankModel(10.0, 8.0, 40, 300)
        assertTrue(normal.shapeInRange())
        assertFalse(normal.isZeroSeat)
        assertFalse(normal.isZeroBook)
        assertTrue(DeskstoneblankModel(10.0, 8.0, 0, 120).isZeroSeat)
        assertTrue(DeskstoneblankModel(10.0, 8.0, 20, 0).isZeroBook)
        assertTrue(DeskstoneblankModel(600.0, 8.0, 20, 120).hasOverflow)
        assertTrue(DeskstoneblankModel(0.1, 8.0, 20, 120).hasUnderflow)
        val stats = host.resolve(normal)
        assertEquals("口径正常", stats.scenarioLabel)
        assertEquals(0, stats.issueCode)
        assertTrue(stats.countsSafe)
    }
}
