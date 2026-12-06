package io.legado.app.core.shelfdensity.prefetch

/**
 * 书架预取 · 结果模型（不可变纯数据）。
 * 为什么结果分两态：算成 / 数据不足互斥，禁 `null` 兜底；真实取数归接线层另单。
 */

/** 预取计划出处：新算 / 命中复用 / 抖动抑制；三态互斥。 */
enum class PrefetchOutcome {
    /** 新算：半径内序号为本次首次推演，写入复用缓存。 */
    FRESH,

    /** 命中复用：同一中心在 TTL 内再次请求，直接复用旧计划序号。 */
    REUSED,

    /** 抖动抑制：中心在抖动窗内小幅来回漂移，沿用上次计划，不重复预取。 */
    SUPPRESSED,
}

/**
 * 预取计划（不可变）。
 * @param centerIndex 钳制后的中心序号；恒在 [0, totalCount-1]。
 * @param radiusBefore 向前半径；取常量档，越界序号由区间钳制消化。
 * @param radiusAfter 向后半径；同上。
 * @param indices 纳入预取的序号清单，升序去重；不含越界序号。
 * @param outcome 计划出处：新算 / 复用 / 抑制。
 * @param lastMs 本计划上次推演时间戳（毫秒，注入值）；复用 / 抑制时回传旧戳留痕。
 */
data class PrefetchPlan(
    val centerIndex: Int,
    val radiusBefore: Int,
    val radiusAfter: Int,
    val indices: List<Int>,
    val outcome: PrefetchOutcome,
    val lastMs: Long,
)

/** 封闭结果：算成 / 数据不足 两态互斥，禁 `null`。 */
sealed class PrefetchResult {

    /** 已算成：预取计划齐备。 */
    data class Computed(
        val plan: PrefetchPlan,
    ) : PrefetchResult()

    /** 数据不足 / 规格非法：总数未就绪、时间戳为负等；上层须先补数据，不得猜默认计划兜底。 */
    data class InsufficientData(
        val reason: String,
    ) : PrefetchResult()
}
