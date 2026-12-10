// 文件：AcademyhallformHostTest.kt
// 职责：讲堂形制推算的口径验收；覆盖正常、边界（0/1/极大/NaN）、非法入参、幂等与听区归属。
package io.legado.app.core.host.academyhallform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

/**
 * 形制 Host 验收集。
 * 为什么每条只断言一个口径：失败时能直接定位是面积、容量还是视线距离出偏，不混在一个大断言里；
 * 适用条件：数值断言均给误差容差，避免浮点取整把同一结果判成不等。
 */
class AcademyhallformHostTest {

    private val host = AcademyhallformHost()

    // 常制讲堂：面阔 12 米、进深 9 米、座席 80，应全部口径通过
    @Test
    fun `常制讲堂推算有效`() {
        val stats = host.evaluate(AcademyhallformModel(12.0, 9.0, 80))
        assertTrue(stats.valid)
        assertEquals(AcademyhallformIssue.OK, stats.issueCode)
    }

    // 占地面积等于面阔乘进深，单位平方米
    @Test
    fun `占地面积按面阔进深相乘`() {
        val stats = host.evaluate(AcademyhallformModel(10.0, 8.0, 40))
        assertEquals(80.0, stats.area, 1e-9)
    }

    // 扣一成五通道后，可用面积为占地乘零点八五
    @Test
    fun `可用面积扣除通道折减`() {
        val stats = host.evaluate(AcademyhallformModel(10.0, 8.0, 40))
        assertEquals(80.0 * 0.85, stats.usableArea, 1e-9)
    }

    // 单席面积等于可用面积除以既定座席
    @Test
    fun `单席面积按座席均摊`() {
        val stats = host.evaluate(AcademyhallformModel(10.0, 8.0, 40))
        assertEquals(80.0 * 0.85 / 40.0, stats.perSeatArea, 1e-9)
    }

    // 定额容量按标准单席面积反推并向下取整
    @Test
    fun `容量反推向下取整`() {
        val stats = host.evaluate(AcademyhallformModel(12.0, 9.0, 80))
        val expect = Math.floor(12.0 * 9.0 * 0.85 / AcademyhallformModel.STANDARD_SEAT_AREA).toInt()
        assertEquals(expect, stats.capacity)
    }

    // 中轴末排距台距离即进深
    @Test
    fun `中轴视线距离等于进深`() {
        val stats = host.evaluate(AcademyhallformModel(12.0, 9.0, 80))
        assertEquals(9.0, stats.sightCenter, 1e-9)
    }

    // 最远视线距离为末排两角斜边：sqrt(进深² + (面阔/2)²)
    @Test
    fun `最远视线距离按斜边推算`() {
        val stats = host.evaluate(AcademyhallformModel(12.0, 9.0, 80))
        val expect = sqrt(9.0 * 9.0 + 6.0 * 6.0)
        assertEquals(expect, stats.sightFar, 1e-9)
    }

    // 排数按标准排距沿进深向下取整
    @Test
    fun `排数按进深排距估算`() {
        val stats = host.evaluate(AcademyhallformModel(12.0, 9.0, 80))
        val expect = Math.floor(9.0 / AcademyhallformModel.STANDARD_ROW_DEPTH).toInt()
        assertEquals(expect, stats.rows)
    }

    // 每排席数按标准席宽沿面阔向下取整
    @Test
    fun `每排席数按面阔席宽估算`() {
        val stats = host.evaluate(AcademyhallformModel(12.0, 9.0, 80))
        val expect = Math.floor(12.0 / AcademyhallformModel.STANDARD_SEAT_WIDTH).toInt()
        assertEquals(expect, stats.seatsPerRow)
    }

    // 座席超过定额容量时应判超载
    @Test
    fun `座席超额判为超载`() {
        val stats = host.evaluate(AcademyhallformModel(6.0, 4.0, 300))
        assertTrue(stats.overload)
    }

    // 座席未超定额时不判超载
    @Test
    fun `座席合制不判超载`() {
        // 依主件 KDoc 判据：超载 = 座席 > 保守容量（面积定额与排布定额取小）。12×9 可用面积 91.8，面积定额 floor(91.8/1.2)=76；座席 70 ≤ 76 不超载。
        val stats = host.evaluate(AcademyhallformModel(12.0, 9.0, 70))
        assertFalse(stats.overload)
    }

    // 拥挤度为实际单席面积对定额的比值
    @Test
    fun `拥挤度按定额比值给出`() {
        val stats = host.evaluate(AcademyhallformModel(10.0, 8.0, 40))
        val expect = (80.0 * 0.85 / 40.0) / AcademyhallformModel.STANDARD_SEAT_AREA
        assertEquals(expect, stats.densityRatio, 1e-9)
    }

    // 小讲堂最远席在近听区内
    @Test
    fun `小讲堂归入近听区`() {
        val stats = host.evaluate(AcademyhallformModel(6.0, 5.0, 20))
        assertEquals("近听区", stats.zone)
    }

    // 中讲堂最远席落在中听区
    @Test
    fun `中讲堂归入中听区`() {
        val stats = host.evaluate(AcademyhallformModel(10.0, 11.0, 60))
        assertEquals("中听区", stats.zone)
    }

    // 大讲堂最远席超出中听区上限归入远听区
    @Test
    fun `大讲堂归入远听区`() {
        val stats = host.evaluate(AcademyhallformModel(20.0, 18.0, 200))
        assertEquals("远听区", stats.zone)
    }

    // 边界：仅一席仍可推算单席面积，不除零
    @Test
    fun `单席边界可推算`() {
        val stats = host.evaluate(AcademyhallformModel(6.0, 5.0, 1))
        assertTrue(stats.valid)
        assertEquals(6.0 * 5.0 * 0.85, stats.perSeatArea, 1e-9)
    }

    // 空席讲堂回零座席错误码，不抛异常
    @Test
    fun `零座席回错误码不抛异常`() {
        val stats = host.evaluate(AcademyhallformModel(10.0, 8.0, 0))
        assertFalse(stats.valid)
        assertEquals(AcademyhallformIssue.ZERO_SEATS, stats.issueCode)
    }

    // 负座席属讹录，回座席越界码
    @Test
    fun `负座席回座席越界码`() {
        val stats = host.evaluate(AcademyhallformModel(10.0, 8.0, -5))
        assertEquals(AcademyhallformIssue.SEATS_OUT_OF_RANGE, stats.issueCode)
    }

    // NaN 面阔被有限数口径拦下，回面阔越界码
    @Test
    fun `NaN面阔回面阔越界码`() {
        val stats = host.evaluate(AcademyhallformModel(Double.NaN, 8.0, 40))
        assertEquals(AcademyhallformIssue.WIDTH_OUT_OF_RANGE, stats.issueCode)
    }

    // 负进深回进深越界码
    @Test
    fun `负进深回进深越界码`() {
        val stats = host.evaluate(AcademyhallformModel(10.0, -3.0, 40))
        assertEquals(AcademyhallformIssue.DEPTH_OUT_OF_RANGE, stats.issueCode)
    }

    // 极巨面阔超上限回面阔越界码
    @Test
    fun `极巨面阔回面阔越界码`() {
        val stats = host.evaluate(AcademyhallformModel(10000.0, 8.0, 40))
        assertEquals(AcademyhallformIssue.WIDTH_OUT_OF_RANGE, stats.issueCode)
    }

    // 通道占比大于 1 回折减越界码
    @Test
    fun `通道占比越界回错误码`() {
        val stats = host.evaluate(AcademyhallformModel(10.0, 8.0, 40, 1.5))
        assertEquals(AcademyhallformIssue.AISLE_RATIO_INVALID, stats.issueCode)
    }

    // 座席超单体上限回座席越界码
    @Test
    fun `座席超上限回座席越界码`() {
        val stats = host.evaluate(AcademyhallformModel(12.0, 9.0, 99999))
        assertEquals(AcademyhallformIssue.SEATS_OUT_OF_RANGE, stats.issueCode)
    }

    // 幂等：同一模型重复推算，结果各字段一致
    @Test
    fun `重复推算结果一致`() {
        val raw = AcademyhallformModel(12.0, 9.0, 80)
        val first = host.evaluate(raw)
        val second = host.evaluate(raw)
        assertEquals(first.area, second.area, 1e-9)
        assertEquals(first.capacity, second.capacity)
        assertEquals(first.sightFar, second.sightFar, 1e-9)
        assertEquals(first.zone, second.zone)
    }

    // 模型单项校验 getter：合法模型全 true，脏模型逐项回落 false。
    @Test
    fun `模型单项校验取值`() {
        val ok = AcademyhallformModel(10.0, 8.0, 40, 0.15)
        assertTrue(ok.seatNonNegative)
        assertTrue(ok.dimensionFinite)
        assertTrue(ok.aisleRatioValid)
        assertTrue(ok.widthValid())
        assertTrue(ok.depthValid())
        assertTrue(ok.seatsValid())
        assertTrue(ok.seatsPositive())
        val bad = AcademyhallformModel(Double.NaN, -3.0, -5, 1.5)
        assertFalse(bad.seatNonNegative)
        assertFalse(bad.dimensionFinite)
        assertFalse(bad.aisleRatioValid)
        assertFalse(bad.widthValid())
        assertFalse(bad.depthValid())
        assertFalse(bad.seatsValid())
        assertFalse(bad.seatsPositive())
    }

    // 标准讲堂派生字段：讲台/通道面积、排布容量、保守容量与间距取具体值。
    @Test
    fun `标准讲堂派生字段取值`() {
        val stats = host.evaluate(AcademyhallformModel(10.0, 8.0, 40))
        assertEquals(8.0, stats.podiumArea, 1e-9)
        assertEquals(12.0, stats.aisleArea, 1e-9)
        assertEquals(20.0, stats.aislePlusPodiumArea, 1e-9)
        assertEquals(96, stats.layoutCapacity)
        assertEquals(56, stats.conservativeCapacity)
        assertEquals(1.0, stats.estimatedRowDepth, 1e-9)
        assertEquals("宽松", stats.densityGrade)
        assertTrue(stats.rowDepthOk)
        assertTrue(stats.seatWidthOk)
    }

    // 非法结果字段安全零值：不除零、不回空串以外的派生等级。
    @Test
    fun `非法结果字段安全零值`() {
        val stats = host.evaluate(AcademyhallformModel(10.0, 8.0, 0))
        assertFalse(stats.valid)
        assertEquals(0.0, stats.area, 1e-9)
        assertEquals(0, stats.capacity)
        assertEquals(0, stats.layoutCapacity)
        assertEquals("", stats.densityGrade)
        assertEquals("", stats.zone)
        assertTrue(stats.note.contains("空席"))
    }
}
