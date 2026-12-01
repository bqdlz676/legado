package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 暖金辉光扩散剖面单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：同心层由光源半径 / 基色 / 强度生成；半径按固定倍率外扩；强度按高斯衰减
 * 单调收窄；色温随层外扩偏暖（去蓝抬红）；尾层按亮度阈裁剪；远档合并相邻层、近档保留
 * 全层；总能量占比 ∈ [0,1]；半径 ≤0 / 强度越界 / 色通道非法 / 层数上限 ≤0 / 档位未知 /
 * 亮度阈越界落 Degraded；非有限值落 InsufficientData；同输入两次求解逐项相等。
 */
class GlowHaloProfileTest {

    private companion object {
        /** 基色暖金：不透明，R 偏高、B 压低；供色温外扩偏暖的对照基准。 */
        const val BASE_COLOR: Long = 0xFFD9A45EL

        /** 默认光源半径（坐标单位，内核不解释 dp / px）。 */
        const val SOURCE_RADIUS: Double = 12.0

        /** 默认强度。 */
        const val INTENSITY: Double = 0.8

        /** 默认层数上限：不顶档位剖面，留出档位分表空间。 */
        const val MAX_LAYERS: Int = 8

        /** 默认亮度阈：0.0 不裁尾层，供主路径全层生成。 */
        const val THRESHOLD: Double = 0.0
    }

    private fun profile(
        sourceRadius: Double = SOURCE_RADIUS,
        baseColor: Long = BASE_COLOR,
        intensity: Double = INTENSITY,
        tier: GlowHaloProfileContract.GlowDistanceTier? =
            GlowHaloProfileContract.GlowDistanceTier.NEAR,
        maxLayers: Int = MAX_LAYERS,
        threshold: Double = THRESHOLD,
    ): GlowHaloProfileContract.GlowHaloOutcome = GlowHaloProfile.profile(
        sourceRadius,
        baseColor,
        intensity,
        tier,
        maxLayers,
        threshold,
    )

    private fun requireRadiated(
        outcome: GlowHaloProfileContract.GlowHaloOutcome,
    ): GlowHaloProfileContract.GlowHaloOutcome.Radiated {
        assertTrue("应落求解成功态，实得 $outcome",
            outcome is GlowHaloProfileContract.GlowHaloOutcome.Radiated)
        return outcome as GlowHaloProfileContract.GlowHaloOutcome.Radiated
    }

    private fun requireMerged(
        outcome: GlowHaloProfileContract.GlowHaloOutcome,
    ): GlowHaloProfileContract.GlowHaloOutcome.Merged {
        assertTrue("应落远档合并态，实得 $outcome",
            outcome is GlowHaloProfileContract.GlowHaloOutcome.Merged)
        return outcome as GlowHaloProfileContract.GlowHaloOutcome.Merged
    }

    private fun requireDegraded(
        outcome: GlowHaloProfileContract.GlowHaloOutcome,
    ): GlowHaloProfileContract.GlowHaloOutcome.Degraded {
        assertTrue("应落降级态，实得 $outcome",
            outcome is GlowHaloProfileContract.GlowHaloOutcome.Degraded)
        return outcome as GlowHaloProfileContract.GlowHaloOutcome.Degraded
    }

    private fun requireInsufficientData(
        outcome: GlowHaloProfileContract.GlowHaloOutcome,
    ): GlowHaloProfileContract.GlowHaloOutcome.InsufficientData {
        assertTrue("应落数据不足态，实得 $outcome",
            outcome is GlowHaloProfileContract.GlowHaloOutcome.InsufficientData)
        return outcome as GlowHaloProfileContract.GlowHaloOutcome.InsufficientData
    }

    /** 取色值蓝通道（0..255）；色温偏暖判定以去蓝为准。 */
    private fun blueOf(argb: Long): Int = (argb and 0xFFL).toInt()

    /** 取色值红通道（0..255）；色温偏暖判定以抬红为辅。 */
    private fun redOf(argb: Long): Int = (argb ushr 16 and 0xFFL).toInt()

    @Test
    fun `radiates non-empty concentric layer table`() {
        // 层数生成：近档全层生成，层表非空；核心层半径回传光源半径，序号从 0 起排。
        val radiated = requireRadiated(profile())
        assertTrue("层表应非空：${radiated.layers}", radiated.layers.isNotEmpty())
        assertEquals("核心层序号应为 0", 0, radiated.layers.first().index)
        assertEquals("核心层半径应等于光源半径", SOURCE_RADIUS,
            radiated.layers.first().radius, 1e-9)
    }

    @Test
    fun `radius expands by fixed factor each outer layer`() {
        // 半径外扩倍率：后一层半径 = 前一层 × 固定倍率；逐位核对倍率不漂移。
        val radiated = requireRadiated(profile())
        val layers = radiated.layers
        assertTrue("至少应有两层核对外扩倍率：$layers", layers.size >= 2)
        val factor = GlowHaloProfileContract.Contract.RADIUS_EXPANSION
        for (i in 1 until layers.size) {
            val expected = layers[i - 1].radius * factor
            assertEquals("第 $i 层半径应按倍率外扩", expected, layers[i].radius, 1e-9)
        }
    }

    @Test
    fun `intensity decays monotonically outward`() {
        // 强度单调衰减：高斯权重随序号增大只降不升；外层强度不得高于内层。
        val radiated = requireRadiated(profile())
        val layers = radiated.layers
        for (i in 1 until layers.size) {
            assertTrue("第 ${layers[i].index} 层强度应 ≤ 内层：" +
                "${layers[i].intensity} > ${layers[i - 1].intensity}",
                layers[i].intensity <= layers[i - 1].intensity + 1e-9)
        }
    }

    @Test
    fun `color shifts warm toward outer layers`() {
        // 色温外扩偏暖：越外层蓝通道越低、红通道不低于内层；去蓝抬红即向暖金端偏移。
        val radiated = requireRadiated(profile())
        val layers = radiated.layers
        assertTrue("至少应有两层核对偏暖：$layers", layers.size >= 2)
        val inner = layers.first()
        val outer = layers.last()
        assertTrue("外层蓝通道应 ≤ 内层：${blueOf(outer.argb)} > ${blueOf(inner.argb)}",
            blueOf(outer.argb) <= blueOf(inner.argb))
        assertTrue("外层红通道应 ≥ 内层：${redOf(outer.argb)} < ${redOf(inner.argb)}",
            redOf(outer.argb) >= redOf(inner.argb))
    }

    @Test
    fun `tail layers cut down to brightness threshold`() {
        // 尾层按阈裁剪：亮度阈越高保留层越少；高阈方案尾层相对峰值贡献不得低于阈值。
        val loose = requireRadiated(profile(threshold = 0.0)).layers
        val strict = requireRadiated(profile(threshold = 0.35)).layers
        assertTrue("高阈保留层数应不多于低阈：$strict vs $loose",
            strict.size <= loose.size)
        val peak = strict.first().intensity
        if (strict.size > 1 && peak > 0.0) {
            val tail = strict.last().intensity / peak
            assertTrue("裁剪后尾层贡献应 ≥ 阈值 0.35：$tail", tail >= 0.35 - 1e-9)
        }
    }

    @Test
    fun `far tier merges adjacent layers`() {
        // 远档合并相邻层：两两加权合并，合并层 merged=true，层数压到不超过原始对数向上取整。
        val merged = requireMerged(profile(tier = GlowHaloProfileContract.GlowDistanceTier.FAR))
        assertTrue("合并后层表应非空：${merged.layers}", merged.layers.isNotEmpty())
        assertTrue("合并层应至少有一层标 merged=true",
            merged.layers.any { it.merged })
        val rawCap = GlowHaloProfileContract.Contract.FAR_MAX_LAYERS
        assertTrue("合并后层数不应超过原始对数向上取整：${merged.layers.size}",
            merged.layers.size <= (rawCap + 1) / 2)
    }

    @Test
    fun `near tier keeps all layers unmerged`() {
        // 近档保留全层：不做相邻合并，所有层 merged=false；层数随生成序列原样回传。
        val radiated = requireRadiated(
            profile(tier = GlowHaloProfileContract.GlowDistanceTier.NEAR))
        assertTrue("近档层表应非空：${radiated.layers}", radiated.layers.isNotEmpty())
        assertTrue("近档不应出现合并层", radiated.layers.none { it.merged })
    }

    @Test
    fun `energy share stays within zero one`() {
        // 总能量占比：保留层能量 / 生成层能量，闭区间 [0,1]，不为负、不超 1。
        val radiated = requireRadiated(profile())
        assertTrue("能量占比应 ≥ 0：${radiated.energy}", radiated.energy >= 0.0)
        assertTrue("能量占比应 ≤ 1：${radiated.energy}", radiated.energy <= 1.0 + 1e-9)
    }

    @Test
    fun `rejects non-positive source radius`() {
        // 半径 0 拒绝：零半径不构成光晕；负半径同属规格外，显式拒入不夹到最小半径。
        val zero = requireDegraded(profile(sourceRadius = 0.0))
        assertTrue("拒入层表应为空：${zero.layers}", zero.layers.isEmpty())
        val negative = requireDegraded(profile(sourceRadius = -3.0))
        assertTrue("负半径同样拒入：${negative.reason}", negative.reason.isNotEmpty())
    }

    @Test
    fun `rejects intensity out of range`() {
        // 强度越界拒绝：负值反向发光、超 1 超出亮度口径，两路都落 Degraded，不就近夹取。
        val over = requireDegraded(profile(intensity = 1.2))
        assertTrue("超 1 强度拒入：${over.reason}", over.reason.contains("强度"))
        val under = requireDegraded(profile(intensity = -0.1))
        assertTrue("负强度拒入：${under.reason}", under.reason.contains("强度"))
    }

    @Test
    fun `rejects non-positive layer cap`() {
        // 层数上限 0 拒绝：没有可生成的层；负上限同属规格外，不凭空补一层充数。
        val zero = requireDegraded(profile(maxLayers = 0))
        assertTrue("零上限拒入：${zero.reason}", zero.reason.contains("层数上限"))
        val negative = requireDegraded(profile(maxLayers = -2))
        assertTrue("负上限同样拒入：${negative.layers}", negative.layers.isEmpty())
    }

    @Test
    fun `rejects unknown tier`() {
        // 缩放档未知拒绝：null 不猜最近档位，交预算层补档后重算。
        val degraded = requireDegraded(profile(tier = null))
        assertTrue("未知档位拒入：${degraded.reason}", degraded.reason.contains("档位"))
    }

    @Test
    fun `rejects brightness threshold out of range`() {
        // 亮度阈越界拒绝：负值无裁剪意义，超 1 连核心层都会被误裁，两路都落 Degraded。
        val over = requireDegraded(profile(threshold = 1.5))
        assertTrue("超 1 阈值拒入：${over.reason}", over.reason.contains("亮度阈"))
        val under = requireDegraded(profile(threshold = -0.2))
        assertTrue("负阈值拒入：${under.reason}", under.reason.contains("亮度阈"))
    }

    @Test
    fun `rejects illegal color channel`() {
        // 色通道非法拒绝：负长整型位溢出、超 32 位 ARGB 区间，均显式拒入。
        val negative = requireDegraded(profile(baseColor = -1L))
        assertTrue("负色值拒入：${negative.reason}", negative.reason.contains("ARGB"))
        val overflow = requireDegraded(profile(baseColor = 0x1FFFFFFFFL))
        assertTrue("超 32 位色值拒入：${overflow.reason}",
            overflow.reason.contains("通道位溢出"))
    }

    @Test
    fun `same input produces identical layer table`() {
        // 确定性：纯函数不持随机源 / 时钟，同入参两次求解逐层半径 / 强度 / 色值 / 合并标志相等。
        val first = requireRadiated(profile())
        val second = requireRadiated(profile())
        assertEquals("两次求解层数应相等", first.layers.size, second.layers.size)
        first.layers.zip(second.layers).forEach { (a, b) ->
            assertEquals("层序号应一致", a.index, b.index)
            assertEquals("半径应逐项相等", a.radius, b.radius, 1e-12)
            assertEquals("强度应逐项相等", a.intensity, b.intensity, 1e-12)
            assertEquals("色值应逐项相等", a.argb, b.argb)
            assertEquals("合并标志应逐项相等", a.merged, b.merged)
        }
        assertEquals("能量占比应逐项相等", first.energy, second.energy, 1e-12)
    }

    @Test
    fun `non-finite input falls into insufficient data`() {
        // 非有限值：NaN / ±Infinity 参与衰减链无意义，落 InsufficientData，不做数值兜底。
        val nan = requireInsufficientData(profile(sourceRadius = Double.NaN))
        assertTrue("NaN 半径记数据不足：${nan.reason}", nan.reason.contains("非有限"))
        val inf = requireInsufficientData(profile(intensity = Double.POSITIVE_INFINITY))
        assertTrue("±Infinity 强度记数据不足：${inf.reason}", inf.reason.contains("非有限"))
    }
}
