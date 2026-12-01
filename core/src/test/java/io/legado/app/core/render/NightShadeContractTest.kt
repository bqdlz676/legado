package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 夜读护眼调光与色温曲线契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：正午最冷最亮、午夜最暖最暗；黎明 / 黄昏过渡段单调且相邻分钟无跳变；
 * 手动覆盖优先于自动剖面；手动色温越界夹取落 Clamped；日出晚于日落、色温区间倒置、
 * 时刻越界、调光档未知、亮度乘子 ≤0 各有显式边界态；蓝光削减随色温升高单调下降；
 * 同输入两次求解确定；非有限输入落 InsufficientData。
 */
class NightShadeContractTest {

    /** 基准日照：日出 06:00（360 分）、日落 18:00（1080 分）、正午 12:00（720 分）。 */
    private fun resolve(
        localMinute: Double,
        sunriseMinute: Double = 360.0,
        sunsetMinute: Double = 1080.0,
        mode: NightShadeContract.ShadeMode? = NightShadeContract.ShadeMode.AUTO,
        manual: NightShadeContract.ManualOverride? = null,
        floorTemperatureK: Double = NightShadeContract.Contract.MIN_COLOR_TEMP_K,
        ceilingTemperatureK: Double = NightShadeContract.Contract.MAX_COLOR_TEMP_K,
    ) = NightShadeContract.Contract.resolve(
        localMinute, sunriseMinute, sunsetMinute, mode, manual,
        floorTemperatureK, ceilingTemperatureK,
    )

    private fun requireResolved(outcome: NightShadeContract.NightShadeOutcome):
        NightShadeContract.NightShadeOutcome.Resolved {
        assertTrue("应求解成功，实得 $outcome",
            outcome is NightShadeContract.NightShadeOutcome.Resolved)
        return outcome as NightShadeContract.NightShadeOutcome.Resolved
    }

    /** 从 Resolved / Overridden / Clamped 取调光参数；InsufficientData 直接失败，保证断言打中目标。 */
    private fun shadeOf(outcome: NightShadeContract.NightShadeOutcome):
        NightShadeContract.NightShade {
        return when (outcome) {
            is NightShadeContract.NightShadeOutcome.Resolved -> outcome.shade
            is NightShadeContract.NightShadeOutcome.Overridden -> outcome.shade
            is NightShadeContract.NightShadeOutcome.Clamped -> outcome.shade
            else -> error("期望 Resolved / Overridden / Clamped，实得 $outcome")
        }
    }

    @Test
    fun `noon is coldest and brightest`() {
        // 正午主路径：6500K 最冷，亮度满档 1.00，蒙层最轻 0.05，蓝光削减最少 0.10。
        val shade = requireResolved(resolve(720.0)).shade
        assertEquals("正午色温 6500K", 6500.0, shade.colorTemperatureK, 1e-9)
        assertEquals("正午亮度乘子 1.00", 1.00, shade.brightnessMultiplier, 1e-9)
        assertEquals("正午蒙层不透明度 0.05", 0.05, shade.overlayOpacity, 1e-9)
        assertEquals("正午蓝光削减 0.10", 0.10, shade.blueLightReduction, 1e-9)
    }

    @Test
    fun `midnight is warmest and dimmest`() {
        // 午夜主路径：2200K 最暖，亮度 0.45，蒙层最盛 0.30，蓝光削减最多 0.80。
        val shade = requireResolved(resolve(30.0)).shade
        assertEquals("午夜色温 2200K", 2200.0, shade.colorTemperatureK, 1e-9)
        assertEquals("午夜亮度乘子 0.45", 0.45, shade.brightnessMultiplier, 1e-9)
        assertEquals("午夜蒙层不透明度 0.30", 0.30, shade.overlayOpacity, 1e-9)
        assertEquals("午夜蓝光削减 0.80", 0.80, shade.blueLightReduction, 1e-9)
    }

    @Test
    fun `dawn transition is smooth and monotonic`() {
        // 黎明半窗 315..405 分：色温单调回升，相邻分钟变化不超阈值；起手 2200K、收尾 4000K。
        var previous = shadeOf(resolve(315.0)).colorTemperatureK
        var maxStep = 0.0
        for (minute in 316..405) {
            val current = shadeOf(resolve(minute.toDouble())).colorTemperatureK
            assertTrue("黎明色温须单调回升，${minute - 1}→$minute：$previous → $current",
                current >= previous - 1e-9)
            maxStep = maxOf(maxStep, kotlin.math.abs(current - previous))
            previous = current
        }
        assertTrue("黎明相邻分钟色温变化 ≤ 35K，实得最大步长 $maxStep", maxStep <= 35.0)
        assertEquals("黎明起手暖端 2200K", 2200.0,
            shadeOf(resolve(315.0)).colorTemperatureK, 1e-9)
        assertEquals("黎明收尾清晨端 4000K", 4000.0,
            shadeOf(resolve(405.0)).colorTemperatureK, 1e-9)
    }

    @Test
    fun `dusk transition is smooth and monotonic`() {
        // 黄昏半窗 1035..1125 分：色温单调回落，相邻分钟变化不超阈值；起手 3600K、收尾 2200K。
        var previous = shadeOf(resolve(1035.0)).colorTemperatureK
        var maxStep = 0.0
        for (minute in 1036..1125) {
            val current = shadeOf(resolve(minute.toDouble())).colorTemperatureK
            assertTrue("黄昏色温须单调回落，${minute - 1}→$minute：$previous → $current",
                current <= previous + 1e-9)
            maxStep = maxOf(maxStep, kotlin.math.abs(current - previous))
            previous = current
        }
        assertTrue("黄昏相邻分钟色温变化 ≤ 35K，实得最大步长 $maxStep", maxStep <= 35.0)
        assertEquals("黄昏起手傍晚端 3600K", 3600.0,
            shadeOf(resolve(1035.0)).colorTemperatureK, 1e-9)
        assertEquals("黄昏收尾夜间端 2200K", 2200.0,
            shadeOf(resolve(1125.0)).colorTemperatureK, 1e-9)
    }

    @Test
    fun `manual override takes priority over auto profile`() {
        // 手动覆盖：正午自动基线 6500K，手动注入 3000K / 0.50 / 0.20 / 0.70，逐项取手动值。
        val outcome = resolve(720.0,
            mode = NightShadeContract.ShadeMode.MANUAL,
            manual = NightShadeContract.ManualOverride(
                colorTemperatureK = 3000.0,
                brightnessMultiplier = 0.50,
                overlayOpacity = 0.20,
                blueLightReduction = 0.70,
            ),
        )
        assertTrue("手动生效应落 Overridden",
            outcome is NightShadeContract.NightShadeOutcome.Overridden)
        val overridden = outcome as NightShadeContract.NightShadeOutcome.Overridden
        assertTrue("覆盖来源须标注 manual", overridden.source == "manual")
        assertEquals("手动色温 3000K", 3000.0, overridden.shade.colorTemperatureK, 1e-9)
        assertEquals("手动亮度乘子 0.50", 0.50, overridden.shade.brightnessMultiplier, 1e-9)
        assertEquals("手动蒙层不透明度 0.20", 0.20, overridden.shade.overlayOpacity, 1e-9)
        assertEquals("手动蓝光削减 0.70", 0.70, overridden.shade.blueLightReduction, 1e-9)
    }

    @Test
    fun `manual temperature outside range is clamped`() {
        // 手动色温越界：8000K 冷过上限压回 6500K，1500K 暖过下限压回 2200K，均落 Clamped。
        val tooCool = resolve(720.0,
            mode = NightShadeContract.ShadeMode.MANUAL,
            manual = NightShadeContract.ManualOverride(colorTemperatureK = 8000.0),
        )
        val tooWarm = resolve(720.0,
            mode = NightShadeContract.ShadeMode.MANUAL,
            manual = NightShadeContract.ManualOverride(colorTemperatureK = 1500.0),
        )
        assertTrue("冷过上限应落 Clamped",
            tooCool is NightShadeContract.NightShadeOutcome.Clamped)
        assertTrue("暖过下限应落 Clamped",
            tooWarm is NightShadeContract.NightShadeOutcome.Clamped)
        assertEquals("冷端压回上限 6500K", 6500.0,
            shadeOf(tooCool).colorTemperatureK, 1e-9)
        assertEquals("暖端压回下限 2200K", 2200.0,
            shadeOf(tooWarm).colorTemperatureK, 1e-9)
        assertTrue("理由须点明夹取",
            (tooCool as NightShadeContract.NightShadeOutcome.Clamped).reason.contains("夹"))
    }

    @Test
    fun `sunrise after sunset is rejected`() {
        // 日出晚于日落：360 日落 / 700 日出属非法日照，落 InsufficientData，不猜当天剖面。
        val outcome = resolve(600.0, sunriseMinute = 700.0, sunsetMinute = 360.0)
        assertTrue("日出晚于日落应落 InsufficientData",
            outcome is NightShadeContract.NightShadeOutcome.InsufficientData)
        assertTrue("理由须点明日出 / 日落",
            (outcome as NightShadeContract.NightShadeOutcome.InsufficientData).reason.contains("日出"))
    }

    @Test
    fun `inverted temperature range is rejected`() {
        // 色温区间倒置：下限 6000K 高于上限 3000K，落 InsufficientData，不就近截断。
        val outcome = resolve(720.0,
            floorTemperatureK = 6000.0, ceilingTemperatureK = 3000.0)
        assertTrue("区间倒置应落 InsufficientData",
            outcome is NightShadeContract.NightShadeOutcome.InsufficientData)
        assertTrue("理由须点明区间倒置",
            (outcome as NightShadeContract.NightShadeOutcome.InsufficientData).reason.contains("倒置"))
    }

    @Test
    fun `local minute outside day range is rejected`() {
        // 时刻越界：-1.0 与 1440.0 都不在 [0, 1440) 闭半开区间，落 InsufficientData。
        val beforeDawn = resolve(-1.0)
        val afterMidnight = resolve(1440.0)
        assertTrue("时刻 -1.0 越界",
            beforeDawn is NightShadeContract.NightShadeOutcome.InsufficientData)
        assertTrue("时刻 1440.0 越界",
            afterMidnight is NightShadeContract.NightShadeOutcome.InsufficientData)
        assertTrue("理由须点明时刻越界",
            (beforeDawn as NightShadeContract.NightShadeOutcome.InsufficientData).reason.contains("时刻"))
    }

    @Test
    fun `non positive manual brightness multiplier is rejected`() {
        // 亮度乘子下限：0.0 与负值都属规格外，落 InsufficientData，不夹取到正系数。
        val zero = resolve(720.0,
            mode = NightShadeContract.ShadeMode.MANUAL,
            manual = NightShadeContract.ManualOverride(brightnessMultiplier = 0.0),
        )
        val negative = resolve(720.0,
            mode = NightShadeContract.ShadeMode.MANUAL,
            manual = NightShadeContract.ManualOverride(brightnessMultiplier = -0.2),
        )
        assertTrue("乘子 0.0 应落 InsufficientData",
            zero is NightShadeContract.NightShadeOutcome.InsufficientData)
        assertTrue("乘子 -0.2 应落 InsufficientData",
            negative is NightShadeContract.NightShadeOutcome.InsufficientData)
        assertTrue("理由须点明乘子 ≤0",
            (zero as NightShadeContract.NightShadeOutcome.InsufficientData).reason.contains("≤0"))
    }

    @Test
    fun `blue light reduction decreases monotonically with temperature`() {
        // 蓝光削减随色温单调：夜 < 清晨 < 正午色温递增，蓝光削减须递减。
        val night = shadeOf(resolve(30.0))
        val morning = shadeOf(resolve(390.0))
        val noon = shadeOf(resolve(720.0))
        assertTrue("夜色温 ≤ 清晨色温", night.colorTemperatureK <= morning.colorTemperatureK)
        assertTrue("清晨色温 ≤ 正午色温", morning.colorTemperatureK <= noon.colorTemperatureK)
        assertTrue("夜蓝光削减 ≥ 清晨蓝光削减",
            night.blueLightReduction >= morning.blueLightReduction)
        assertTrue("清晨蓝光削减 ≥ 正午蓝光削减",
            morning.blueLightReduction >= noon.blueLightReduction)
    }

    @Test
    fun `repeated calls with same input are deterministic`() {
        // 确定性：纯函数同输入两次求解，参数集逐项相等，不夹带随机 / 时序 / 平台状态。
        val first = requireResolved(resolve(200.0, mode = NightShadeContract.ShadeMode.AUTO))
        val second = requireResolved(resolve(200.0, mode = NightShadeContract.ShadeMode.AUTO))
        assertEquals("两次求解调光参数集相等", first.shade, second.shade)
    }

    @Test
    fun `adjacent samples across the day have no temperature jump`() {
        // 全天 1 分钟步长扫描：相邻采样点色温步长 ≤ 35K，黎明 / 黄昏缓动段不得出现跳变。
        var previous = shadeOf(resolve(0.0)).colorTemperatureK
        var maxStep = 0.0
        for (minute in 1..1439) {
            val current = shadeOf(resolve(minute.toDouble())).colorTemperatureK
            maxStep = maxOf(maxStep, kotlin.math.abs(current - previous))
            previous = current
        }
        assertTrue("全天相邻分钟色温步长 ≤ 35K，实得最大步长 $maxStep", maxStep <= 35.0)
    }

    @Test
    fun `non finite inputs yield insufficient data`() {
        // 非有限：NaN / ±Infinity 参与计算无意义，落 InsufficientData，不兜底。
        val nanMinute = resolve(Double.NaN)
        val infSunrise = resolve(720.0, sunriseMinute = Double.POSITIVE_INFINITY)
        val nanManual = resolve(720.0,
            mode = NightShadeContract.ShadeMode.MANUAL,
            manual = NightShadeContract.ManualOverride(colorTemperatureK = Double.NaN),
        )
        assertTrue("时刻 NaN 应未定",
            nanMinute is NightShadeContract.NightShadeOutcome.InsufficientData)
        assertTrue("日出 Inf 应未定",
            infSunrise is NightShadeContract.NightShadeOutcome.InsufficientData)
        assertTrue("手动色温 NaN 应未定",
            nanManual is NightShadeContract.NightShadeOutcome.InsufficientData)
    }

    @Test
    fun `unknown shade mode yields insufficient data`() {
        // 调光档未知：null 落 InsufficientData，不猜自动或手动。
        val outcome = resolve(720.0, mode = null)
        assertTrue("调光档未知应落 InsufficientData",
            outcome is NightShadeContract.NightShadeOutcome.InsufficientData)
        assertTrue("理由须点明调光档",
            (outcome as NightShadeContract.NightShadeOutcome.InsufficientData).reason.contains("档"))
    }
}
