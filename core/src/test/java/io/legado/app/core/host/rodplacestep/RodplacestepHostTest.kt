package io.legado.app.core.host.rodplacestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 分阶包测试：覆盖正常、边界（0/1/极大/NaN）、非法入参、幂等、等值归属。 */
class RodplacestepHostTest {

    private val host = RodplacestepHost()

    private fun classify(progress: Double, rods: Int = 6, place: Int = 1) =
        host.classify(StepInput(progress = progress, rodsOnBoard = rods, place = place))

    @Test
    fun `进度零归正置`() {
        assertEquals(Stage.ZHENG_ZHI, classify(0.0).stage)
    }

    @Test
    fun `进度不足首档边界仍归正置`() {
        assertEquals(Stage.ZHENG_ZHI, classify(0.199).stage)
    }

    @Test
    fun `恰在零点二零边界归高阶斜置`() {
        assertEquals(Stage.XIE_ZHI, classify(0.20).stage)
    }

    @Test
    fun `斜置档内取值归斜置`() {
        assertEquals(Stage.XIE_ZHI, classify(0.399).stage)
    }

    @Test
    fun `恰在零点四零边界归高阶满五`() {
        assertEquals(Stage.MAN_WU, classify(0.40).stage)
    }

    @Test
    fun `恰在零点六五边界归高阶进位`() {
        assertEquals(Stage.JIN_WEI, classify(0.65).stage)
    }

    @Test
    fun `恰在零点九零边界归高阶清盘`() {
        assertEquals(Stage.QING_PAN, classify(0.90).stage)
    }

    @Test
    fun `进度一归清盘`() {
        assertEquals(Stage.QING_PAN, classify(1.0).stage)
    }

    @Test
    fun `负进度返回进度错误码`() {
        val r = classify(-0.1)
        assertFalse(r.ok)
        assertEquals(StepCode.BAD_PROGRESS, r.code)
    }

    @Test
    fun `NaN 进度返回非有限错误码`() {
        val r = classify(Double.NaN)
        assertFalse(r.ok)
        assertEquals(StepCode.NON_FINITE, r.code)
    }

    @Test
    fun `盘筹数为负返回筹数错误码`() {
        val r = host.classify(StepInput(0.5, rodsOnBoard = -3, place = 1))
        assertFalse(r.ok)
        assertEquals(StepCode.BAD_RODS, r.code)
    }

    @Test
    fun `数位为零返回数位错误码`() {
        val r = host.classify(StepInput(0.5, rodsOnBoard = 3, place = 0))
        assertFalse(r.ok)
        assertEquals(StepCode.BAD_PLACE, r.code)
    }

    @Test
    fun `数位超上限返回数位错误码`() {
        val r = host.classify(StepInput(0.5, rodsOnBoard = 3, place = 40))
        assertFalse(r.ok)
        assertEquals(StepCode.BAD_PLACE, r.code)
    }

    @Test
    fun `奇偶数位取向纵横相错`() {
        assertEquals(Orientation.ZONG, host.orientationAtPlace(1))
        assertEquals(Orientation.CHU, host.orientationAtPlace(2))
        assertEquals(Orientation.ZONG, host.orientationAtPlace(3))
        assertEquals(Orientation.CHU, host.orientationAtPlace(4))
    }

    @Test
    fun `数位切换位共四档`() {
        assertEquals(4, host.placeSwitches().size)
    }

    @Test
    fun `半程跨过前两道边界`() {
        assertEquals(listOf(0.20, 0.40), host.crossedBoundaries(0.5))
    }

    @Test
    fun `恰在边界时记命中该边界`() {
        val r = classify(0.40)
        assertEquals(0.40, r.boundaryMatched ?: 0.0, 1e-12)
    }

    @Test
    fun `非边界进度不记命中`() {
        assertNull(classify(0.33).boundaryMatched)
    }

    @Test
    fun `同一入参两次判定结果一致幂等`() {
        val first = classify(0.55)
        val second = classify(0.55)
        assertEquals(first, second)
    }

    @Test
    fun `进度超一返回进度错误码`() {
        val r = classify(1.2)
        assertFalse(r.ok)
        assertEquals(StepCode.BAD_PROGRESS, r.code)
    }

    @Test
    fun `五阶号按推进顺序单调`() {
        val stages = Stage.entries
        assertEquals(0, stages.first().code)
        assertEquals(4, stages.last().code)
        assertTrue(stages.map { it.code }.sorted() == stages.map { it.code })
    }

    @Test
    fun `合法结果消息含阶名与取向`() {
        val r = classify(0.25)
        assertTrue(r.ok)
        assertTrue(r.message.contains(Stage.XIE_ZHI.label))
    }

    @Test
    fun `越界兜底落正置纵筹且跨档清单为空`() {
        val r = classify(Double.NaN)
        assertEquals(Stage.ZHENG_ZHI, r.stage)
        assertEquals(Orientation.ZONG, r.orientation)
        assertTrue(r.crossedBoundaries.isEmpty())
    }
}
