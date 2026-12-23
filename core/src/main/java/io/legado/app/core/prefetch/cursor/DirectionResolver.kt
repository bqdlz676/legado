package io.legado.app.core.prefetch.cursor

/** 方向判定：根据近期翻页位移序列推断当前阅读方向 */
object DirectionResolver {

    /**
     * 最近 3 次翻页：位移全为正 → FORWARD；全为负 → BACKWARD；其余 → BOTH。
     * 为什么取最近 3 次：用少量近期样本判断趋势，既避免单帧抖动误判，又保留切换方向的灵敏度。
     */
    fun of(deltas: List<Int>): Direction {
        // 只取末尾最多 3 个位移作为最近窗口，更早历史不影响当前方向
        val recent = deltas.takeLast(3)
        // 空样本或存在零位移（未移动）时归为双向，方向不明时两边都铺最稳妥
        if (recent.isEmpty() || recent.any { it == 0 }) return Direction.BOTH
        val allForward = recent.all { it > 0 }
        val allBackward = recent.all { it < 0 }
        return when {
            allForward -> Direction.FORWARD
            allBackward -> Direction.BACKWARD
            else -> Direction.BOTH
        }
    }
}
