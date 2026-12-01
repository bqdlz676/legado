package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 纸面纤维与颗粒噪声场契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：同种子逐位复现、异种子出不同场；两条通道落在 [0,1]；fbm 多倍频成形；
 * 纤维按方向场拉长；三材质剖面互不相同；瓦片栅格行列正确；周期取模边缘无缝；
 * 衰减系数影响高层倍频；瓦片 0、种子缺失 / 非整数、材质未知、倍频 ≤ 0、空列表各有
 * 显式拒入分支；非有限坐标落 InsufficientData；自由场样例与输入点一一对应。
 */
class PaperNoiseTextureTest {

    private val material = PaperNoiseTextureContract.MaterialPreset.RICE_PAPER

    /** 5×5 规则采样点，覆盖瓦片周期内的整数格域；两通道统计都在这张点表上做。 */
    private fun samplePoints(): List<PaperNoiseTextureContract.Point2D> =
        List(25) { i ->
            PaperNoiseTextureContract.Point2D(
                x = (i % 5).toDouble(),
                y = (i / 5).toDouble(),
            )
        }

    private fun generate(
        points: List<PaperNoiseTextureContract.Point2D> = samplePoints(),
        material: PaperNoiseTextureContract.MaterialPreset? = this.material,
        seed: Number? = 42,
        octaves: Int = 4,
        decay: Double = 0.5,
        tileSize: Int = 16,
    ): PaperNoiseTextureContract.PaperNoiseOutcome =
        PaperNoiseTextureContract.Contract.samplePoints(
            points, material, seed, octaves, decay, tileSize,
        )

    private fun requireSampled(outcome: PaperNoiseTextureContract.PaperNoiseOutcome):
        PaperNoiseTextureContract.PaperField {
        assertTrue("应采样成功，实得 $outcome",
            outcome is PaperNoiseTextureContract.PaperNoiseOutcome.Sampled)
        return (outcome as PaperNoiseTextureContract.PaperNoiseOutcome.Sampled).field
    }

    private fun requireDegraded(outcome: PaperNoiseTextureContract.PaperNoiseOutcome):
        PaperNoiseTextureContract.PaperNoiseOutcome.Degraded {
        assertTrue("应落 Degraded 边界态，实得 $outcome",
            outcome is PaperNoiseTextureContract.PaperNoiseOutcome.Degraded)
        val degraded = outcome as PaperNoiseTextureContract.PaperNoiseOutcome.Degraded
        assertTrue("Degraded 必须带可读理由", degraded.reason.isNotBlank())
        return degraded
    }

    private fun meanIntensity(field: PaperNoiseTextureContract.PaperField): Double =
        field.samples.map { it.intensity }.average()

    private fun meanFiber(field: PaperNoiseTextureContract.PaperField): Double =
        field.samples.map { it.fiber }.average()

    private fun fiberAmplitude(field: PaperNoiseTextureContract.PaperField): Double =
        field.samples.map { it.fiber }.let { it.max() - it.min() }

    @Test
    fun `same seed reproduces bitwise identical field`() {
        // 确定性主路径：同一种子两次生成，样例列表逐项相等（坐标 / 强度 / 纤维逐位）。
        val first = requireSampled(generate())
        val second = requireSampled(generate())
        assertEquals("两次生成样例数一致", first.samples.size, second.samples.size)
        assertEquals("同种子两次生成逐位相同", first.samples, second.samples)
    }

    @Test
    fun `different seed produces different field`() {
        // 异种子场必须不同：若完全相同说明哈希没吃种子，退化成常数场。
        val base = requireSampled(generate(seed = 42))
        val other = requireSampled(generate(seed = 137))
        val anyDiff = base.samples.zip(other.samples)
            .any { (a, b) -> a.intensity != b.intensity || a.fiber != b.fiber }
        assertTrue("异种子至少有一条样例通道不同", anyDiff)
    }

    @Test
    fun `intensity channel stays within unit range`() {
        // 强度通道归一化口径：所有样例闭区间 [0,1]，不越界到负值或大于 1。
        val field = requireSampled(generate())
        assertTrue("强度通道全部落在 [0,1]",
            field.samples.all { it.intensity in 0.0..1.0 })
    }

    @Test
    fun `fiber channel stays within unit range`() {
        // 纤维通道同样归一化到 [0,1]；方向拉伸与权重收窄都不得越界。
        val field = requireSampled(generate())
        assertTrue("纤维通道全部落在 [0,1]",
            field.samples.all { it.fiber in 0.0..1.0 })
    }

    @Test
    fun `fbm multiple octaves shape the field`() {
        // 多倍频叠加：1 层与 4 层倍频出样不得相同；层数改变会引入高层细节起伏。
        val single = requireSampled(generate(octaves = 1))
        val layered = requireSampled(generate(octaves = 4))
        val anyDiff = single.samples.zip(layered.samples)
            .any { (a, b) -> a.intensity != b.intensity }
        assertTrue("倍频层数改变后强度场发生变化", anyDiff)
    }

    @Test
    fun `fiber direction stretches along grain orientation`() {
        // 方向场拉长：竹纸帘纹纤维振幅应大于绢帛经纬（绢帛纤维权重低、起伏更平）。
        val bamboo = requireSampled(generate(material = PaperNoiseTextureContract.MaterialPreset.BAMBOO_PAPER))
        val silk = requireSampled(generate(material = PaperNoiseTextureContract.MaterialPreset.SILK))
        assertTrue("竹纸纤维起伏大于绢帛",
            fiberAmplitude(bamboo) > fiberAmplitude(silk))
    }

    @Test
    fun `three material presets produce distinct profiles`() {
        // 三材质预设差异：同点表 / 同种种下，两两之间至少一条通道均值不同。
        val rice = requireSampled(generate(material = PaperNoiseTextureContract.MaterialPreset.RICE_PAPER))
        val bamboo = requireSampled(generate(material = PaperNoiseTextureContract.MaterialPreset.BAMBOO_PAPER))
        val silk = requireSampled(generate(material = PaperNoiseTextureContract.MaterialPreset.SILK))
        fun distinct(a: PaperNoiseTextureContract.PaperField, b: PaperNoiseTextureContract.PaperField): Boolean =
            meanIntensity(a) != meanIntensity(b) || meanFiber(a) != meanFiber(b)
        assertTrue("宣纸与竹纸剖面不同", distinct(rice, bamboo))
        assertTrue("宣纸与绢帛剖面不同", distinct(rice, silk))
        assertTrue("竹纸与绢帛剖面不同", distinct(bamboo, silk))
    }

    @Test
    fun `seamless tile grid size matches requested edge`() {
        // 瓦片分块：边长 N 的栅格样例总数 = N×N，行优先排列。
        val outcome = PaperNoiseTextureContract.Contract.buildTile(
            gridSize = 4,
            material = material,
            seed = 42,
        )
        assertTrue("应生成无缝瓦片，实得 $outcome",
            outcome is PaperNoiseTextureContract.PaperNoiseOutcome.Seamless)
        val tile = (outcome as PaperNoiseTextureContract.PaperNoiseOutcome.Seamless).tile
        assertEquals("瓦片边长 4", 4, tile.size)
        assertEquals("样例总数 = 4×4", 16, tile.samples.size)
    }

    @Test
    fun `tile edges join without seam under period wrap`() {
        // 边缘无缝：格点坐标按周期取模哈希，x=0 与 x=一个周期整间距处取值逐位相等。
        val period = 8
        val edgePoints = listOf(
            PaperNoiseTextureContract.Point2D(0.0, 2.0),
            PaperNoiseTextureContract.Point2D(period.toDouble(), 2.0),
        )
        val field = requireSampled(generate(points = edgePoints, tileSize = period))
        assertEquals("周期两端强度逐位相等",
            field.samples[0].intensity, field.samples[1].intensity, 0.0)
        assertEquals("周期两端纤维逐位相等",
            field.samples[0].fiber, field.samples[1].fiber, 0.0)
    }

    @Test
    fun `decay shapes high octave contribution`() {
        // 倍频衰减：强衰减（0.2）与弱衰减（0.95）下高层倍频权重不同，出样场不同。
        val strongDecay = 0.2
        val weakDecay = 0.95
        val low = requireSampled(generate(decay = strongDecay))
        val high = requireSampled(generate(decay = weakDecay))
        val anyDiff = low.samples.zip(high.samples)
            .any { (a, b) -> a.intensity != b.intensity }
        assertTrue("衰减系数改变后强度场发生变化", anyDiff)
    }

    @Test
    fun `tile size zero is rejected explicitly`() {
        // 瓦片尺寸 ≤ 0 显式拒入：取模周期不存在，不按 1 兜底。
        val outcome = generate(tileSize = 0)
        val degraded = requireDegraded(outcome)
        assertTrue("拒入占位场样例为空", degraded.field.samples.isEmpty())
        assertTrue("理由指向瓦片尺寸", degraded.reason.contains("瓦片"))
    }

    @Test
    fun `illegal seed is rejected explicitly`() {
        // 种子缺失与非整数两条分支都拒入：null 不猜默认种子，小数不窄化取整。
        val missing = requireDegraded(generate(seed = null))
        assertTrue("理由指向种子缺失", missing.reason.contains("种子"))
        val fractional = requireDegraded(generate(seed = 42.5))
        assertTrue("理由指向种子非整数", fractional.reason.contains("非整数"))
    }

    @Test
    fun `unknown material is rejected explicitly`() {
        // 材质未知不猜最近材质，交上层显式传入预设枚举。
        val degraded = requireDegraded(generate(material = null))
        assertTrue("理由指向材质", degraded.reason.contains("材质"))
    }

    @Test
    fun `zero octaves is rejected explicitly`() {
        // 倍频数 ≤ 0：fbm 无层可叠，拒入而不是按 1 层兜底。
        val degraded = requireDegraded(generate(octaves = 0))
        assertTrue("理由指向倍频数", degraded.reason.contains("倍频"))
    }

    @Test
    fun `non finite coordinate lands in insufficient data`() {
        // 坐标非有限：NaN / ±Infinity 沿插值链污染整份场，入口落 InsufficientData。
        val nanPoints = listOf(PaperNoiseTextureContract.Point2D(Double.NaN, 1.0))
        val nanOutcome = generate(points = nanPoints)
        assertTrue("NaN 坐标落 InsufficientData，实得 $nanOutcome",
            nanOutcome is PaperNoiseTextureContract.PaperNoiseOutcome.InsufficientData)

        val infPoints = listOf(
            PaperNoiseTextureContract.Point2D(1.0, Double.POSITIVE_INFINITY),
        )
        val infOutcome = generate(points = infPoints)
        assertTrue("±Infinity 坐标落 InsufficientData，实得 $infOutcome",
            infOutcome is PaperNoiseTextureContract.PaperNoiseOutcome.InsufficientData)
    }

    @Test
    fun `free field samples correspond one to one with input points`() {
        // 自由场样例与输入点一一对应：坐标原样回推，不擅自重排或插值补点。
        val points = listOf(
            PaperNoiseTextureContract.Point2D(1.0, 3.0),
            PaperNoiseTextureContract.Point2D(4.0, 2.0),
            PaperNoiseTextureContract.Point2D(2.0, 0.0),
        )
        val field = requireSampled(generate(points = points))
        assertEquals("样例数等于输入点数", points.size, field.samples.size)
        field.samples.forEachIndexed { index, sample ->
            assertEquals("回推 x 坐标", points[index].x, sample.x, 0.0)
            assertEquals("回推 y 坐标", points[index].y, sample.y, 0.0)
        }
    }

    @Test
    fun `empty point list is rejected explicitly`() {
        // 空列表边界：没有可出样的坐标，不凭空补一张空瓦片。
        val degraded = requireDegraded(generate(points = emptyList()))
        assertTrue("理由指向采样点列表", degraded.reason.contains("采样点"))
    }
}
