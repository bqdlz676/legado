package io.legado.app.core.timelinedeepen.density

/**
 * 密度带归集器（纯计算对象，纯 JVM，可纯 JVM 单测）。
 *
 * 为什么归 core：把一批毫秒区间按固定网格桶统计事件数与重叠时长，是给定区间表与桶宽
 * 后的封闭归集问题；不接线视图、不读时钟、不做动画。网格对齐、空桶保留、桶数上限都
 * 在本件一次定死，视觉侧只负责把桶画成高低带。
 *
 * 〔确定性口径〕
 * - 网格从总区间起点对齐：桶 i 覆盖 `[rangeStart + i*w, rangeStart + (i+1)*w)`，末桶
 *   闭到总终点；同输入两次调用桶号、id 顺序、时长逐字一致。
 * - 空桶原位保留：网格上没有事件的桶照样出 [DensityBucket]（空 id、零时长），不跳号。
 * - 桶数上限保护：按入参桶宽算出的桶数超 [maxBuckets] 时，自动把桶宽加宽到刚好压进
 *   上限（[DensityReport.Success.escalated] 记 true）；不静默删桶、不抽稀事件。
 * - 时长守恒：跨桶事件的重叠段按桶裁剪拆分，全桶时长之和 = 入参归一总时长。
 */
object DensityBand {

    /** 桶数下限：小于 1 无网格可言，判参数非法。 */
    const val MIN_MAX_BUCKETS: Int = 1

    /**
     * 主入口：事件表 → 封闭归集结果。
     *
     * 校验顺序（先结构后内容，命中即返回互斥态）：
     * 1. 空表 → [DensityReport.Empty]；
     * 2. 空 id / 重复 id → [DensityReport.InvalidParameter]，坏 id 去重升序留痕；
     * 3. 桶宽 ≤ 0 / 桶数上限 < 1 → [DensityReport.InvalidParameter]；
     * 4. 通过校验 → 网格归集，出 [DensityReport.Success]。
     *
     * @param events 事件表；入参不被修改，归集在副本视图上进行
     * @param bucketWidthMs 入参桶宽（毫秒），须 > 0
     * @param maxBuckets 桶数上限；超出则自动加宽桶宽压入上限，须 ≥ 1
     * @param nowMs 回执时间戳；由接线层传入，本件不读系统钟
     */
    fun build(
        events: List<DensityEvent>,
        bucketWidthMs: Long,
        maxBuckets: Int,
        nowMs: Long,
    ): DensityReport {
        if (events.isEmpty()) {
            return DensityReport.Empty("入参事件表为空，出空回执而非崩溃")
        }

        val badIds = collectBadIds(events)
        if (badIds.isNotEmpty()) {
            return DensityReport.InvalidParameter(
                reason = "存在空 id 或重复 id，无法确定性回查，未进入归集",
                badIds = badIds,
            )
        }

        if (bucketWidthMs <= 0) {
            return DensityReport.InvalidParameter(
                reason = "桶宽 $bucketWidthMs 非法，须大于 0",
                badIds = emptyList(),
            )
        }
        if (maxBuckets < MIN_MAX_BUCKETS) {
            return DensityReport.InvalidParameter(
                reason = "桶数上限 $maxBuckets 非法，须 ≥ $MIN_MAX_BUCKETS",
                badIds = emptyList(),
            )
        }

        val rangeStart = events.minOf { it.normalizedStart }
        val rangeEnd = events.maxOf { it.normalizedEnd }
        val totalDuration = events.sumOf { it.durationMs }

        // 单点簇：所有事件两端相同，网格退化为一桶；时长为 0，不参与除零。
        if (rangeEnd == rangeStart) {
            val bucket = DensityBucket(
                bucketIndex = 0,
                rangeStartMs = rangeStart,
                rangeEndMs = rangeEnd,
                eventIds = events.map { it.id },
                totalDurationMs = 0L,
            )
            return DensityReport.Success(
                bucketWidthMs = bucketWidthMs,
                escalated = false,
                totalEvents = events.size,
                totalDurationMs = totalDuration,
                buckets = listOf(bucket),
                recordedAtMs = nowMs,
            )
        }

        val span = rangeEnd - rangeStart
        var width = bucketWidthMs
        var escalated = false
        var bucketCount = ceilDiv(span, width).toInt()
        if (bucketCount > maxBuckets) {
            // 上限保护：加宽到刚好压入 maxBuckets；加宽后桶数只会更少，不会破上限。
            escalated = true
            width = ceilDiv(span, maxBuckets.toLong())
            bucketCount = ceilDiv(span, width).toInt()
        }

        val buckets = ArrayList<DensityBucket>(bucketCount)
        for (index in 0 until bucketCount) {
            val bStart = rangeStart + index * width
            val bEnd = minOf(rangeStart + (index + 1) * width, rangeEnd)
            val hitIds = ArrayList<String>()
            var hitDuration = 0L
            for (event in events) {
                if (event.durationMs == 0L) {
                    // 单点事件：按起点落桶；起点恰在末桶右端时钳入末桶，避免落桶越界。
                    val place = minOf(
                        floorDiv(event.normalizedStart - rangeStart, width).toInt(),
                        bucketCount - 1,
                    )
                    if (place == index) hitIds.add(event.id)
                    continue
                }
                val lo = maxOf(event.normalizedStart, bStart)
                val hi = minOf(event.normalizedEnd, bEnd)
                if (hi > lo) {
                    hitIds.add(event.id)
                    hitDuration += hi - lo
                }
            }
            buckets.add(
                DensityBucket(
                    bucketIndex = index,
                    rangeStartMs = bStart,
                    rangeEndMs = bEnd,
                    eventIds = hitIds.toList(),
                    totalDurationMs = hitDuration,
                ),
            )
        }

        return DensityReport.Success(
            bucketWidthMs = width,
            escalated = escalated,
            totalEvents = events.size,
            totalDurationMs = totalDuration,
            buckets = buckets.toList(),
            recordedAtMs = nowMs,
        )
    }

    /**
     * 收集坏 id：空串（去空白后）与重复出现的 id；结果去重、字典序升序。
     *
     * 为什么独立：坏数据清单要可回源展示，集中在一处收集避免校验与出参口径不一致。
     */
    private fun collectBadIds(events: List<DensityEvent>): List<String> {
        val seen = mutableMapOf<String, Int>()
        val bad = mutableSetOf<String>()
        for (event in events) {
            val key = event.id
            if (key.isBlank()) {
                bad.add("<空id>")
                continue
            }
            val count = seen[key] ?: 0
            seen[key] = count + 1
            if (count == 1) bad.add(key)
        }
        return bad.sorted()
    }

    /** 向上取整除法：a 非负、b 为正；网格桶数与加宽后桶宽都靠它闭合到整数桶。 */
    private fun ceilDiv(a: Long, b: Long): Long = (a + b - 1) / b

    /** 向下取整除法：a 非负、b 为正；单点事件落桶序号用它对齐网格。 */
    private fun floorDiv(a: Long, b: Long): Long = a / b
}
