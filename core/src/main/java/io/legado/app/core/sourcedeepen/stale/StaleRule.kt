package io.legado.app.core.sourcedeepen.stale

/**
 * 待检测规则命中率记录（不可变纯数据，纯 JVM，零平台依赖）。
 *
 * 为什么归 core：某条规则在样本里命中多少次、样本总量多少，是后续阈值判定的纯输入；
 * 判定与分组都在 [StaleDetector] 收口，本件只做承载。
 *
 * 〔边界口径〕
 * - [id] 为回查键；空白 / 重复 id 的结构性拦截归检测器。
 * - [hitCount] / [sampleCount] 应为非负且命中不超过样本；越界由检测器出非法回执。
 * - [source] / [group] 为来源与分组标记，批量归因与分组展示沿用，不做归一改写。
 */
data class StaleRule(
    /** 规则回查键，确定性回查与失效分组都用它。 */
    val id: String,
    /** 来源标记（站点 / 书源域），原样保留。 */
    val source: String,
    /** 分组标记（规则类目），原样保留。 */
    val group: String,
    /** 命中次数，非负。 */
    val hitCount: Int,
    /** 采样次数，非负；为 0 时无证据可判。 */
    val sampleCount: Int,
)
