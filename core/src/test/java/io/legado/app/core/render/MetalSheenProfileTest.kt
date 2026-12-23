package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs

/**
 * 铜镜鎏金表面反光口径单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：拉丝高光沿丝纹方向拉长、轴比大于正圆；菲涅尔掠射增亮、正视角边缘弱；
 * 反射对齐度决定镜面峰值；粗糙度越高反光越弱；锈斑抬升有效粗糙度并衰减高光；
 * 铜绿 / 铁锈 / 鎏金三档基调分表；零向量光源落 InsufficientData；材质未知 / 视角越界 /
 * 粗糙度越界 / 锈斑越界落 Degraded；非有限值落 InsufficientData；同输入两次求解逐项相等。
 */
class MetalSheenProfileTest {

    private fun resolve(
        light: MetalSheenProfileContract.Vec3D =
            MetalSheenProfileContract.Vec3D(-1.0, -1.0, 1.0),
        viewTiltRad: Double = 0.0,
        roughness: Double = 0.2,
        rustRatio: Double = 0.0,
        metal: MetalSheenProfileContract.MetalKind? =
            MetalSheenProfileContract.MetalKind.GILDED_GOLD,
        grainAngleRad: Double = 0.0,
    ): MetalSheenProfileContract.MetalSheenOutcome = MetalSheenProfile.resolve(
        light,
        viewTiltRad,
        roughness,
        rustRatio,
        metal,
        grainAngleRad,
    )

    private fun requireSheened(
        outcome: MetalSheenProfileContract.MetalSheenOutcome,
    ): MetalSheenProfileContract.MetalSheenOutcome.Sheened {
        assertTrue("应求解成功，实得 $outcome",
            outcome is MetalSheenProfileContract.MetalSheenOutcome.Sheened)
        return outcome as MetalSheenProfileContract.MetalSheenOutcome.Sheened
    }

    private fun requirePatina(
        outcome: MetalSheenProfileContract.MetalSheenOutcome,
    ): MetalSheenProfileContract.MetalSheenOutcome.Patina {
        assertTrue("应落氧化锈斑态，实得 $outcome",
            outcome is MetalSheenProfileContract.MetalSheenOutcome.Patina)
        return outcome as MetalSheenProfileContract.MetalSheenOutcome.Patina
    }

    @Test
    fun `anisotropic highlight stretches along grain direction`() {
        // 各向异性：鎏金丝纹 45°，高光椭圆沿丝纹方向拉长，轴比大于正圆 1.0，方向角回纹丝纹角。
        val grain = PI / 4.0
        val sheened = requireSheened(resolve(grainAngleRad = grain))
        val sample = sheened.sample
        assertTrue("拉丝高光轴比应大于正圆 1.0：${sample.axisRatio}", sample.axisRatio > 1.0)
        assertEquals("高光椭圆长轴方向角应回纹丝纹角", grain, sample.grainAngleRad, 1e-9)
    }

    @Test
    fun `fresnel brightens glancing edge`() {
        // 菲涅尔边缘增亮：同一材质，掠射 60° 的边缘增亮系数高于正面 0°；视线越斜越反光。
        val frontal = requireSheened(resolve(viewTiltRad = 0.0)).sample
        val glancing = requireSheened(resolve(viewTiltRad = PI / 3.0)).sample
        assertTrue("掠射菲涅尔应高于正面：${glancing.fresnel} > ${frontal.fresnel}",
            glancing.fresnel > frontal.fresnel)
    }

    @Test
    fun `frontal view reflects weakly when light off reflection`() {
        // 正视角弱反光：光源对齐掠射反射方向时，正面反射对齐失配、反光弱，掠射对齐正、反光强。
        val glancingLight = MetalSheenProfileContract.Vec3D(0.866, 0.0, -0.5)
        val frontal = requireSheened(resolve(light = glancingLight, viewTiltRad = 0.0)).sample
        val glancing = requireSheened(resolve(light = glancingLight, viewTiltRad = PI / 3.0)).sample
        assertTrue("正面反光应弱于掠射：${frontal.reflectance} ≤ ${glancing.reflectance}",
            frontal.reflectance <= glancing.reflectance + 1e-9)
        assertTrue("正面对齐度应低于掠射", frontal.alignment < glancing.alignment)
    }

    @Test
    fun `base color ambient mix stays in range`() {
        // 基色 / 环境混合比例：闭区间 [0,1]；粗糙度升高混入环境的比例随之升高。
        val EPS = 1e-9
        val ROUGH_LOW = 0.1
        val ROUGH_HIGH = 0.6
        val low = requireSheened(resolve(roughness = ROUGH_LOW)).sample
        val high = requireSheened(resolve(roughness = ROUGH_HIGH)).sample
        assertTrue("环境混合比例须在 [0,1]：${low.ambientMix}",
            low.ambientMix in 0.0..1.0 && high.ambientMix in 0.0..1.0)
        assertTrue("越糙环境混入越多：${high.ambientMix} > ${low.ambientMix}",
            high.ambientMix > low.ambientMix + EPS)
    }

    @Test
    fun `oxidation lifts effective roughness`() {
        // 氧化粗糙提升：锈斑比例达阈值落 Patina，有效粗糙度高于名义粗糙度，抬升量与锈斑成正比。
        val patina = requirePatina(resolve(roughness = 0.2, rustRatio = 0.4))
        val sample = patina.sample
        assertTrue("氧化后有效粗糙度应高于名义粗糙度：${sample.effectiveRoughness} > " +
            "${sample.nominalRoughness}", sample.effectiveRoughness > sample.nominalRoughness)
        assertEquals("回传锈斑比例", 0.4, patina.rust, 1e-9)
    }

    @Test
    fun `rust attenuates highlight`() {
        // 锈斑高光衰减：同粗糙度 / 材质 / 光照，锈斑面反光强度低于净金属面。
        // 夹具光取反射方向 (0,0,-1)，对齐度为 1，粗糙度 / 锈斑衰减因子才参与镜面峰值；
        // 默认斜光对齐度被截到 0，两侧反光恒为 0，无法观测衰减方向。
        val EPS = 1e-9
        val aligned = MetalSheenProfileContract.Vec3D(0.0, 0.0, -1.0)
        val clean = requireSheened(resolve(light = aligned, roughness = 0.2, rustRatio = 0.0)).sample
        val rusty = requirePatina(resolve(light = aligned, roughness = 0.2, rustRatio = 0.4)).sample
        assertTrue("锈斑面反光应低于净金属面：${rusty.reflectance} < ${clean.reflectance}",
            rusty.reflectance < clean.reflectance - EPS)
    }

    @Test
    fun `three material presets carry distinct profiles`() {
        // 三种材质预设：铜绿 / 铁锈 / 鎏金基调分表，镜面峰值鎏金 > 铜绿 > 铁锈，基色增益不得相同。
        val gold = requireSheened(
            resolve(metal = MetalSheenProfileContract.MetalKind.GILDED_GOLD),
        )
        val verdigris = requireSheened(
            resolve(metal = MetalSheenProfileContract.MetalKind.VERDIGRIS),
        )
        val rust = requireSheened(
            resolve(metal = MetalSheenProfileContract.MetalKind.IRON_RUST),
        )
        assertTrue("鎏金镜面峰值应高于铜绿：${gold.gloss.basePeak} > ${verdigris.gloss.basePeak}",
            gold.gloss.basePeak > verdigris.gloss.basePeak)
        assertTrue("铜绿镜面峰值应高于铁锈：${verdigris.gloss.basePeak} > ${rust.gloss.basePeak}",
            verdigris.gloss.basePeak > rust.gloss.basePeak)
        assertTrue("三档基色增益不得共用一套",
            gold.sample.tint != verdigris.sample.tint && verdigris.sample.tint != rust.sample.tint && gold.sample.tint != rust.sample.tint)
    }

    @Test
    fun `reflection alignment drives highlight position`() {
        // 反射高光位置：正视角反射向量居中，高光归一化位置落在水平 / 垂直双居中；对齐度在 [0,1]。
        val sample = requireSheened(resolve(viewTiltRad = 0.0)).sample
        assertEquals("正面高光水平居中", 0.5, sample.highlightX, 1e-9)
        assertEquals("正面高光垂直居中", 0.5, sample.highlightY, 1e-9)
        assertTrue("反射对齐度须在 [0,1]：${sample.alignment}",
            sample.alignment in 0.0..1.0)
        assertTrue("反射夹角为非负弧度：${sample.alignmentAngleRad}",
            sample.alignmentAngleRad >= 0.0)
    }

    @Test
    fun `reflectance decreases monotonically with roughness`() {
        // 粗糙度单调：0.1 与 0.6 均在抹平阈值以下，后者反光强度必须更低，环境混入更高。
        // 夹具光取反射方向 (0,0,-1)，对齐度为 1，粗糙度损失因子才参与镜面峰值；
        // 默认斜光对齐度被截到 0，两侧反光恒为 0，无法观测单调递减方向。
        val EPS = 1e-9
        val ROUGH_LOW = 0.1
        val ROUGH_HIGH = 0.6
        val aligned = MetalSheenProfileContract.Vec3D(0.0, 0.0, -1.0)
        val low = requireSheened(resolve(light = aligned, roughness = ROUGH_LOW)).sample
        val high = requireSheened(resolve(light = aligned, roughness = ROUGH_HIGH)).sample
        assertTrue("粗糙度 $ROUGH_HIGH 反光应低于 $ROUGH_LOW：${high.reflectance} < ${low.reflectance}",
            high.reflectance < low.reflectance - EPS)
    }

    @Test
    fun `unknown material is rejected as degraded`() {
        // 材质未知：null 不猜铜绿 / 铁锈 / 鎏金兜底，落 Degraded，回传样本为空。
        val outcome = resolve(metal = null)
        assertTrue("材质未知应落 Degraded",
            outcome is MetalSheenProfileContract.MetalSheenOutcome.Degraded)
        val degraded = outcome as MetalSheenProfileContract.MetalSheenOutcome.Degraded
        assertTrue("未知材质不回传样本", degraded.sample == null)
        assertTrue("理由须点明材质", degraded.reason.contains("材质"))
    }

    @Test
    fun `zero light vector is rejected as insufficient data`() {
        // 光源零向量：无有效入射方向，落 InsufficientData，不归入 Degraded。
        val outcome = resolve(light = MetalSheenProfileContract.Vec3D(0.0, 0.0, 0.0))
        assertTrue("零向量应落 InsufficientData",
            outcome is MetalSheenProfileContract.MetalSheenOutcome.InsufficientData)
        val insufficient = outcome as MetalSheenProfileContract.MetalSheenOutcome.InsufficientData
        assertTrue("理由须点明零向量", insufficient.reason.contains("零向量"))
    }

    @Test
    fun `rust ratio out of range is rejected`() {
        // 锈斑比例越界：1.2 超上限、−0.1 低于下限，均落 Degraded，不就近夹取到端点。
        val tooHigh = resolve(rustRatio = 1.2)
        val tooLow = resolve(rustRatio = -0.1)
        assertTrue("锈斑超上限应落 Degraded",
            tooHigh is MetalSheenProfileContract.MetalSheenOutcome.Degraded)
        assertTrue("锈斑低于下限应落 Degraded",
            tooLow is MetalSheenProfileContract.MetalSheenOutcome.Degraded)
        val rejected = tooHigh as MetalSheenProfileContract.MetalSheenOutcome.Degraded
        assertTrue("理由须点明锈斑比例", rejected.reason.contains("锈斑"))
    }

    @Test
    fun `view tilt out of range is rejected`() {
        // 视角越界：+70° 超出 ±60° 口径，落 Degraded，不就近夹取到端点。
        val outcome = resolve(viewTiltRad = PI * 70.0 / 180.0)
        assertTrue("视角越界应落 Degraded",
            outcome is MetalSheenProfileContract.MetalSheenOutcome.Degraded)
        val rejected = outcome as MetalSheenProfileContract.MetalSheenOutcome.Degraded
        assertTrue("理由须点明视角", rejected.reason.contains("视角"))
    }

    @Test
    fun `roughness out of range is rejected`() {
        // 粗糙度越界：1.2 超上限、−0.1 低于下限，均落 Degraded，不夹取。
        val tooHigh = resolve(roughness = 1.2)
        val tooLow = resolve(roughness = -0.1)
        assertTrue("粗糙度超上限应落 Degraded",
            tooHigh is MetalSheenProfileContract.MetalSheenOutcome.Degraded)
        assertTrue("粗糙度低于下限应落 Degraded",
            tooLow is MetalSheenProfileContract.MetalSheenOutcome.Degraded)
    }

    @Test
    fun `non finite input yields insufficient data`() {
        // 非有限：NaN / ±Infinity 参与推演无意义，落 InsufficientData，不抛运行时异常。
        val nanRoughness = resolve(roughness = Double.NaN)
        val infTilt = resolve(viewTiltRad = Double.POSITIVE_INFINITY)
        assertTrue("粗糙度 NaN 应落 InsufficientData",
            nanRoughness is MetalSheenProfileContract.MetalSheenOutcome.InsufficientData)
        assertTrue("倾角 +Infinity 应落 InsufficientData",
            infTilt is MetalSheenProfileContract.MetalSheenOutcome.InsufficientData)
    }

    @Test
    fun `high effective roughness degrades mirror`() {
        // 高粗糙度：名义 0.95 已过抹平阈值，落 Degraded，基础采样仍回传，不静默删除金属层。
        val outcome = resolve(roughness = 0.95, rustRatio = 0.0)
        assertTrue("高粗糙度应落 Degraded",
            outcome is MetalSheenProfileContract.MetalSheenOutcome.Degraded)
        val degraded = outcome as MetalSheenProfileContract.MetalSheenOutcome.Degraded
        assertTrue("抹平态仍回传基础采样", degraded.sample != null)
    }

    @Test
    fun `repeated resolve is deterministic`() {
        // 确定性：纯函数同输入两次求解，采样快照与材质基调逐项相等。
        val first = requireSheened(
            resolve(roughness = 0.35, rustRatio = 0.1, grainAngleRad = PI / 6.0),
        )
        val second = requireSheened(
            resolve(roughness = 0.35, rustRatio = 0.1, grainAngleRad = PI / 6.0),
        )
        assertEquals("两次求解采样快照逐项相等", first.sample, second.sample)
        assertEquals("两次求解材质基调逐项相等", first.gloss, second.gloss)
    }

    @Test
    fun `grain angle wraps around full circle`() {
        // 丝纹方向角不做越界拒绝：超过 2π 按周向归约到 [0, 2π)，方向语义不变。
        val TWO_PI = 2.0 * PI
        val sample = requireSheened(resolve(grainAngleRad = TWO_PI + PI / 3.0)).sample
        assertTrue("归约后方向角落在 [0, 2π)：${sample.grainAngleRad}",
            sample.grainAngleRad in 0.0..TWO_PI)
        assertEquals("归约后方向角等于 π/3", PI / 3.0, sample.grainAngleRad, 1e-9)
    }

    @Test
    fun `angle between reflection and light stays geometric`() {
        // 反射夹角：对齐度余弦与夹角互为反余弦口径，夹角 ∈ [0, π]，不出现负角度或超平角。
        val sample = requireSheened(resolve()).sample
        assertTrue("反射夹角须 ∈ [0, π]：${sample.alignmentAngleRad}",
            sample.alignmentAngleRad in 0.0..PI)
        assertTrue("对齐度与夹角单调对应：对齐越高夹角越小",
            abs(sample.alignment - Math.cos(sample.alignmentAngleRad)) < 1e-9)
    }
}
