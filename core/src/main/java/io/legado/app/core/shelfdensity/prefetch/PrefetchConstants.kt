package io.legado.app.core.shelfdensity.prefetch

/**
 * 书架预取 · 常量档（纯 JVM，零 Android / ui / 系统钟依赖）。
 * 为什么集中在本件：半径、抖动窗、复用 TTL 都是可调口径，集中一处便于单测反例回源；
 * 本件只载不可变数值，不做预取决策。
 */
object PrefetchConstants {

    /** 向前预取半径（书脊数）：中心之前纳入预取的相邻脊数量。 */
    const val RADIUS_BEFORE: Int = 2

    /** 向后预取半径（书脊数）：中心之后纳入预取的相邻脊数量。 */
    const val RADIUS_AFTER: Int = 2

    /** 抖动索引阈值：中心索引漂移 ≤ 此值视为窗口抖动，不另起预取。 */
    const val JITTER_INDEX: Int = 1

    /** 抖动时间窗（毫秒）：距上次计划在此窗内来回漂移，抑制重复预取；nowMs 由上层注入。 */
    const val JITTER_MS: Long = 120L

    /** 命中复用 TTL（毫秒）：同一中心在此时长内再次请求，复用旧计划不重算。 */
    const val REUSE_TTL_MS: Long = 30_000L

    /** 有效书目下限：书脊总数 < 此值视为书架未就绪，按数据不足处理。 */
    const val MIN_TOTAL: Int = 1
}
