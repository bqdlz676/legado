package io.legado.app.core.a2.luojing2

import kotlin.math.abs

/**
 * 扇区分档结果。
 *
 * 角度口径：正北 0°、顺时针为正、范围 [0,360)；扇区自正北起顺时针编号 0..N-1。
 *
 * @param sector 落入的扇区序号；非法分档时按兜底 8 扇区编号返回
 * @param sectorCount 实际使用的扇区数；非法输入取 8
 * @param edge 正落在扇区交界线上；按约定计入后一扇
 * @param invalid 扇区数非法（N ≤ 0），已兜底为 8
 */
data class SectorHit(
    val sector: Int,
    val sectorCount: Int,
    val edge: Boolean,
    val invalid: Boolean,
)

/**
 * 扇区分档器：把一周角切成 N 等分扇区。
 *
 * 为什么边界计入后一扇：交界瞬间前扇已闭合、后扇已开启，进位计数与表盘读表一致；
 * 若归前扇，整点边界会被前后两扇各算一次，分布直方图在边界处鼓包。
 */
object SectorDivider {

    /** 非法分档的兜底扇区数；外露常量避免上层各写魔数。 */
    const val FALLBACK_SECTORS: Int = 8

    /** 浮点判等容差：角度算到扇区边界的距离在 1e-9° 内即视为正落交界。 */
    private const val EDGE_TOLERANCE: Double = 1e-9

    /** 把角度包回 [0,360)，与罗经山向同一口径。 */
    private fun wrap360(deg: Double): Double = ((deg % 360.0) + 360.0) % 360.0

    /**
     * 分档入口。
     *
     * @param angleDeg 方位角（任意实数，越界先归一）
     * @param sectorCount 等分扇区数；≤0 判 invalid，兜底 8 扇区
     */
    fun divide(angleDeg: Double, sectorCount: Int): SectorHit {
        val invalid = sectorCount <= 0
        val n = if (invalid) FALLBACK_SECTORS else sectorCount
        val angle = wrap360(angleDeg)
        val span = 360.0 / n

        val raw = angle / span
        var sector = raw.toInt()
        sector = ((sector % n) + n) % n

        val onEdge = edgeHit(raw, n)
        // 交界线 k·span 本身就归第 k 扇（后一扇）：floor(raw) 在整点上已得 k，
        // 这里只补 edge 标记，不再进位，避免 0° 边界被误推到第 1 扇。

        return SectorHit(sector = sector, sectorCount = n, edge = onEdge, invalid = invalid)
    }

    /** 判定归一化比值 raw 是否正落在某条扇区交界线上。 */
    private fun edgeHit(raw: Double, n: Int): Boolean {
        for (k in 0 until n) {
            if (abs(raw - k) <= EDGE_TOLERANCE) return true
        }
        return false
    }
}
