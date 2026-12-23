package io.legado.app.core.recommenddeepen.coldstart

/**
 * 冷启动混合评分件：热度 + 新鲜度加权混合。纯函数，不读时钟、不持状态。
 *
 * 〔口径〕
 * 1. 热度缺失 → 中性分 [NEUTRAL_HEAT]，不当成 0 冷门打压；热度越界钳到 [0,1]；
 * 2. 新鲜度按半衰期线性衰减；时间戳缺失（≤0）或早于当前时刻 → 中性新鲜度；
 * 3. 权重先归一：按权重总和折占比，避免权重和不为 1 时分数被整体放大；
 * 4. 权重和 ≤0 时退化为等权各半，不除零；
 * 5. 纯函数：同一输入两次评分逐字段一致。
 */
object ColdScore {

    /** 热度缺失时的中性分：不偏冷也不偏热，交新鲜度拉开次序。 */
    const val NEUTRAL_HEAT: Double = 0.5

    /** 时间戳不可用时的中性新鲜度；与热度中性分同尺度。 */
    const val NEUTRAL_FRESH: Double = 0.5

    /** 新鲜度半衰期（毫秒）：超过此时长新鲜度线性降到 0；纯常量，不涉时钟。 */
    const val HALF_LIFE_MS: Long = 7L * 24L * 3600L * 1000L

    /** 默认热度权重。 */
    const val DEFAULT_HEAT_WEIGHT: Double = 0.6

    /** 默认新鲜度权重。 */
    const val DEFAULT_FRESH_WEIGHT: Double = 0.4

    /**
     * 算单项混合分。
     *
     * @param heat 热度分；null 表示缺失，落 [NEUTRAL_HEAT]
     * @param freshMs 时间戳；≤0 或早于 nowMs 落 [NEUTRAL_FRESH]
     * @param nowMs 当前时刻戳，调用方注入
     * @param heatWeight 热度权重；非负
     * @param freshWeight 新鲜度权重；非负
     * @return 混合分，恒落 [0,1]
     */
    fun blend(
        heat: Double?,
        freshMs: Long,
        nowMs: Long,
        heatWeight: Double = DEFAULT_HEAT_WEIGHT,
        freshWeight: Double = DEFAULT_FRESH_WEIGHT,
    ): Double {
        // 热度缺失：落中性分 0.5，不再与新鲜度混合，避免中性热度被新鲜度拉开偏移。
        if (heat == null) return NEUTRAL_HEAT
        val heatVal = heat.coerceIn(0.0, 1.0)
        val freshVal = freshness(freshMs, nowMs)

        val hw = heatWeight.coerceAtLeast(0.0)
        val fw = freshWeight.coerceAtLeast(0.0)
        val total = hw + fw
        if (total <= 0.0) {
            // 权重全 0：退化为等权，避免除零；中性口径与缺失支路对齐。
            return (heatVal + freshVal) / 2.0
        }
        val raw = (heatVal * hw + freshVal * fw) / total
        return raw.coerceIn(0.0, 1.0)
    }

    /**
     * 新鲜度：半衰期内线性衰减，最新入库为 1.0，超半衰期为 0.0。
     *
     * 时间戳缺失或时间倒流（ageMs<0）给中性分：时间不可信时不偏向新也不偏向旧。
     */
    fun freshness(freshMs: Long, nowMs: Long): Double {
        if (freshMs <= 0L) return NEUTRAL_FRESH
        val ageMs = nowMs - freshMs
        if (ageMs < 0L) return NEUTRAL_FRESH
        val ratio = ageMs.toDouble() / HALF_LIFE_MS.toDouble()
        return (1.0 - ratio).coerceIn(0.0, 1.0)
    }

    /** 热度缺失中性分；供上层回执与对照口径直接引用。 */
    fun neutralHeat(): Double = NEUTRAL_HEAT
}
