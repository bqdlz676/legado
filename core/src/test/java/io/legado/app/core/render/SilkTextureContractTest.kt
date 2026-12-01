package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 绢帛底纹与墨渍噪点平铺参数契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：标准档平铺成立；高密度屏单元边长取整到整像素；缩放档摊薄墨渍尺寸 / 密度 /
 * 数量；同种子散布可复现、异种子不同；接缝首尾对齐；密度越界夹取而非拒入；单元 0、
 * 缩放 0、非整数种子、边界偏移非零、非有限值各有独立边界态；低档减层并标 degraded；
 * 透光基调随档位单调；墨渍数量不超上限；同输入两次求解确定。
 */
class SilkTextureContractTest {

    private fun resolve(
        logicalTileSizeDp: Double = 32.0,
        density: Double = 2.0,
        seed: Number? = 42,
        zoomScale: Double = 1.0,
        noiseDensity: Double = 0.6,
        overlayGain: Double = 1.0,
        tier: SilkTextureContract.CapabilityTier? = SilkTextureContract.CapabilityTier.HIGH,
        seamOffsetPx: Int = 0,
    ) = SilkTextureContract.Contract.resolve(
        logicalTileSizeDp,
        density,
        seed,
        zoomScale,
        noiseDensity,
        overlayGain,
        tier,
        seamOffsetPx,
    )

    private fun requireResolved(outcome: SilkTextureContract.SilkOutcome):
        SilkTextureContract.SilkOutcome.Resolved {
        assertTrue("应求解成功，实得 $outcome",
            outcome is SilkTextureContract.SilkOutcome.Resolved)
        return outcome as SilkTextureContract.SilkOutcome.Resolved
    }

    @Test
    fun `standard tier resolves seamless silk tile`() {
        // 高档主路径：32dp × 密度 2.0 = 64px 整边长，3 层噪点，不标 degraded，散布非空。
        val resolved = requireResolved(resolve())
        val tile = resolved.tile
        val noise = resolved.noise
        assertEquals("单元物理边长 64px", 64, tile.physicalSizePx)
        assertEquals("接缝偏移为 0（首尾对齐）", 0, tile.seamOffsetPx)
        assertEquals("高档噪点 3 层", 3, noise.noiseLayers)
        assertTrue("高档不标 degraded", !resolved.degraded)
        assertTrue("散布列表非空", noise.speckles.isNotEmpty())
        assertTrue("透光强度落在 [0, 1]", tile.overlayStrength in 0.0..1.0)
    }

    @Test
    fun `high density screen rounds tile to whole pixels`() {
        // 高密度屏：20.0dp × 3.5 密度 = 70.0px，取整后必须是整物理像素，不残留亚像素。
        val resolved = requireResolved(
            resolve(logicalTileSizeDp = 20.0, density = 3.5),
        )
        assertEquals("高密度屏取整边长 70px", 70, resolved.tile.physicalSizePx)
        assertTrue("取整边长为正整数", resolved.tile.physicalSizePx > 0)
    }

    @Test
    fun `zoom scale thins blot ratios density and count`() {
        // 缩放档变化：放大 2.0 档后墨渍尺寸比例、单元内密度、数量上限都被摊薄。
        val baseline = requireResolved(resolve(zoomScale = 1.0))
        val zoomed = requireResolved(resolve(zoomScale = 2.0))
        assertTrue("放大后墨渍最小比例更小",
            zoomed.noise.blotMinRatio < baseline.noise.blotMinRatio)
        assertTrue("放大后墨渍最大比例更小",
            zoomed.noise.blotMaxRatio < baseline.noise.blotMaxRatio)
        assertTrue("放大后单元内密度更低",
            zoomed.noise.noiseDensity < baseline.noise.noiseDensity)
        assertTrue("放大后数量上限更少",
            zoomed.noise.blotCountCap < baseline.noise.blotCountCap)
    }

    @Test
    fun `same seed reproduces identical speckle distribution`() {
        // 种子可复现：同一种子两次求解，散布列表逐项相等（坐标 / 半径比例全一致）。
        val first = requireResolved(resolve(seed = 7))
        val second = requireResolved(resolve(seed = 7))
        assertEquals("两次求解噪点参数集相等", first.noise, second.noise)
        assertEquals("两次散布列表逐项相等", first.noise.speckles, second.noise.speckles)
    }

    @Test
    fun `different seeds produce different speckle sets`() {
        // 异种子不同：换种子后散布列表不得全等，至少一个斑点坐标 / 半径不同。
        val first = requireResolved(resolve(seed = 7))
        val second = requireResolved(resolve(seed = 99))
        assertTrue("异种子散布列表不全等", first.noise.speckles != second.noise.speckles)
    }

    @Test
    fun `tile edges align head to tail at zero seam offset`() {
        // 边界首尾对齐：接缝偏移 0 时单元左右 / 上下边缘像素逐位对齐，边长为正整像素。
        val resolved = requireResolved(resolve(seamOffsetPx = 0))
        assertEquals("接缝偏移为 0", 0, resolved.tile.seamOffsetPx)
        assertTrue("对齐边长为正整数", resolved.tile.physicalSizePx >= 1)
    }

    @Test
    fun `density out of range is clamped not rejected`() {
        // 密度越界夹取：6.0 超出上界 4.0，落 Clamped 而非 Unsupported；边长按夹取密度算。
        val outcome = resolve(density = 6.0)
        assertTrue("密度越界应落 Clamped", outcome is SilkTextureContract.SilkOutcome.Clamped)
        val clamped = outcome as SilkTextureContract.SilkOutcome.Clamped
        assertEquals("按夹取密度 4.0 算边长 128px", 128, clamped.tile.physicalSizePx)
        assertTrue("理由须点明密度夹取", clamped.reason.contains("密度"))
    }

    @Test
    fun `zero tile size is rejected`() {
        // 单元 0 拒绝：逻辑边长 0 无法构成平铺单元，落 Unsupported，不夹取到最小边长。
        val outcome = resolve(logicalTileSizeDp = 0.0)
        assertTrue("单元尺寸 0 应落 Unsupported",
            outcome is SilkTextureContract.SilkOutcome.Unsupported)
        val unsupported = outcome as SilkTextureContract.SilkOutcome.Unsupported
        assertTrue("理由须点明单元尺寸", unsupported.reason.contains("尺寸"))
    }

    @Test
    fun `zero zoom scale is rejected`() {
        // 缩放 0 拒绝：分母为零无法摊薄墨渍，落 Unsupported，不静默按 1.0 档兜底。
        val outcome = resolve(zoomScale = 0.0)
        assertTrue("缩放档 0 应落 Unsupported",
            outcome is SilkTextureContract.SilkOutcome.Unsupported)
        val unsupported = outcome as SilkTextureContract.SilkOutcome.Unsupported
        assertTrue("理由须点明缩放档", unsupported.reason.contains("缩放"))
    }

    @Test
    fun `low tier degrades with fewer noise layers`() {
        // 低端降级：低档只留 1 层底噪，显式标 degraded，但底纹与墨渍仍保留。
        val resolved = requireResolved(
            resolve(tier = SilkTextureContract.CapabilityTier.LOW),
        )
        assertEquals("低档噪点 1 层", 1, resolved.noise.noiseLayers)
        assertTrue("低档必须标 degraded", resolved.degraded)
        assertTrue("降级后仍保留墨渍散布", resolved.noise.speckles.isNotEmpty())
    }

    @Test
    fun `overlay strength base is monotonic across tiers`() {
        // 透光强度单调：增益同为 1.0 时，基调 低 ≤ 中 ≤ 高；低档不取消绢帛层。
        val low = requireResolved(resolve(tier = SilkTextureContract.CapabilityTier.LOW))
        val medium = requireResolved(resolve(tier = SilkTextureContract.CapabilityTier.MEDIUM))
        val high = requireResolved(resolve(tier = SilkTextureContract.CapabilityTier.HIGH))
        assertTrue("透光强度 低 ≤ 中", low.tile.overlayStrength <= medium.tile.overlayStrength)
        assertTrue("透光强度 中 ≤ 高", medium.tile.overlayStrength <= high.tile.overlayStrength)
        assertTrue("低档透光强度大于 0（未取消底纹）", low.tile.overlayStrength > 0.0)
    }

    @Test
    fun `speckle count never exceeds cap`() {
        // 墨渍数量上限：散布列表长度等于数量上限，且不超过绝对上限；放大档上限随之下降。
        val resolved = requireResolved(resolve())
        assertEquals("散布列表长度等于数量上限",
            resolved.noise.blotCountCap, resolved.noise.speckles.size)
        assertTrue("数量不超过绝对上限",
            resolved.noise.blotCountCap <= SilkTextureContract.Contract.MAX_SPECKLE_CAP)
    }

    @Test
    fun `repeated resolution is deterministic`() {
        // 确定性：纯函数同输入两次求解，单元、噪点参数与 degraded 标记逐项相等。
        val first = requireResolved(resolve())
        val second = requireResolved(resolve())
        assertEquals("两次求解单元参数相等", first.tile, second.tile)
        assertEquals("两次求解噪点参数相等", first.noise, second.noise)
        assertEquals("两次求解 degraded 标记一致", first.degraded, second.degraded)
    }

    @Test
    fun `non integer seed is rejected`() {
        // 种子非整数：42.5 无法派生长整型确定性序列，落 Unsupported，不取整后兜底。
        val outcome = resolve(seed = 42.5)
        assertTrue("非整数种子应落 Unsupported",
            outcome is SilkTextureContract.SilkOutcome.Unsupported)
        val unsupported = outcome as SilkTextureContract.SilkOutcome.Unsupported
        assertTrue("理由须点明种子非整数", unsupported.reason.contains("非整数"))
    }

    @Test
    fun `null seed is rejected`() {
        // 种子缺失：null 不猜默认种子，落 Unsupported，交上层补种子后重算。
        val outcome = resolve(seed = null)
        assertTrue("缺失种子应落 Unsupported",
            outcome is SilkTextureContract.SilkOutcome.Unsupported)
    }

    @Test
    fun `non finite inputs yield insufficient data`() {
        // 非有限输入：NaN / ±Infinity 参与尺寸密度计算无意义，落 InsufficientData。
        val nanDensity = resolve(density = Double.NaN)
        val infZoom = resolve(zoomScale = Double.POSITIVE_INFINITY)
        val nanDensityNoise = resolve(noiseDensity = Double.NaN)
        assertTrue("密度 NaN 应未定", nanDensity is SilkTextureContract.SilkOutcome.InsufficientData)
        assertTrue("缩放 Inf 应未定", infZoom is SilkTextureContract.SilkOutcome.InsufficientData)
        assertTrue("噪点密度 NaN 应未定",
            nanDensityNoise is SilkTextureContract.SilkOutcome.InsufficientData)
    }

    @Test
    fun `misaligned boundary offset is rejected`() {
        // 边界不对齐：接缝偏移非零即首尾像素未对齐，平铺必现缝隙，落 Unsupported。
        val outcome = resolve(seamOffsetPx = 3)
        assertTrue("边界偏移非零应落 Unsupported",
            outcome is SilkTextureContract.SilkOutcome.Unsupported)
        val unsupported = outcome as SilkTextureContract.SilkOutcome.Unsupported
        assertTrue("理由须点明边界不对齐", unsupported.reason.contains("边界不对齐"))
    }

    @Test
    fun `noise density and gain outside range are clamped`() {
        // 越界夹取（非密度项）：噪点密度 1.5、增益 -0.2 夹取到区间端点，落 Clamped。
        val outcome = resolve(noiseDensity = 1.5, overlayGain = -0.2)
        assertTrue("密度值 / 增益越界应落 Clamped",
            outcome is SilkTextureContract.SilkOutcome.Clamped)
        val clamped = outcome as SilkTextureContract.SilkOutcome.Clamped
        assertTrue("理由须点明噪点密度夹取", clamped.reason.contains("噪点密度"))
        assertTrue("理由须点明增益夹取", clamped.reason.contains("增益"))
        assertTrue("夹取后透光强度落在 [0, 1]", clamped.tile.overlayStrength in 0.0..1.0)
    }
}
