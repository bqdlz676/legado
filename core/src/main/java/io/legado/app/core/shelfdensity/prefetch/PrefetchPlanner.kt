package io.legado.app.core.shelfdensity.prefetch

import kotlin.math.abs

/**
 * 书架预取门面 · 中心序号 + 注入时间戳 → 半径计划 / 命中复用 / 抖动抑制（纯 JVM，零平台依赖）。
 *
 * 职责边界：本件只出序号计划与出处标记；真实取数、缓存淘汰归接线层另单。
 *
 * 口径顺序：总数与时间戳闸 → 中心越界钳制 → 抖动抑制（索引小漂移 + 时间窗内）
 * → TTL 命中复用 → 新算半径序号。缓存只在本实例内存中，不落盘；不读系统钟、不引随机源。
 */
class PrefetchPlanner {

    /** 复用缓存：中心序号 → 旧计划与上次推演戳；进程内有效，重建实例即清空。 */
    private val cache = LinkedHashMap<Int, CachedPlan>()

    /** 上次计划中心与时间戳；抖动抑制据此判定来回漂移。 */
    private var lastCenter: Int = -1
    private var lastMs: Long = -1L

    /**
     * 推演一次预取计划。
     * @param centerIndex 请求中心序号；越界钳到 [0, totalCount-1]。
     * @param totalCount 书脊总数；< [PrefetchConstants.MIN_TOTAL] 按数据不足处理。
     * @param nowMs 当前时间戳（毫秒），由调用方注入；本件不读系统钟。
     * @return 两态互斥结果：算成 / 数据不足。
     */
    fun plan(centerIndex: Int, totalCount: Int, nowMs: Long): PrefetchResult {
        // 总数闸：书架未就绪时不出半径计划，避免空区间被当成有效预取。
        if (totalCount < PrefetchConstants.MIN_TOTAL) {
            return PrefetchResult.InsufficientData(
                "书脊总数 $totalCount 低于下限 ${PrefetchConstants.MIN_TOTAL}；须上层回传有效书目",
            )
        }
        // 时间戳闸：负值说明时间口径错乱；nowMs 由注入方负责，本件不自行取钟。
        if (nowMs < 0L) {
            return PrefetchResult.InsufficientData(
                "当前时间戳 ${nowMs}ms（负），时间口径非法；须上层注入非负 nowMs",
            )
        }

        // 中心钳制：请求序号越界时归到最近端点，不抛越界异常。
        val center = centerIndex.coerceIn(0, totalCount - 1)

        // 抖动抑制：距上次计划索引漂移 ≤ 阈值且仍在抖动时间窗内，沿用上次计划。
        // 为什么先于复用判定：抖动是短时间来回回退，必须压过 TTL 复用，避免反复重算同一批。
        if (lastCenter >= 0 &&
            abs(center - lastCenter) <= PrefetchConstants.JITTER_INDEX &&
            nowMs - lastMs in 0L..PrefetchConstants.JITTER_MS
        ) {
            val suppressed = checkNotNull(cache[lastCenter]) { "抖动抑制须有上次计划留痕" }
            return PrefetchResult.Computed(
                suppressed.plan.copy(outcome = PrefetchOutcome.SUPPRESSED),
            )
        }

        // 命中复用：同一中心在 TTL 内再次请求，复用旧计划；刷新戳值做滑动 TTL。
        val cached = cache[center]
        if (cached != null && nowMs - cached.lastMs in 0L..PrefetchConstants.REUSE_TTL_MS) {
            val refreshed = cached.copy(lastMs = nowMs)
            cache[center] = refreshed
            lastCenter = center
            lastMs = nowMs
            return PrefetchResult.Computed(
                refreshed.plan.copy(outcome = PrefetchOutcome.REUSED, lastMs = nowMs),
            )
        }

        // 新算：向前 / 向后半径取常量档，序号双向钳到有效区间，升序去重。
        val lo = (center - PrefetchConstants.RADIUS_BEFORE).coerceIn(0, totalCount - 1)
        val hi = (center + PrefetchConstants.RADIUS_AFTER).coerceIn(0, totalCount - 1)
        val indices = (lo..hi).distinct()

        val plan = PrefetchPlan(
            centerIndex = center,
            radiusBefore = PrefetchConstants.RADIUS_BEFORE,
            radiusAfter = PrefetchConstants.RADIUS_AFTER,
            indices = indices,
            outcome = PrefetchOutcome.FRESH,
            lastMs = nowMs,
        )
        cache[center] = CachedPlan(center, plan, nowMs)
        lastCenter = center
        lastMs = nowMs
        return PrefetchResult.Computed(plan)
    }

    /**
     * 按计划序号回查槽位标识；计划内序号在槽位清单中缺失时跳过，不造空壳。
     * @param plan 已算成的预取计划。
     * @param slots 全量槽位快照。
     * @return 命中槽位标识，次序按计划序号升序。
     */
    fun describe(plan: PrefetchPlan, slots: List<PrefetchSlot>): List<String> =
        slots.filter { it.index in plan.indices }.map { it.id }

    /** 缓存留痕条目：中心、计划、上次推演戳；私有不外露。 */
    private data class CachedPlan(
        val centerIndex: Int,
        val plan: PrefetchPlan,
        val lastMs: Long,
    )
}
