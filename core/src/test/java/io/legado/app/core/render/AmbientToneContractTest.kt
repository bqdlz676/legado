package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 护眼 / 夜间色温与暖金辉光契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：四时段剖面各自成立；跟随系统取剖面、手动取注入值；夜间闸亮度上限随环境
 * 反比收紧；冷度上限保护压回 6500K；低端档关辉光标 degraded；亮度 0 / 1 边界可求解；
 * 非有限落 InsufficientData；时段 / 用户档 / 能力档未知、系数 0、暖过下限各有边界态；
 * 辉光随时段单调；同输入两次求解确定。
 */
class AmbientToneContractTest {

    private fun resolve(
        ambientBrightness: Double,
        timeOfDay: AmbientToneContract.TimeOfDay? = AmbientToneContract.TimeOfDay.DAY,
        mode: AmbientToneContract.UserMode? = AmbientToneContract.UserMode.FOLLOW_SYSTEM,
        deviceTier: AmbientToneContract.DeviceTier? = AmbientToneContract.DeviceTier.STANDARD,
        manualColorTemperatureK: Double? = null,
        manualBrightnessCoefficient: Double? = null,
    ) = AmbientToneContract.Contract.resolve(
        ambientBrightness, timeOfDay, mode, deviceTier,
        manualColorTemperatureK, manualBrightnessCoefficient,
    )

    private fun requireResolved(outcome: AmbientToneContract.AmbientToneOutcome):
        AmbientToneContract.AmbientToneOutcome.Resolved {
        assertTrue("应求解成功，实得 $outcome",
            outcome is AmbientToneContract.AmbientToneOutcome.Resolved)
        return outcome as AmbientToneContract.AmbientToneOutcome.Resolved
    }

    /** 从 Resolved / Clamped 取色调；其余两态直接失败，保证断言能打中目标。 */
    private fun toneOf(outcome: AmbientToneContract.AmbientToneOutcome):
        AmbientToneContract.AmbientTone {
        when (outcome) {
            is AmbientToneContract.AmbientToneOutcome.Resolved -> return outcome.tone
            is AmbientToneContract.AmbientToneOutcome.Clamped -> return outcome.tone
            else -> error("期望 Resolved 或 Clamped，实得 $outcome")
        }
    }

    @Test
    fun `morning profile resolves warm transition tone`() {
        // 晨主路径：4200K / 亮度 0.85 / 辉光 0.12·8.0dp，标准档不标 degraded。
        val tone = requireResolved(resolve(0.5, AmbientToneContract.TimeOfDay.MORNING)).tone
        assertEquals("晨色温 4200K", 4200.0, tone.colorTemperatureK, 1e-9)
        assertEquals("晨亮度系数 0.85", 0.85, tone.brightnessCoefficient, 1e-9)
        assertEquals("晨辉光强度 0.12", 0.12, tone.glow.strength, 1e-9)
        assertEquals("晨辉光半径 8.0dp", 8.0, tone.glow.radiusDp, 1e-9)
    }

    @Test
    fun `day profile resolves neutral bright tone`() {
        // 昼主路径：5600K 中性，亮度满档 1.00，对比 +0.10，辉光最轻。
        val tone = requireResolved(resolve(0.5, AmbientToneContract.TimeOfDay.DAY)).tone
        assertEquals("昼色温 5600K", 5600.0, tone.colorTemperatureK, 1e-9)
        assertEquals("昼亮度系数 1.00", 1.00, tone.brightnessCoefficient, 1e-9)
        assertEquals("昼对比微调 +0.10", 0.10, tone.contrastFineTune, 1e-9)
        assertEquals("昼辉光强度 0.06", 0.06, tone.glow.strength, 1e-9)
    }

    @Test
    fun `dusk profile resolves warm glow tone`() {
        // 暮主路径：3400K 转暖，亮度 0.70，辉光抬到 0.24·10.0dp。
        val tone = requireResolved(resolve(0.5, AmbientToneContract.TimeOfDay.DUSK)).tone
        assertEquals("暮色温 3400K", 3400.0, tone.colorTemperatureK, 1e-9)
        assertEquals("暮亮度系数 0.70", 0.70, tone.brightnessCoefficient, 1e-9)
        assertEquals("暮辉光强度 0.24", 0.24, tone.glow.strength, 1e-9)
    }

    @Test
    fun `night profile resolves warmest dimmest tone`() {
        // 夜主路径：2700K 最暖，亮度 0.45，辉光最盛 0.30·12.0dp；环境 0.5 闸上限 0.50。
        val tone = requireResolved(resolve(0.5, AmbientToneContract.TimeOfDay.NIGHT)).tone
        assertEquals("夜色温 2700K", 2700.0, tone.colorTemperatureK, 1e-9)
        assertEquals("夜亮度系数 0.45", 0.45, tone.brightnessCoefficient, 1e-9)
        assertEquals("夜辉光强度 0.30", 0.30, tone.glow.strength, 1e-9)
        assertEquals("夜辉光半径 12.0dp", 12.0, tone.glow.radiusDp, 1e-9)
    }

    @Test
    fun `follow system mode applies time of day profile`() {
        // 跟随系统：色温 / 亮度 / 对比全部取昼剖面，不夹带手动偏好。
        val tone = requireResolved(
            resolve(0.9, AmbientToneContract.TimeOfDay.DAY,
                AmbientToneContract.UserMode.FOLLOW_SYSTEM),
        ).tone
        assertEquals("跟随系统色温取剖面 5600K", 5600.0, tone.colorTemperatureK, 1e-9)
        assertEquals("跟随系统亮度取剖面 1.00", 1.00, tone.brightnessCoefficient, 1e-9)
        assertEquals("跟随系统对比取剖面 +0.10", 0.10, tone.contrastFineTune, 1e-9)
    }

    @Test
    fun `manual mode applies manual color temperature and brightness`() {
        // 手动档：色温与亮度取注入值，对比仍归昼剖面 +0.10。
        val tone = requireResolved(
            resolve(0.5, AmbientToneContract.TimeOfDay.DAY,
                AmbientToneContract.UserMode.MANUAL,
                manualColorTemperatureK = 3000.0, manualBrightnessCoefficient = 0.60),
        ).tone
        assertEquals("手动色温 3000K", 3000.0, tone.colorTemperatureK, 1e-9)
        assertEquals("手动亮度系数 0.60", 0.60, tone.brightnessCoefficient, 1e-9)
        assertEquals("对比微调仍取昼剖面 +0.10", 0.10, tone.contrastFineTune, 1e-9)
    }

    @Test
    fun `night glare ceiling is inverse to ambient brightness`() {
        // 夜间闸：环境越亮上限越低（反比）。暗夜上限 0.60 不压 0.45；亮环境上限 0.40，
        // 把 0.45 压回 0.40，落 Clamped 带理由。
        val darkRoom = toneOf(resolve(0.0, AmbientToneContract.TimeOfDay.NIGHT))
        val brightRoom = resolve(1.0, AmbientToneContract.TimeOfDay.NIGHT)
        assertTrue("亮环境夜间应触夜间闸上限",
            brightRoom is AmbientToneContract.AmbientToneOutcome.Clamped)
        val brightTone = toneOf(brightRoom)
        assertTrue("夜间亮度上限随环境反比：亮环境 ≤ 暗环境",
            brightTone.brightnessCoefficient < darkRoom.brightnessCoefficient)
        assertEquals("暗环境保留剖面亮度 0.45", 0.45, darkRoom.brightnessCoefficient, 1e-9)
        assertEquals("亮环境压回反比上限 0.40", 0.40, brightTone.brightnessCoefficient, 1e-9)
        assertTrue("理由须点明夜间闸",
            (brightRoom as AmbientToneContract.AmbientToneOutcome.Clamped).reason.contains("夜间"))
    }

    @Test
    fun `cold ceiling protects against overly cool manual temperature`() {
        // 色温冷度上限：手动 8000K 冷过 6500K，压回上限并落 Clamped。
        val outcome = resolve(0.5, AmbientToneContract.TimeOfDay.DAY,
            AmbientToneContract.UserMode.MANUAL, manualColorTemperatureK = 8000.0)
        assertTrue("冷过阈值应落 Clamped",
            outcome is AmbientToneContract.AmbientToneOutcome.Clamped)
        val clamped = outcome as AmbientToneContract.AmbientToneOutcome.Clamped
        assertEquals("色温压回冷度上限 6500K",
            AmbientToneContract.Contract.MAX_COLOR_TEMP_K,
            clamped.tone.colorTemperatureK, 1e-9)
        assertTrue("理由须点明冷度保护", clamped.reason.contains("冷"))
    }

    @Test
    fun `low tier degrades glow off and marks degraded`() {
        // 低端降级：辉光归零、标 degraded；色温 / 亮度照常求解不砍功能。
        val resolved = requireResolved(
            resolve(0.5, AmbientToneContract.TimeOfDay.NIGHT,
                deviceTier = AmbientToneContract.DeviceTier.LOW),
        )
        val tone = resolved.tone
        assertTrue("低端档必须标 degraded", resolved.degraded)
        assertEquals("低端档辉光强度关闭", 0.0, tone.glow.strength, 1e-9)
        assertEquals("低端档辉光半径关闭", 0.0, tone.glow.radiusDp, 1e-9)
        assertTrue("低端档亮度系数仍为正", tone.brightnessCoefficient > 0.0)
        assertEquals("低端档色温仍取夜剖面 2700K", 2700.0, tone.colorTemperatureK, 1e-9)
    }

    @Test
    fun `ambient brightness zero boundary resolves`() {
        // 边界亮度 0.0（暗夜）：合法闭区间端点，必须可求解成功。
        val resolved = requireResolved(resolve(0.0, AmbientToneContract.TimeOfDay.DAY))
        assertTrue("暗夜环境亮度可求解", resolved.tone.brightnessCoefficient in 0.0..1.0)
    }

    @Test
    fun `ambient brightness one boundary resolves`() {
        // 边界亮度 1.0（强光）：合法闭区间端点，必须可求解成功。
        val resolved = requireResolved(resolve(1.0, AmbientToneContract.TimeOfDay.DAY))
        assertTrue("强光环境亮度可求解", resolved.tone.brightnessCoefficient in 0.0..1.0)
    }

    @Test
    fun `non finite inputs yield insufficient data`() {
        // 非有限：NaN / ±Infinity 参与计算无意义，落 InsufficientData，不兜底。
        val nanAmbient = resolve(Double.NaN, AmbientToneContract.TimeOfDay.DAY)
        val infAmbient = resolve(Double.POSITIVE_INFINITY, AmbientToneContract.TimeOfDay.DAY)
        val nanManualK = resolve(0.5, AmbientToneContract.TimeOfDay.DAY,
            AmbientToneContract.UserMode.MANUAL, manualColorTemperatureK = Double.NaN)
        assertTrue("环境亮度 NaN 应未定",
            nanAmbient is AmbientToneContract.AmbientToneOutcome.InsufficientData)
        assertTrue("环境亮度 Inf 应未定",
            infAmbient is AmbientToneContract.AmbientToneOutcome.InsufficientData)
        assertTrue("手动色温 NaN 应未定",
            nanManualK is AmbientToneContract.AmbientToneOutcome.InsufficientData)
    }

    @Test
    fun `unknown period yields unsupported`() {
        // 时段未知：null 落 Unsupported，不猜最近时段。
        val outcome = resolve(0.5, timeOfDay = null)
        assertTrue("时段未知应落 Unsupported",
            outcome is AmbientToneContract.AmbientToneOutcome.Unsupported)
        assertTrue("理由须说明时段未知",
            (outcome as AmbientToneContract.AmbientToneOutcome.Unsupported).reason.contains("时段"))
    }

    @Test
    fun `unknown user mode yields unsupported`() {
        // 用户档未知：null 落 Unsupported，不猜跟随或手动。
        val outcome = resolve(0.5, mode = null)
        assertTrue("用户档未知应落 Unsupported",
            outcome is AmbientToneContract.AmbientToneOutcome.Unsupported)
        assertTrue("理由须说明用户档未知",
            (outcome as AmbientToneContract.AmbientToneOutcome.Unsupported).reason.contains("档"))
    }

    @Test
    fun `unknown device tier yields unsupported`() {
        // 能力档未知：null 落 Unsupported，不猜标准或低端。
        val outcome = resolve(0.5, deviceTier = null)
        assertTrue("能力档未知应落 Unsupported",
            outcome is AmbientToneContract.AmbientToneOutcome.Unsupported)
        assertTrue("理由须说明能力档未知",
            (outcome as AmbientToneContract.AmbientToneOutcome.Unsupported).reason.contains("能力档"))
    }

    @Test
    fun `non positive manual brightness coefficient yields unsupported`() {
        // 系数 ≤0：0.0 与负值都属规格外，落 Unsupported，不夹取到正系数。
        val zero = resolve(0.5, AmbientToneContract.TimeOfDay.DAY,
            AmbientToneContract.UserMode.MANUAL, manualColorTemperatureK = 3000.0,
            manualBrightnessCoefficient = 0.0)
        val negative = resolve(0.5, AmbientToneContract.TimeOfDay.DAY,
            AmbientToneContract.UserMode.MANUAL, manualColorTemperatureK = 3000.0,
            manualBrightnessCoefficient = -0.2)
        assertTrue("系数 0.0 应落 Unsupported",
            zero is AmbientToneContract.AmbientToneOutcome.Unsupported)
        assertTrue("系数 -0.2 应落 Unsupported",
            negative is AmbientToneContract.AmbientToneOutcome.Unsupported)
        assertTrue("理由须点明系数 ≤0",
            (zero as AmbientToneContract.AmbientToneOutcome.Unsupported).reason.contains("≤0"))
    }

    @Test
    fun `glow strength is monotonic across periods`() {
        // 辉光随时段单调：昼 ≤ 晨 ≤ 暮 ≤ 夜；标准档全量，环境固定以排除闸干扰。
        val day = requireResolved(resolve(0.5, AmbientToneContract.TimeOfDay.DAY)).tone
        val morning = requireResolved(resolve(0.5, AmbientToneContract.TimeOfDay.MORNING)).tone
        val dusk = requireResolved(resolve(0.5, AmbientToneContract.TimeOfDay.DUSK)).tone
        val night = requireResolved(resolve(0.5, AmbientToneContract.TimeOfDay.NIGHT)).tone
        assertTrue("辉光强度 昼 ≤ 晨", day.glow.strength <= morning.glow.strength)
        assertTrue("辉光强度 晨 ≤ 暮", morning.glow.strength <= dusk.glow.strength)
        assertTrue("辉光强度 暮 ≤ 夜", dusk.glow.strength <= night.glow.strength)
        assertTrue("辉光半径 昼 ≤ 晨", day.glow.radiusDp <= morning.glow.radiusDp)
        assertTrue("辉光半径 晨 ≤ 暮", morning.glow.radiusDp <= dusk.glow.radiusDp)
        assertTrue("辉光半径 暮 ≤ 夜", dusk.glow.radiusDp <= night.glow.radiusDp)
    }

    @Test
    fun `repeated calls with same input are deterministic`() {
        // 确定性：纯函数同输入两次求解，参数集与降级标记逐项相等，不夹带随机 / 时序。
        val first = requireResolved(
            resolve(0.5, AmbientToneContract.TimeOfDay.NIGHT,
                AmbientToneContract.UserMode.FOLLOW_SYSTEM, AmbientToneContract.DeviceTier.STANDARD))
        val second = requireResolved(
            resolve(0.5, AmbientToneContract.TimeOfDay.NIGHT,
                AmbientToneContract.UserMode.FOLLOW_SYSTEM, AmbientToneContract.DeviceTier.STANDARD))
        assertEquals("两次求解色调参数集相等", first.tone, second.tone)
        assertEquals("两次求解 degraded 标记一致", first.degraded, second.degraded)
    }

    @Test
    fun `manual temperature warmer than floor yields unsupported`() {
        // 暖过下限：1500K 偏橙失真，落 Unsupported，不压回 2000K 兜底。
        val outcome = resolve(0.5, AmbientToneContract.TimeOfDay.DAY,
            AmbientToneContract.UserMode.MANUAL, manualColorTemperatureK = 1500.0)
        assertTrue("暖过下限应落 Unsupported",
            outcome is AmbientToneContract.AmbientToneOutcome.Unsupported)
        assertTrue("理由须点明暖度过低",
            (outcome as AmbientToneContract.AmbientToneOutcome.Unsupported).reason.contains("暖"))
    }

    @Test
    fun `ambient brightness outside zero one range yields unsupported`() {
        // 亮度越界：有限值但超出 [0, 1] 落 Unsupported，不夹取到端点。
        val overOne = resolve(1.2, AmbientToneContract.TimeOfDay.DAY)
        val underZero = resolve(-0.3, AmbientToneContract.TimeOfDay.DAY)
        assertTrue("环境亮度 1.2 越界",
            overOne is AmbientToneContract.AmbientToneOutcome.Unsupported)
        assertTrue("环境亮度 -0.3 越界",
            underZero is AmbientToneContract.AmbientToneOutcome.Unsupported)
    }
}
