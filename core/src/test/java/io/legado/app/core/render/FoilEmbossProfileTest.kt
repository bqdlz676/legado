package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

/**
 * 封面烫金压印光效内核单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：正面视角高光居中、侧视高光沿光向偏移；粗糙度越高高光扩散越宽；凸起左亮右暗、
 * 凹陷反转为右亮左暗；绢底色偏柔化、暗底暖金压蓝；扫光序列进度与高光位置单调推进；
 * 零向量 / 倾角越界 / 粗糙度越界 / 色偏负系数 / 采样 0 / 枚举未知各有独立边界态；
 * 高粗糙度落 Flattened 且两侧增益差归零；同输入两次求解逐项相等。
 */
class FoilEmbossProfileTest {

    private fun profile(
        light: FoilEmbossProfileContract.LightDirection =
            FoilEmbossProfileContract.LightDirection(-1.0, -1.0),
        viewTiltRad: Double = 0.0,
        roughness: Double = 0.2,
        tintCoefficient: Double = 0.1,
        base: FoilEmbossProfileContract.BaseMaterial? =
            FoilEmbossProfileContract.BaseMaterial.DARK_BACKING,
        relief: FoilEmbossProfileContract.ReliefForm? =
            FoilEmbossProfileContract.ReliefForm.RAISED,
        sampleCount: Int = 5,
    ) = FoilEmbossProfile.profile(
        light,
        viewTiltRad,
        roughness,
        tintCoefficient,
        base,
        relief,
        sampleCount,
    )

    private fun requireProfiled(
        outcome: FoilEmbossProfileContract.FoilEmbossOutcome,
    ): FoilEmbossProfileContract.FoilEmbossOutcome.Profiled {
        assertTrue("应求解成功，实得 $outcome",
            outcome is FoilEmbossProfileContract.FoilEmbossOutcome.Profiled)
        return outcome as FoilEmbossProfileContract.FoilEmbossOutcome.Profiled
    }

    @Test
    fun `frontal view centers highlight`() {
        // 正面视角：倾角 0，高光落在水平 / 垂直双居中位置，无偏移。
        val sampled = requireProfiled(profile(viewTiltRad = 0.0))
        val surface = sampled.foil.surface
        assertEquals("正面高光水平居中", 0.5, surface.highlightX, 1e-9)
        assertEquals("正面高光垂直居中", 0.5, surface.highlightY, 1e-9)
    }

    @Test
    fun `side view shifts highlight off center`() {
        // 侧视：倾角 30°，高光沿光向单位分量偏移，水平位置偏离居中 0.5。
        val sampled = requireProfiled(profile(viewTiltRad = PI / 6.0))
        val surface = sampled.foil.surface
        assertTrue("侧视高光水平位置应偏离居中",
            kotlin.math.abs(surface.highlightX - 0.5) > 0.01)
        assertTrue("侧视高光垂直位置应偏离居中",
            kotlin.math.abs(surface.highlightY - 0.5) > 0.01)
    }

    @Test
    fun `rougher foil spreads highlight wider`() {
        // 粗糙度增则扩散：0.2 与 0.6 均在压平阈值以下，后者高光扩散半径必须更大。
        val EPS = 1e-9
        val ROUGH_LOW = 0.2
        val ROUGH_HIGH = 0.6
        val low = requireProfiled(profile(roughness = ROUGH_LOW)).foil.surface
        val high = requireProfiled(profile(roughness = ROUGH_HIGH)).foil.surface
        assertTrue("粗糙度 $ROUGH_HIGH 扩散半径应大于 $ROUGH_LOW：${high.spread} > ${low.spread}",
            high.spread > low.spread + EPS)
    }

    @Test
    fun `raised relief lights left shadows right`() {
        // 凸起阳文：亮侧为左、暗侧为右，亮侧增益高于暗侧。
        val sampled = requireProfiled(profile(relief = FoilEmbossProfileContract.ReliefForm.RAISED))
        val relief = sampled.foil.relief
        assertEquals("凸起亮侧为左", FoilEmbossProfileContract.Side.LEFT, relief.litSide)
        assertEquals("凸起暗侧为右", FoilEmbossProfileContract.Side.RIGHT, relief.shadowSide)
        assertTrue("凸起亮侧增益高于暗侧", relief.litRatio > relief.shadowRatio)
    }

    @Test
    fun `recessed relief reverses lit side`() {
        // 凹陷阴文：与凸起相反，亮侧为右、暗侧为左，明暗左右反转。
        val sampled = requireProfiled(profile(relief = FoilEmbossProfileContract.ReliefForm.RECESSED))
        val relief = sampled.foil.relief
        assertEquals("凹陷亮侧反转为右", FoilEmbossProfileContract.Side.RIGHT, relief.litSide)
        assertEquals("凹陷暗侧反转为左", FoilEmbossProfileContract.Side.LEFT, relief.shadowSide)
        assertTrue("凹陷亮侧增益高于暗侧", relief.litRatio > relief.shadowRatio)
    }

    @Test
    fun `silk backing tint keeps blue channel higher`() {
        // 绢底：漫反射柔化，蓝通道保留高于暗底；两底材色偏不得共用一套通道增益。
        val silk = requireProfiled(
            profile(base = FoilEmbossProfileContract.BaseMaterial.SILK_BACKING),
        ).foil.surface.tint
        val dark = requireProfiled(
            profile(base = FoilEmbossProfileContract.BaseMaterial.DARK_BACKING),
        ).foil.surface.tint
        assertTrue("绢底蓝通道应高于暗底蓝通道：${silk.blue} > ${dark.blue}",
            silk.blue > dark.blue)
        assertTrue("绢底与暗底色偏不得相同", silk != dark)
    }

    @Test
    fun `dark backing tint deepens warm gold`() {
        // 暗底：暖金加深，红通道增益高于被压低的蓝通道。
        val dark = requireProfiled(
            profile(base = FoilEmbossProfileContract.BaseMaterial.DARK_BACKING),
        ).foil.surface.tint
        assertTrue("暗底红通道高于蓝通道（暖金压蓝）：${dark.red} > ${dark.blue}",
            dark.red > dark.blue)
    }

    @Test
    fun `sweep samples progress monotonically`() {
        // 扫光序列：进度与高光横向位置逐拍非递减，半正弦强度起 / 收为 0、中段达峰。
        val sampled = requireProfiled(profile(sampleCount = 5))
        val samples = sampled.samples
        assertEquals("采样点数与入口一致", 5, samples.size)
        for (i in 1 until samples.size) {
            assertTrue("进度第 ${i - 1} 拍 ≤ 第 $i 拍：${samples[i - 1].progress} → ${samples[i].progress}",
                samples[i - 1].progress <= samples[i].progress + 1e-9)
            assertTrue("高光位置第 ${i - 1} 拍 ≤ 第 $i 拍：" +
                "${samples[i - 1].highlightX} → ${samples[i].highlightX}",
                samples[i - 1].highlightX <= samples[i].highlightX + 1e-9)
        }
        assertEquals("首拍强度起幅为 0", 0.0, samples.first().strength, 1e-9)
        assertEquals("末拍强度收幅为 0", 0.0, samples.last().strength, 1e-9)
        assertTrue("中段强度达峰高于首尾", samples[2].strength > samples.first().strength)
    }

    @Test
    fun `zero light direction is rejected as insufficient data`() {
        // 光方向零向量：无有效入射方向，落 InsufficientData，不归入 Unsupported。
        val outcome = profile(light = FoilEmbossProfileContract.LightDirection(0.0, 0.0))
        assertTrue("零向量应落 InsufficientData",
            outcome is FoilEmbossProfileContract.FoilEmbossOutcome.InsufficientData)
        val insufficient = outcome as FoilEmbossProfileContract.FoilEmbossOutcome.InsufficientData
        assertTrue("理由须点明零向量", insufficient.reason.contains("零向量"))
    }

    @Test
    fun `out of range tilt is rejected`() {
        // 倾角越界：+70° 超出 ±60° 口径，落 Unsupported，不就近夹取到端点。
        val outcome = profile(viewTiltRad = PI * 70.0 / 180.0)
        assertTrue("倾角越界应落 Unsupported",
            outcome is FoilEmbossProfileContract.FoilEmbossOutcome.Unsupported)
        val rejected = outcome as FoilEmbossProfileContract.FoilEmbossOutcome.Unsupported
        assertTrue("理由须点明倾角", rejected.reason.contains("倾角"))
    }

    @Test
    fun `out of range roughness is rejected`() {
        // 粗糙度越界：1.2 超上限、−0.1 低于下限，均落 Unsupported，不夹取。
        val tooHigh = profile(roughness = 1.2)
        val tooLow = profile(roughness = -0.1)
        assertTrue("粗糙度超上限应落 Unsupported",
            tooHigh is FoilEmbossProfileContract.FoilEmbossOutcome.Unsupported)
        assertTrue("粗糙度低于下限应落 Unsupported",
            tooLow is FoilEmbossProfileContract.FoilEmbossOutcome.Unsupported)
    }

    @Test
    fun `zero sample count is rejected`() {
        // 采样点 0：无法构成扫光序列，落 Unsupported，不静默按单点兜底。
        val outcome = profile(sampleCount = 0)
        assertTrue("采样 0 应落 Unsupported",
            outcome is FoilEmbossProfileContract.FoilEmbossOutcome.Unsupported)
        val rejected = outcome as FoilEmbossProfileContract.FoilEmbossOutcome.Unsupported
        assertTrue("理由须点明采样点数", rejected.reason.contains("采样点"))
    }

    @Test
    fun `negative tint coefficient is rejected`() {
        // 色偏系数为负：会反向压暗通道，落 Unsupported，不按 0 兜底。
        val outcome = profile(tintCoefficient = -0.2)
        assertTrue("负色偏系数应落 Unsupported",
            outcome is FoilEmbossProfileContract.FoilEmbossOutcome.Unsupported)
        val rejected = outcome as FoilEmbossProfileContract.FoilEmbossOutcome.Unsupported
        assertTrue("理由须点明色偏系数", rejected.reason.contains("色偏系数"))
    }

    @Test
    fun `unknown base and relief are rejected`() {
        // 枚举未知：底材 / 形态为 null 不猜默认，落 Unsupported，交上层补枚举后重算。
        val noBase = profile(base = null)
        val noRelief = profile(relief = null)
        assertTrue("底材未知应落 Unsupported",
            noBase is FoilEmbossProfileContract.FoilEmbossOutcome.Unsupported)
        assertTrue("形态未知应落 Unsupported",
            noRelief is FoilEmbossProfileContract.FoilEmbossOutcome.Unsupported)
    }

    @Test
    fun `non finite input yields insufficient data`() {
        // 非有限：NaN / ±Infinity 参与推演无意义，落 InsufficientData，不抛运行时异常。
        val nanRoughness = profile(roughness = Double.NaN)
        val infTilt = profile(viewTiltRad = Double.POSITIVE_INFINITY)
        assertTrue("粗糙度 NaN 应落 InsufficientData",
            nanRoughness is FoilEmbossProfileContract.FoilEmbossOutcome.InsufficientData)
        assertTrue("倾角 +Infinity 应落 InsufficientData",
            infTilt is FoilEmbossProfileContract.FoilEmbossOutcome.InsufficientData)
    }

    @Test
    fun `high roughness flattens relief contrast`() {
        // 高粗糙度：≥ 压平阈值落 Flattened，基础材质仍回传，亮暗两侧增益差归零。
        val outcome = profile(roughness = 0.95)
        assertTrue("高粗糙度应落 Flattened",
            outcome is FoilEmbossProfileContract.FoilEmbossOutcome.Flattened)
        val flattened = outcome as FoilEmbossProfileContract.FoilEmbossOutcome.Flattened
        val foil = assertNotNull(flattened.foil)
        val relief = foil.relief
        assertEquals("压平态亮暗两侧增益相等", relief.litRatio, relief.shadowRatio, 1e-9)
    }

    @Test
    fun `repeated profile is deterministic`() {
        // 确定性：纯函数同输入两次求解，材质快照、压印分界与采样序列逐项相等。
        val first = requireProfiled(profile(roughness = 0.35, sampleCount = 6))
        val second = requireProfiled(profile(roughness = 0.35, sampleCount = 6))
        assertEquals("两次求解材质快照逐项相等", first.foil.surface, second.foil.surface)
        assertEquals("两次求解压印分界逐项相等", first.foil.relief, second.foil.relief)
        assertEquals("两次求解采样序列逐项相等", first.samples, second.samples)
    }
}
