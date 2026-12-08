package io.legado.app.core.host.axlestep

/**
 * 落阶结果注记：档位、序号、区间文案与原始载重。
 * 非法阶时 rank 为 0、区间文案为“—”，保留原始 load 供排障。
 */
data class AxleStepStats(
    val level: StepLevel,
    val rank: Int,
    val intervalText: String,
    val load: Double,
    val isLegal: Boolean
) {

    /** 档位中文短名：非法阶返回“非法”；短名直取枚举标签，避免渲染层另造一套阶名。 */
    fun levelLabel(): String {
        return level.label
    }

    /** 是否恰好压在分界点上：用于测试与注记高亮，不改变归属判定。 */
    fun atBoundary(boundaries: List<Double>): Boolean {
        if (!load.isFinite()) return false
        return boundaries.any { Math.abs(it - load) <= 1e-12 }
    }

    /** 与另一注记等值比对：同档位同载重即视为同阶，避免浮点显示差误判。 */
    fun sameRank(other: AxleStepStats): Boolean {
        return level == other.level && rank == other.rank
    }

    /** 排序键：按阶序号升序，非法阶沉底。 */
    fun sortKey(): Int {
        return rank
    }

    /** 阶内归一位置：合法阶返回 0 到 1 的相对位置；非法阶回退 0。 */
    fun positionInLevel(boundary: StepBoundary): Double {
        if (!isLegal || !load.isFinite()) return 0.0
        if (boundary.level == StepLevel.OVER) return 1.0
        val span = boundary.span()
        if (span <= 0.0) return 0.0
        val relative = (load - boundary.lower) / span
        return when {
            relative > 1.0 -> 1.0
            relative < 0.0 -> 0.0
            else -> relative
        }
    }

    /** 调度注记：直接透传阶别建议文案，不另造口径。 */
    fun advice(): String {
        return StepAdvice.forLevel(level)
    }

    /** 阶号是否处于中段：既非最轻也非最重，用于分级配色。 */
    fun isMiddleLevel(): Boolean {
        return isLegal && level != StepLevel.LIGHT && level != StepLevel.OVER
    }

    /** 可读单行：阶名加区间，供列表行直接展示。 */
    fun oneLine(): String {
        return "${level.label}阶 $intervalText"
    }

    /** 快照：阶别、序号、区间、原值成 Map 透出，口径与字段一致。 */
    fun snapshot(): Map<String, Any> {
        return mapOf(
            "level" to level.name,
            "rank" to rank,
            "interval" to intervalText,
            "load" to load,
            "isLegal" to isLegal
        )
    }

    companion object {
        /** 空态兜底注记：非法阶、序号零、区间占位，缺数据时直接取用。 */
        val Empty = AxleStepStats(StepLevel.ILLEGAL, 0, "—", 0.0, isLegal = false)
    }
}
