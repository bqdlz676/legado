package io.legado.app.core.host.crazingblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 六种兜底模块测试：覆盖六类输入、工厂方法、收敛安全值、幂等与批量统计。 */
class CrazingblankHostTest {

    private val host = CrazingblankHost()

    @Test
    fun `空枕体归入空枕体情形`() {
        val r = host.resolve(0.0, 0.0, 0.0)
        assertEquals(BlankKind.EMPTY_BODY, r.kind)
        assertEquals(BLANK_EMPTY_BODY, r.errorCode)
    }

    @Test
    fun `零枕宽归入零枕宽情形`() {
        val r = host.resolve(20.0, 0.0, 10.0)
        assertEquals(BlankKind.ZERO_WIDTH, r.kind)
        assertEquals(BLANK_ZERO_WIDTH, r.errorCode)
    }

    @Test
    fun `负枕高归入负枕高情形`() {
        val r = host.resolve(20.0, 10.0, -5.0)
        assertEquals(BlankKind.NEGATIVE_HEIGHT, r.kind)
        assertEquals(BLANK_NEGATIVE_HEIGHT, r.errorCode)
    }

    @Test
    fun `参数全 NaN 归入全 NaN 情形`() {
        val r = host.resolve(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(BlankKind.ALL_NAN, r.kind)
        assertEquals(BLANK_ALL_NAN, r.errorCode)
    }

    @Test
    fun `极巨尺寸归入超上限并截断`() {
        val r = host.resolve(200.0, 100.0, 50.0)
        assertEquals(BlankKind.OVERSIZE, r.kind)
        assertEquals(BLANK_OVERSIZE, r.errorCode)
        assertEquals(BLANK_LENGTH_MAX, r.length, 1e-9)
        assertEquals(BLANK_WIDTH_MAX, r.width, 1e-9)
        assertEquals(BLANK_HEIGHT_MAX, r.height, 1e-9)
    }

    @Test
    fun `极微尺寸归入低于下限并抬到下限`() {
        val r = host.resolve(0.001, 10.0, 10.0)
        assertEquals(BlankKind.UNDERSIZE, r.kind)
        assertEquals(BLANK_UNDERSIZE, r.errorCode)
        assertTrue(r.length >= BLANK_MIN_DIM)
    }

    @Test
    fun `有效参数归入有效且未收敛`() {
        val r = host.resolve(25.0, 12.0, 10.0)
        assertEquals(BlankKind.OK, r.kind)
        assertTrue(!r.recovered)
    }

    @Test
    fun `工厂空枕体返回确定对象`() {
        val r = host.emptyBody()
        assertEquals(BlankKind.EMPTY_BODY, r.kind)
        assertTrue(r.recovered)
    }

    @Test
    fun `工厂零枕宽返回确定对象`() {
        val r = host.zeroWidth()
        assertEquals(BlankKind.ZERO_WIDTH, r.kind)
        assertEquals(0.0, r.width, 1e-9)
    }

    @Test
    fun `工厂负枕高返回确定对象`() {
        val r = host.negativeHeight()
        assertEquals(BlankKind.NEGATIVE_HEIGHT, r.kind)
        assertEquals(0.0, r.height, 1e-9)
    }

    @Test
    fun `工厂全 NaN 返回确定对象`() {
        val r = host.allNaN()
        assertEquals(BlankKind.ALL_NAN, r.kind)
        assertEquals(0.0, r.length, 1e-9)
    }

    @Test
    fun `工厂极巨返回确定对象`() {
        val r = host.oversize(120.0, 80.0, 40.0, 0)
        assertEquals(BlankKind.OVERSIZE, r.kind)
        assertEquals(120.0, r.length, 1e-9)
    }

    @Test
    fun `工厂极微返回确定对象`() {
        val r = host.undersize(0.01, 10.0, 10.0, 0)
        assertEquals(BlankKind.UNDERSIZE, r.kind)
        assertEquals(0.01, r.length, 1e-9)
    }

    @Test
    fun `同一入参两次解析一致幂等`() {
        val first = host.resolve(200.0, 10.0, 10.0)
        val second = host.resolve(200.0, 10.0, 10.0)
        assertEquals(first.kind, second.kind)
        assertEquals(first.length, second.length, 1e-9)
    }

    @Test
    fun `批量统计按情形计数并记收敛数`() {
        val results = listOf(
            host.resolve(0.0, 0.0, 0.0),
            host.resolve(20.0, 0.0, 10.0),
            host.resolve(25.0, 12.0, 10.0)
        )
        val stats = BlankStats.compute(results)
        assertEquals(3, stats.totalCount)
        assertEquals(1, stats.okCount)
        assertEquals(2, stats.fallbackCount)
        assertEquals(2, stats.recoveredCount)
    }

    @Test
    fun `空批次统计全部归零`() {
        val stats = BlankStats.empty()
        assertEquals(0, stats.totalCount)
        assertEquals(0, stats.fallbackCount)
    }

    @Test
    fun `逐维诊断返回长宽厚三条目`() {
        val issues = host.diagnose(200.0, 0.0, -5.0)
        assertEquals(3, issues.size)
        assertEquals("枕长", issues[0].name)
        assertEquals("枕宽", issues[1].name)
        assertEquals("枕高", issues[2].name)
    }

    @Test
    fun `兜底结果对象恒不为空`() {
        val r = host.resolve(Double.NaN, -1.0, 0.0001)
        assertTrue(r != null)
        assertTrue(r.errorCode >= BLANK_OK)
    }

    @Test
    fun `upper bound equality stays valid`() {
        val r = host.resolve(BLANK_LENGTH_MAX, BLANK_WIDTH_MAX, BLANK_HEIGHT_MAX)
        assertEquals(BlankKind.OK, r.kind)
    }

    @Test
    fun `lower bound equality stays valid`() {
        val r = host.resolve(BLANK_MIN_DIM, 10.0, 10.0)
        assertEquals(BlankKind.OK, r.kind)
    }

    @Test
    fun `severity mapping four levels`() {
        assertEquals(SEVERITY_SEVERE, host.allNaN().severity)
        assertEquals(SEVERITY_MODERATE, host.emptyBody().severity)
        assertEquals(SEVERITY_MILD, host.zeroWidth().severity)
        assertEquals(SEVERITY_OK, host.resolve(25.0, 12.0, 10.0).severity)
    }

    @Test
    fun `diagnose statuses over zero negative`() {
        val issues = host.diagnose(200.0, 0.0, -5.0)
        assertEquals("超上限", issues[0].status)
        assertEquals("零值", issues[1].status)
        assertEquals("负值", issues[2].status)
    }

    @Test
    fun `default dimensions read back`() {
        assertEquals(BLANK_DEFAULT_LENGTH, host.defaultLength(), 1e-9)
        assertEquals(BLANK_DEFAULT_WIDTH, host.defaultWidth(), 1e-9)
        assertEquals(BLANK_DEFAULT_HEIGHT, host.defaultHeight(), 1e-9)
    }

    @Test
    fun `stats trigger total and recovery rate`() {
        val results = listOf(
            host.resolve(0.0, 0.0, 0.0),
            host.resolve(20.0, 0.0, 10.0),
            host.resolve(25.0, 12.0, 10.0)
        )
        val stats = BlankStats.compute(results)
        assertEquals(4, stats.triggerTotal)
        assertEquals(2.0 / 3.0, stats.recoveryRate, 1e-9)
    }
}
