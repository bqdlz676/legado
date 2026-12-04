package io.legado.app.core.text.layout.tapzone

import kotlin.math.sqrt

/**
 * 落点判定：坐标落在哪一区、对应什么意图，以及命中是干净区内命中还是兜底归入。
 *
 * 〔口径顺序〕先钳越界坐标，再查区内候选；区内多区重叠先声明者优先；
 * 未命中再按最近边距离兜底。任何一条有效区路径都不允许返回「无响应」。
 */
object Hit {

    /**
     * 命中状态。
     *
     * [HIT] 落点落在单个区内，正常命中。
     * [SNAPPED] 落点落在区与区之间的缝隙（切分取整造成），就近归入最近区。
     * [CLAMPED] 坐标越出页面，钳回最近边后取边侧区意图。
     * [OVERLAP] 多区重叠同一点，先声明者优先；重叠说明分区配错，需上报。
     * [NONE] 无任何有效区可归（空区集或全部退化）。
     */
    enum class HitStatus {
        HIT,
        SNAPPED,
        CLAMPED,
        OVERLAP,
        NONE,
    }

    /**
     * 命中结果。
     *
     * @param intent 归到的意图；[HitStatus.NONE] 时为 [TapIntent.NONE]。
     * @param zone 胜出区；[HitStatus.NONE] 时为 null。
     * @param x 判定使用的横坐标；越界时为钳回后的值。
     * @param y 判定使用的纵坐标；越界时为钳回后的值。
     */
    data class Result(
        val intent: TapIntent,
        val status: HitStatus,
        val zone: Zone?,
        val x: Float,
        val y: Float,
    )

    /**
     * @param zones 待判触点区；内部自行剔除 invalid 退化区，调用方无需预筛。
     * @param x 落点横坐标；@param y 落点纵坐标。
     * @param pageW 版心宽；@param pageH 版心高，越界判定与钳回的边界。
     */
    fun hit(zones: List<Zone>, x: Float, y: Float, pageW: Float, pageH: Float): Result {
        val inPage = x >= 0f && x <= pageW && y >= 0f && y <= pageH
        // 越界先钳回最近边：钳后坐标才参与区内判定，避免边外点被最近邻错配到对面区。
        val cx = x.coerceIn(0f, pageW)
        val cy = y.coerceIn(0f, pageH)
        val active = zones.filter { !it.invalid }

        val contenders = active.filter { it.contains(cx, cy) }
        if (contenders.isNotEmpty()) {
            // 先声明者优先：列表顺序即装配顺序，重叠仲裁结果可复现、可回源。
            val winner = contenders.first()
            val status = when {
                !inPage -> HitStatus.CLAMPED
                contenders.size > 1 -> HitStatus.OVERLAP
                else -> HitStatus.HIT
            }
            return Result(winner.intent, status, winner, cx, cy)
        }

        val nearest = nearestZone(active, cx, cy) ?: run {
            return Result(TapIntent.NONE, HitStatus.NONE, null, cx, cy)
        }
        val status = if (!inPage) HitStatus.CLAMPED else HitStatus.SNAPPED
        return Result(nearest.intent, status, nearest, cx, cy)
    }

    /** 落点到矩形的最近边 / 角欧氏距离；区内距离取到最近边的内边距。 */
    private fun edgeDistance(zone: Zone, x: Float, y: Float): Float {
        val dx = when {
            x < zone.left -> zone.left - x
            x > zone.right -> x - zone.right
            else -> 0f
        }
        val dy = when {
            y < zone.top -> zone.top - y
            y > zone.bottom -> y - zone.bottom
            else -> 0f
        }
        return sqrt(dx * dx + dy * dy)
    }

    /** 最近邻兜底：距离最小者胜；同距取先声明者，保证全序可复现。 */
    private fun nearestZone(zones: List<Zone>, x: Float, y: Float): Zone? {
        var best: Zone? = null
        var bestDist = Float.POSITIVE_INFINITY
        for (zone in zones) {
            val dist = edgeDistance(zone, x, y)
            if (dist < bestDist) {
                best = zone
                bestDist = dist
            }
        }
        return best
    }
}
