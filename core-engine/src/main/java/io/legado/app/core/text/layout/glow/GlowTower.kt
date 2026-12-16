package io.legado.app.core.text.layout.glow

import kotlin.math.roundToInt

/**
 * 辉光塔一级：向外扩张的半径、采样分辨率与下采步长。
 *
 * @property index 层级下标（0 起，0 为最近最紧的一层）。
 * @property radiusPx 该级辉光半径（px），逐级翻倍。
 * @property resolutionScale 该级采样分辨率占全分辨率比（1.0、0.5、0.25…逐级减半）。
 * @property downsample 下采步长（1、2、4、8…，不低于 1）；实际像素分辨率 = 全分辨率 / downsample。
 */
data class TowerLevel(
    val index: Int,
    val radiusPx: Int,
    val resolutionScale: Double,
    val downsample: Int,
)

/**
 * 辉光塔搭建成果：各级几何表与是否被屏幕尺寸截断。
 *
 * @property levels 纳入的层级（最近层在前）。
 * @property truncated 有层级因半径超出屏幕短边被截断；为真时 [levels] 短于规格级数。
 */
data class GlowTowerResult(
    val levels: List<TowerLevel>,
    val truncated: Boolean,
)

/**
 * 辉光塔几何：只算每级半径与相对分辨率，不做下采 / 上采卷积。
 */
object GlowTower {

    /**
     * 由规格搭辉光塔。半径 = baseRadiusPx · densityScale · 2^i（四舍五入）；分辨率逐级
     * 减半、步长逐级翻倍。总级数受屏幕短边 [maxDimPx] 限制：某级半径超过屏幕尺寸即
     * 不再纳入，标 [truncated]——外层光晕探不出屏，再算也是废层，低端机先砍外层。
     * maxDimPx ≤0 视为未传屏幕尺寸，不按尺寸截断（避免尺寸缺失把塔打空）。
     */
    fun tower(spec: GlowSpec, maxDimPx: Int): GlowTowerResult {
        val out = ArrayList<TowerLevel>(spec.levels)
        var truncated = false

        for (i in 0 until spec.levels) {
            val radius = (spec.baseRadiusPx.toDouble() * spec.densityScale * (1 shl i))
                .roundToInt()
            if (maxDimPx > 0 && radius > maxDimPx) {
                truncated = true
                break
            }
            val downsample = 1 shl i
            out += TowerLevel(
                index = i,
                radiusPx = radius,
                resolutionScale = 1.0 / downsample,
                downsample = downsample,
            )
        }

        return GlowTowerResult(out, truncated)
    }
}
