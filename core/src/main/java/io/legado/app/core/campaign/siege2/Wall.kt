package io.legado.app.core.campaign.siege2

/**
 * 城墙分段结果快照。
 *
 * @param parts 各段长度表；等分后每段等长
 * @param segmentCount 实际分段数；invalid 兜底为 1
 * @param invalid 段数非法标记：段数 ≤0，回退单段整墙
 */
data class WallOutcome(
    val parts: List<Double>,
    val segmentCount: Int,
    val invalid: Boolean,
)

/**
 * 城墙分段器：给定总长与段数等分城墙。
 *
 * 口径与兜底：
 * - 段数 ≤0 判 invalid，回退单段（整墙一段），不除零、不抛异常。
 * - 总长为负按 0 计；等分长度 = 总长 / 段数。
 */
object Wall {

    /**
     * 等分城墙。
     *
     * @param totalLength 城墙总长
     * @param segments 拟分段数；非正兜底单段
     */
    fun split(totalLength: Double, segments: Int): WallOutcome {
        val total = if (totalLength > 0.0) totalLength else 0.0
        if (segments <= 0) return WallOutcome(List(1) { total }, 1, invalid = true)
        val part = total / segments
        return WallOutcome(List(segments) { part }, segments, invalid = false)
    }
}
