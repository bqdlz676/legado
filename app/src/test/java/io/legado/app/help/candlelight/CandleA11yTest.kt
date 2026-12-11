package io.legado.app.help.candlelight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 读屏文案内核的单测：把"TalkBack 会念什么"变成可在 CI 里变红的断言。
 *
 * 覆盖 6 组：
 * 1) 读数（轴名 + 0..100 整数，含 0 / 1 / 四舍五入边界）；
 * 2) ± 键（轴名 + 减/加 + 步进 10，调换 STEP 会自动跟随）；
 * 3) 预设选中态后缀；
 * 4) 环境光两档前缀与选中态；
 * 5) 停用原因（整层关闭 / 仅暗角不生效 / 可用不念）；
 * 6) 边界原因（到 0 / 到 1 / 中间不念）。
 */
class CandleA11yTest {

    // —— 1) 读数 ——

    @Test
    fun `axisValue 用轴名加整数读数`() {
        assertEquals("亮度 60", CandleA11y.axisValue("亮度", 0.6f))
        assertEquals("暖度 25", CandleA11y.axisValue("暖度", 0.25f))
        assertEquals("暗角 0", CandleA11y.axisValue("暗角", 0f))
    }

    @Test
    fun `axisValue 四舍五入到整数且越界先夹`() {
        assertEquals(60, CandleA11y.displayValue(0.6f))
        assertEquals(62, CandleA11y.displayValue(0.615f))
        assertEquals(100, CandleA11y.displayValue(2f))
        assertEquals(0, CandleA11y.displayValue(-1f))
        assertEquals("亮度 100", CandleA11y.axisValue("亮度", 1f))
    }

    // —— 2) ± 键 ——

    @Test
    fun `axisStep 负向念减 正向念加 数量为步进百分数`() {
        assertEquals("亮度减 10", CandleA11y.axisStep("亮度", -CandlelightTuning.STEP))
        assertEquals("亮度加 10", CandleA11y.axisStep("亮度", CandlelightTuning.STEP))
    }

    @Test
    fun `axisStep 数量跟随 STEP 常量`() {
        assertEquals(10, (kotlin.math.abs(CandlelightTuning.STEP) * 100f).toInt())
        assertEquals("暗角加 10", CandleA11y.axisStep("暗角", CandlelightTuning.STEP))
    }

    // —— 3) 预设 ——

    @Test
    fun `preset 选中带已选后缀 未选中只有档名`() {
        val names = CandlelightTuning.PRESETS.map { it.name }
        assertEquals(3, names.size)
        assertEquals("${names[0]} · 已选", CandleA11y.preset(names[0], true))
        assertEquals(names[1], CandleA11y.preset(names[1], false))
    }

    // —— 4) 环境光 ——

    @Test
    fun `ambience 带环境光前缀与已选后缀`() {
        assertEquals("环境光 固定 · 已选", CandleA11y.ambience("固定", true))
        assertEquals("环境光 自适应", CandleA11y.ambience("自适应", false))
    }

    // —— 5) 停用原因 ——

    @Test
    fun `disabledReason 整层关闭时三轴与环境光同口径`() {
        assertEquals(
            "已停用，暗色 主题已关烛光与暗角",
            CandleA11y.disabledReason("暗色", candleOn = false, showVignette = false, axis = CandlelightAxis.BRIGHTNESS),
        )
        assertEquals(
            "已停用，暗色 主题已关烛光与暗角",
            CandleA11y.disabledReason("暗色", candleOn = false, showVignette = false, axis = null),
        )
    }

    @Test
    fun `disabledReason 只缺暗角时只有暗角轴停用`() {
        assertNull(
            CandleA11y.disabledReason("护眼", candleOn = true, showVignette = true, axis = CandlelightAxis.WARMTH),
        )
        assertEquals(
            "已停用，护眼 主题不带暗角",
            CandleA11y.disabledReason("护眼", candleOn = true, showVignette = false, axis = CandlelightAxis.VIGNETTE),
        )
        assertNull(
            CandleA11y.disabledReason("护眼", candleOn = true, showVignette = false, axis = CandlelightAxis.BRIGHTNESS),
        )
    }

    @Test
    fun `disabledReason 可用时不给原因`() {
        assertNull(
            CandleA11y.disabledReason("烛光", candleOn = true, showVignette = true, axis = CandlelightAxis.VIGNETTE),
        )
    }

    // —— 6) 边界原因 ——

    @Test
    fun `boundReason 只在端点念`() {
        assertEquals("已到最小值", CandleA11y.boundReason(0f))
        assertEquals("已到最大值", CandleA11y.boundReason(1f))
        assertNull(CandleA11y.boundReason(0.5f))
        assertNull(CandleA11y.boundReason(0.99f))
    }

    @Test
    fun `stateReason 停用优先于边界`() {
        assertEquals(
            "已停用，纯黑 主题已关烛光与暗角",
            CandleA11y.stateReason(
                label = "纯黑",
                candleOn = false,
                showVignette = false,
                axis = CandlelightAxis.BRIGHTNESS,
                value = 1f,
            ),
        )
        assertEquals(
            "已到最大值",
            CandleA11y.stateReason(
                label = "烛光",
                candleOn = true,
                showVignette = true,
                axis = CandlelightAxis.WARMTH,
                value = 1f,
            ),
        )
    }

    @Test
    fun `range 与 reset 文案非空且稳定`() {
        assertTrue(CandleA11y.RANGE.contains("0"))
        assertEquals("复原三参数为默认值", CandleA11y.RESET)
    }

    // —— 6b) ± 键的方向性边界（不能把加键念成"已到最小值"）——

    @Test
    fun `keyStateReason 加键在 0 不念下限`() {
        assertNull(
            CandleA11y.keyStateReason(
                label = "烛光",
                candleOn = true,
                showVignette = true,
                axis = CandlelightAxis.BRIGHTNESS,
                value = 0f,
                delta = CandlelightTuning.STEP,
            ),
        )
    }

    @Test
    fun `keyStateReason 减键在 0 念下限 加键在 1 念上限`() {
        assertEquals(
            "已到最小值",
            CandleA11y.keyStateReason(
                label = "烛光", candleOn = true, showVignette = true,
                axis = CandlelightAxis.BRIGHTNESS, value = 0f, delta = -CandlelightTuning.STEP,
            ),
        )
        assertEquals(
            "已到最大值",
            CandleA11y.keyStateReason(
                label = "烛光", candleOn = true, showVignette = true,
                axis = CandlelightAxis.BRIGHTNESS, value = 1f, delta = CandlelightTuning.STEP,
            ),
        )
        assertNull(
            CandleA11y.keyStateReason(
                label = "烛光", candleOn = true, showVignette = true,
                axis = CandlelightAxis.BRIGHTNESS, value = 1f, delta = -CandlelightTuning.STEP,
            ),
        )
    }

    @Test
    fun `keyStateReason 停用原因优先于方向边界`() {
        assertEquals(
            "已停用，暗色 主题已关烛光与暗角",
            CandleA11y.keyStateReason(
                label = "暗色", candleOn = false, showVignette = false,
                axis = CandlelightAxis.VIGNETTE, value = 1f, delta = CandlelightTuning.STEP,
            ),
        )
    }

    @Test
    fun `switchState 停用优先于开关态`() {
        assertEquals("已停用，暗色 主题不显示烛光", CandleA11y.switchState(true, false, "暗色"))
        assertEquals("已停用，纯黑 主题不显示烛光", CandleA11y.switchState(false, false, "纯黑"))
    }

    @Test
    fun `switchState 开与关`() {
        assertEquals("已开启", CandleA11y.switchState(true, true, "烛光"))
        assertEquals("已关闭", CandleA11y.switchState(false, true, "烛光"))
    }

    @Test
    fun `总开关名字固定不含开与关的状态字`() {
        // 名字里必须不带状态：状态走 stateDescription，否则读屏会念成"烛光关 已开启"。
        assertEquals("烛光开关", CandleA11y.CANDLE_SWITCH)
        assertTrue(!CandleA11y.CANDLE_SWITCH.contains("已开"))
        assertTrue(!CandleA11y.CANDLE_SWITCH.contains("已关"))
    }

    @Test
    fun `总开关关掉时轴行原因区别于主题关`() {
        assertEquals(
            "已停用，烛光开关已关闭",
            CandleA11y.disabledReason(
                label = "纸白",
                candleOn = true,
                showVignette = true,
                axis = CandlelightAxis.BRIGHTNESS,
                candleEnabled = false,
            ),
        )
        // 主题关优先：即便开关开着，也先说主题关（用户改的不是开关）。
        assertEquals(
            "已停用，暗色 主题已关烛光与暗角",
            CandleA11y.disabledReason(
                label = "暗色",
                candleOn = false,
                showVignette = false,
                axis = CandlelightAxis.BRIGHTNESS,
                candleEnabled = true,
            ),
        )
    }

    // —— 面板唯一一条提示（四态互斥，D54/D55）——

    @Test
    fun `panelHint 四态互斥且各只返回一句`() {
        val closed = CandleA11y.panelHint("暗色", false, true, false, false)
        val off = CandleA11y.panelHint("烛光", true, false, true, false)
        val noVignette = CandleA11y.panelHint("护眼", true, true, false, false)
        val adaptive = CandleA11y.panelHint("烛光", true, true, true, true)
        val plain = CandleA11y.panelHint("烛光", true, true, true, false)
        listOf(closed, off, noVignette, adaptive, plain).forEach { assertTrue(it != null) }
        assertEquals(5, setOf(closed, off, noVignette, adaptive, plain).size)
        // 一句里不出现句号堆叠，避免"两句并一句"退化成两条
        // G8 禁写项：不用非空断言运算符；缺文案即抛错，测试同样红。
        listOf(closed, off, noVignette, adaptive, plain)
            .map { it ?: error("panelHint 四态均应有文案") }
            .forEach {
            assertTrue(it.count { ch -> ch == '。' } <= 1)
        }
    }

    @Test
    fun `panelHint 优先级：主题关优先于开关关`() {
        val closed = CandleA11y.panelHint("纯黑", false, false, false, true)
        assertTrue(closed != null && closed.contains("主题已关"))
    }

    @Test
    fun `panelHint 关态必须说复位 不许说恢复`() {
        val off = CandleA11y.panelHint("烛光", true, false, true, false)
            ?: error("关态应给出复位文案")
        assertTrue(off.contains("复位"))
        assertTrue(!off.contains("恢复你"))
    }

    @Test
    fun `panelHint 说复位时开关必念关 不许自相矛盾`() {
        val hint = CandleA11y.panelHint("烛光", true, false, true, false)
            ?: error("关态应给出复位文案")
        val sw = CandleA11y.switchState(on = false, usable = true, label = CandleA11y.CANDLE_SWITCH)
        assertTrue(hint.contains("复位"))
        assertTrue(sw.contains("关"))
        assertEquals(false, sw.contains("已开"))
    }

    @Test
    fun `总开关停用句必带控件名与原因 可用句只说开或关`() {
        val usable = CandleA11y.switchState(on = true, usable = true, label = CandleA11y.CANDLE_SWITCH)
        val blocked = CandleA11y.switchState(on = true, usable = false, label = CandleA11y.CANDLE_SWITCH)
        assertEquals("已开启", usable)
        assertTrue(blocked.contains(CandleA11y.CANDLE_SWITCH))
        assertTrue(blocked.contains("停用"))
        assertEquals(false, blocked.contains("已开"))
    }
}
