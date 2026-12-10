package io.legado.app.core.host.tengblank

/**
 * 空态兜底状态机：识别六种输入情形并返回确定对象，全程不抛异常、不出 null。
 * 为什么先筛非有限值再分类：NaN 与无穷参与等值比较恒为 false，先分类会把坏采样误判成普通单滴。
 */
class TengblankHost {

    /**
     * 解析一批环记录为兜底对象。
     * 分类顺序：空列表 → 全非有限 → 半径 0 → 极浓 → 极淡 → 单滴/多滴代表，命中即返回。
     */
    fun resolve(rings: List<BlankRing>): BlankFallback {
        if (rings.isEmpty()) {
            return BlankFallback(BlankKind.EMPTY, 0.0, 0.0, "无墨滴，取空白纸面兜底")
        }

        val valid = rings.filter { isFinite(it.radius) && isFinite(it.opacity) }
        if (valid.isEmpty()) {
            return BlankFallback(BlankKind.ALL_NAN, 0.0, 0.0, "采样全为非有限值，取中性兜底")
        }

        val ring = valid.first()
        return when {
            ring.radius == 0.0 -> BlankFallback(
                BlankKind.ZERO_RADIUS, 0.0, ring.opacity, "半径为 0，按点状落墨兜底"
            )
            ring.opacity >= 1.0 -> BlankFallback(
                BlankKind.SATURATED, ring.radius, 1.0, "极浓采样，按饱和墨色兜底"
            )
            ring.opacity <= 0.0 -> BlankFallback(
                BlankKind.FAINT, ring.radius, 0.0, "极淡采样，按清墨兜底"
            )
            rings.size == 1 -> BlankFallback(
                BlankKind.SINGLE, ring.radius, ring.opacity, "单滴采样"
            )
            else -> BlankFallback(
                BlankKind.SINGLE, ring.radius, ring.opacity, "多滴采样，取首滴代表"
            )
        }
    }

    /** 批量解析：逐条兜底，保留输入顺序，供 Stats 按情形计数。 */
    fun resolveAll(groups: List<List<BlankRing>>): List<BlankFallback> {
        return groups.map { resolve(it) }
    }

    /** 有限性判断：NaN 与无穷都视为非有限，与 Model 层越界口径保持一致。 */
    private fun isFinite(value: Double): Boolean {
        return !value.isNaN() && !value.isInfinite()
    }
}
