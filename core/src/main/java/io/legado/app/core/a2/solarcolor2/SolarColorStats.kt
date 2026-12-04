package io.legado.app.core.a2.solarcolor2

/**
 * 节气色画像只读快照。
 *
 * 为什么用不可变快照：计数在取色链路里持续累加，直接暴露可变字段会让上层读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param pickCalls 取色查询总次数（节气与色名合计）
 * @param wrapped 节气序号越界经取模归一的次数
 * @param unknown 传统色名未命中次数
 * @param invalid 节气日进度非法次数
 * @param averageBrightness 命中色平均亮度（0..1，Rec.601 luma）；无查询为 0
 * @param termDistribution 归一后节气序号 → 命中次数；无查询为空
 */
data class SolarColorStats(
    val pickCalls: Long,
    val wrapped: Long,
    val unknown: Long,
    val invalid: Long,
    val averageBrightness: Double,
    val termDistribution: Map<Int, Long>,
) {

    companion object {
        /** 空基线：计数归零、平均亮度 0、分布为空，避免下游拆 null。 */
        val Empty: SolarColorStats = SolarColorStats(0, 0, 0, 0, 0.0, emptyMap())
    }
}

/**
 * 可变累加器：节气取色与色名查询分别上报，[snapshot] 冻结一帧。
 * 本层只计数与求平均，配色归 [Jieqi]、查表归 [Named]。
 */
class SolarColorStatsRecorder {

    private var pickCalls = 0L
    private var wrapped = 0L
    private var unknown = 0L
    private var invalid = 0L
    private var brightnessSum = 0.0
    private val distribution = LinkedHashMap<Int, Long>()

    /** 上报一次节气取色：累计计数、亮度与节气分布。 */
    fun recordJieqi(result: JieqiColor) {
        pickCalls++
        if (result.wrapped) wrapped++
        if (result.invalid) invalid++
        brightnessSum += luma(result.argb)
        distribution[result.termIndex] = (distribution[result.termIndex] ?: 0L) + 1L
    }

    /** 上报一次色名查询：只统计 unknown 支路。 */
    fun recordNamed(result: NamedColor) {
        pickCalls++
        if (!result.known) unknown++
    }

    /** 取当前画像快照；平均亮度按取色次数摊，无调用返 0 不除零。 */
    fun snapshot(): SolarColorStats {
        val avg = if (pickCalls == 0L) 0.0 else brightnessSum / pickCalls
        return SolarColorStats(
            pickCalls = pickCalls,
            wrapped = wrapped,
            unknown = unknown,
            invalid = invalid,
            averageBrightness = avg,
            termDistribution = distribution.toMap(),
        )
    }

    /** Rec.601 亮度：0.299R+0.587G+0.114B，归一到 0..1；alpha 不参与。 */
    private fun luma(argb: Int): Double {
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        return (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
    }
}
