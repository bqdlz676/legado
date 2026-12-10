package io.legado.app.help.candlelight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 烛光三参数调参内核单测（纯 JVM，零 Compose / Android）。
 *
 * 覆盖：主题门禁（暗色关闭整层 / 无暗角主题只归零暗角）、单轴步进与边界夹取、
 * 非法浮点回落、裸串 encode / decode 往返与容错、预设档合法性与回落。
 *
 * 这组用例判的是「三参数到底可不可调、可不可存、会不会越界」，
 * 不判像素观感（像素由 CandlelightOverlay 按 token 画，真机看）。
 */
class CandlelightTuningTest {

    private val eps = 1e-4f

    private fun params(b: Float, w: Float, v: Float, g: Float = 0.25f) =
        CandlelightParams.normalize(true, b, w, v, g)

    @Test
    fun `纸白与护眼开烛光，暗角随主题走`() {
        val base = params(0.7f, 0.4f, 0.8f)
        val paper = CandlelightTuning.gate(base, candlelightOn = true, vignetteOn = true)
        assertTrue(paper.enabled)
        assertEquals(0.7f, paper.brightness, eps)
        assertEquals(0.4f, paper.warmth, eps)
        assertEquals(0.8f, paper.vignette, eps)

        val noVignette = CandlelightTuning.gate(base, candlelightOn = true, vignetteOn = false)
        assertTrue(noVignette.enabled)
        assertEquals(0.7f, noVignette.brightness, eps)
        assertEquals(0.4f, noVignette.warmth, eps)
        assertEquals(0f, noVignette.vignette, eps)
    }

    @Test
    fun `暗色与纯黑整层关闭，参数不外漏`() {
        val off = CandlelightTuning.gate(params(1f, 1f, 1f), candlelightOn = false, vignetteOn = false)
        assertFalse(off.enabled)
        assertEquals(0f, off.brightness, eps)
        assertEquals(0f, off.vignette, eps)
        assertEquals(0f, off.grain, eps)
    }

    @Test
    fun `步进单调且到边界停住不绕回`() {
        var p = params(0.6f, 0.5f, 0.5f)
        p = CandlelightTuning.stepAxis(p, CandlelightAxis.BRIGHTNESS, 0.1f)
        assertEquals(0.7f, p.brightness, eps)
        repeat(20) { p = CandlelightTuning.stepAxis(p, CandlelightAxis.BRIGHTNESS, 0.1f) }
        assertEquals(1f, p.brightness, eps)
        repeat(30) { p = CandlelightTuning.stepAxis(p, CandlelightAxis.BRIGHTNESS, -0.1f) }
        assertEquals(0f, p.brightness, eps)
        // 其它轴未被带动
        assertEquals(0.5f, p.warmth, eps)
        assertEquals(0.5f, p.vignette, eps)
    }

    @Test
    fun `绝对设定夹取，非法值回落该轴缺省`() {
        val p = params(0.3f, 0.3f, 0.3f)
        assertEquals(1f, CandlelightTuning.withAxis(p, CandlelightAxis.WARMTH, 5f).warmth, eps)
        assertEquals(0f, CandlelightTuning.withAxis(p, CandlelightAxis.WARMTH, -5f).warmth, eps)
        assertEquals(
            CandlelightParams.DEFAULT_VIGNETTE,
            CandlelightTuning.withAxis(p, CandlelightAxis.VIGNETTE, Float.NaN).vignette,
            eps,
        )
        assertEquals(
            CandlelightParams.DEFAULT_BRIGHTNESS,
            CandlelightTuning.withAxis(p, CandlelightAxis.BRIGHTNESS, Float.POSITIVE_INFINITY).brightness,
            eps,
        )
    }

    @Test
    fun `裸串往返保留三参数与开关`() {
        listOf(
            params(0.6f, 0.5f, 0.5f),
            params(0.25f, 0.25f, 0.7f, 0.15f),
            params(0f, 1f, 1f, 0f),
            params(1f, 0f, 0f, 1f),
        ).forEach { original ->
            val decoded = CandlelightTuning.decode(CandlelightTuning.encode(original))
            assertEquals("decode 不能返回 null：${CandlelightTuning.encode(original)}", original, decoded)
        }
        // 关闭态也要往返成关闭态
        val off = CandlelightParams.disabled()
        assertEquals(off, CandlelightTuning.decode(CandlelightTuning.encode(off)))
    }

    @Test
    fun `裸串认不出返回 null，不伪装成已存过`() {
        assertNull(CandlelightTuning.decode(null))
        assertNull(CandlelightTuning.decode(""))
        assertNull(CandlelightTuning.decode("   "))
        assertNull(CandlelightTuning.decode("abc"))
        assertNull(CandlelightTuning.decode("zz=1"))
    }

    @Test
    fun `裸串容错：大写 分号 乱序 多余字段`() {
        val p = CandlelightTuning.decode("V800;W400-B700,g100") ?: error("decode 不应返回 null")
        assertEquals(0.7f, p.brightness, eps)
        assertEquals(0.4f, p.warmth, eps)
        assertEquals(0.8f, p.vignette, eps)
        assertEquals(0.1f, p.grain, eps)
        assertTrue(p.enabled)
        val disabled = CandlelightTuning.decode("e0,b600,w500,v500,g250")
            ?: error("关闭态裸串不应返回 null")
        assertFalse(disabled.enabled)
    }

    @Test
    fun `三档预设都在合法区间且互不相同`() {
        assertEquals(3, CandlelightTuning.PRESETS.size)
        CandlelightTuning.PRESETS.forEach { preset ->
            assertTrue(preset.name.isNotBlank())
            listOf(preset.params.brightness, preset.params.warmth, preset.params.vignette)
                .forEach { assertTrue("${preset.name} 参数越界：$it", it in 0f..1f) }
            assertTrue(preset.params.enabled)
        }
        // 钉死三档精确数值：预设漂移（有人改了数字）必须变红，不能只看"在 0..1 内"就绿。
        assertEquals(0.25f, CandlelightTuning.PRESETS[0].params.brightness, eps)
        assertEquals(0.70f, CandlelightTuning.PRESETS[0].params.vignette, eps)
        assertEquals(0.60f, CandlelightTuning.PRESETS[1].params.brightness, eps)
        assertEquals(0.50f, CandlelightTuning.PRESETS[1].params.warmth, eps)
        assertEquals(0.85f, CandlelightTuning.PRESETS[2].params.brightness, eps)
        assertEquals(0.40f, CandlelightTuning.PRESETS[2].params.grain, eps)
        assertNotEquals(CandlelightTuning.PRESETS[0].params, CandlelightTuning.PRESETS[1].params)
        assertNotEquals(CandlelightTuning.PRESETS[1].params, CandlelightTuning.PRESETS[2].params)
    }

    @Test
    fun `预设名解析未知回落标准档`() {
        val standard = CandlelightTuning.PRESETS[1].params
        assertEquals(standard, CandlelightTuning.presetOf("标准"))
        assertEquals(standard, CandlelightTuning.presetOf("不存在的档"))
        assertEquals(standard, CandlelightTuning.presetOf(null))
        assertEquals(CandlelightTuning.PRESETS[0].params, CandlelightTuning.presetOf(" 夜读 "))
        assertEquals(standard, CandlelightTuning.DEFAULT)
    }

    @Test
    fun `缺省档与旧写死常量同值，接线前后观感不跳变`() {
        val default = CandlelightTuning.DEFAULT
        assertEquals(CandlelightParams.DEFAULT_BRIGHTNESS, default.brightness, eps)
        assertEquals(CandlelightParams.DEFAULT_WARMTH, default.warmth, eps)
        assertEquals(CandlelightParams.DEFAULT_VIGNETTE, default.vignette, eps)
        assertEquals(CandlelightParams.DEFAULT_GRAIN, default.grain, eps)
    }

    @Test
    fun `部分合法串：缺轴用该轴缺省，完全认不出才 null`() {
        // 只给了亮度（千分口径：b700 = 700/1000 = 0.7）：其余轴落缺省（宽容口径，与"键缺失回落默认"一致），但 enabled 保持开
        val onlyBrightness = CandlelightTuning.decode("b700") ?: error("部分合法串不应返回 null")
        assertTrue(onlyBrightness.enabled)
        assertEquals(0.7f, onlyBrightness.brightness, eps)
        assertEquals(CandlelightParams.DEFAULT_WARMTH, onlyBrightness.warmth, eps)
        assertEquals(CandlelightParams.DEFAULT_VIGNETTE, onlyBrightness.vignette, eps)
        // 千分口径复核：b70 是 0.07，不是 0.7（曾把这里写成 0.7，属断言与编码口径不符）
        assertEquals(0.07f, CandlelightTuning.decode("b70")?.brightness ?: -1f, eps)
        // 只给了未知轴 / 无数字：认不出 → null（未知轴不得把"命中"置真，否则垃圾串会伪装成默认值）
        assertNull(CandlelightTuning.decode("x70"))
        assertNull(CandlelightTuning.decode("b"))
        assertNull(CandlelightTuning.decode("zzz999,qqq"))
    }

    @Test
    fun `参数自带关闭时门禁不复活（旧 e0 串 / 显式 disabled 都算关）`() {
        val offParams = CandlelightParams.disabled()
        // 主题带烛光，但参数是关的：必须保持关（曾经这里被强行 enabled=true 复活）
        assertFalse(CandlelightTuning.gate(offParams, candlelightOn = true, vignetteOn = true).enabled)
        assertFalse(
            CandlelightTuning.gateWithAmbience(
                offParams,
                candlelightOn = true,
                vignetteOn = true,
                ambience = CandlelightAmbience.FIXED,
                ambientLevel = 0.5f,
            ).enabled,
        )
        // 对照：参数开着、主题关着 → 仍是关（主题优先）
        val on = params(0.6f, 0.5f, 0.5f)
        assertFalse(CandlelightTuning.gate(on, candlelightOn = false, vignetteOn = true).enabled)
    }

    @Test
    fun `坏串族一律回落 null 且不抛异常`() {
        // 口径：千分非负整数（不支持负号与小数），分隔符 = , ; - |，只有认得的轴才算命中。
        // 这一条把「坏串矩阵」里不该被当成"用户选过默认值"的输入一次钉死。
        val garbage = listOf(
            "e", "w", "v", "g",                 // 单字符轴名无数字
            "b1000.5", "b1e3", "b 600", "b6 00", // 小数 / 科学计数 / 空格夹杂
            "b６００",                            // 全角数字
            "b600\nw500",                        // 内部换行不是分隔符
            ",,,,", "|", "-", ";",               // 纯分隔符
            "b9999999999",                       // 超 Int 上限，必须收口 null 而不是抛 NumberFormatException
            "x700,q800",                         // 未知轴带数字：不计命中
        )
        for (raw in garbage) {
            assertNull("应回落 null: $raw", CandlelightTuning.decode(raw))
        }
    }

    @Test
    fun `千分往返对非网格值有损但不超半格`() {
        // 千分整数编码必然有损：误差上界 = 半格 = 0.0005，舍入 tie 向 +∞。
        val cases = listOf(0.1234f, 0.0004f, 0.9999f, 0.5005f)
        for (v in cases) {
            val decoded = CandlelightTuning.decode(CandlelightTuning.encode(params(v, 0.5f, 0.5f)))
                ?: error("encode 产物必须可 decode")
            assertTrue("v=$v decoded=${decoded.brightness}", kotlin.math.abs(decoded.brightness - v) <= 0.0005f + eps)
        }
        // 具体方向：0.9999 向上靠到 1.0（不是 0.999）
        assertEquals(
            1f,
            CandlelightTuning.decode(CandlelightTuning.encode(params(0.9999f, 0.5f, 0.5f)))?.brightness ?: -1f,
            eps,
        )
    }

    @Test
    fun `关闭态串把三轴清零但保留暖度`() {
        // e0 串：enabled=false，且渲染相关三轴归零（disabled() 的语义），暖度保留用户原值。
        val off = CandlelightTuning.decode("e0,b600,w500,v500,g250") ?: error("关闭态串应可解析")
        assertFalse(off.enabled)
        assertEquals(0f, off.brightness, eps)
        assertEquals(0f, off.vignette, eps)
        assertEquals(0f, off.grain, eps)
        assertEquals(0.5f, off.warmth, eps)
    }

    /**
     * D74 的配套断言：类型不符的键经 `CandlelightStore.readPrefString` 会变成 null，
     * 但"全类型吞"（`toString()`）那一案会把 600 / true 之类的值当字符串递进 decode。
     * 这里钉住 decode 对这些形态一律落 null —— 即"最松的读法也不会解码成一套假参数"。
     */
    @Test
    fun `整数与布尔等类型残留的字符串形态也落 null`() {
        listOf("600", "true", "false", "0", "1", "[e1]", "{b=600}").forEach {
            assertNull("形态 $it 不应被当成参数串", CandlelightTuning.decode(it))
        }
    }
}
