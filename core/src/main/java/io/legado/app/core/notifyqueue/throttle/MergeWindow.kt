package io.legado.app.core.notifyqueue.throttle

/**
 * 同类型合并窗：把同 type 且时间戳落在窗内的连续事件归并为一束。纯函数。
 *
 * 〔口径〕
 * 1. 按 issuedMs 升序扫描；每束以锚点事件为起点，后续事件距锚点 ≤ windowMs 即并入；
 * 2. 一条事件跨出窗口后立新锚点，开始新束；窗口边界属于前一束（闭区间）；
 * 3. 束内保留全部原始 key 明细，最新时间戳取最大值，合并条数 = 原始事件条数；
 * 4. windowMs ≤ 0 不合并：每条事件自成一束，避免零 / 负窗把时间轴算反。
 */
object MergeWindow {

    /**
     * 一束合并结果。纯 JVM 只读数据。
     *
     * @param type 提醒类型。
     * @param keys 束内事件标识（按到达序），供明细回源。
     * @param latestIssuedMs 束内最新事件时间戳（毫秒）。
     * @param mergedCount 合并条数。
     * @param summary 束内摘要拼接（多条以「；」分隔，空白摘要剔除）。
     */
    data class MergedBundle(
        val type: String,
        val keys: List<String>,
        val latestIssuedMs: Long,
        val mergedCount: Int,
        val summary: String,
    )

    /**
     * 按类型分组并在窗内归并。
     *
     * @param events 事件清单；时间戳合法性由调用前闸验过。
     * @param windowMs 合并窗（毫秒）；≤0 时每条自成一束。
     * @return 束清单，按 type 升序、束首时间戳升序落位，确定性输出。
     */
    fun merge(events: List<ThrottleEvent>, windowMs: Long): List<MergedBundle> {
        val grouped = events.groupBy { it.type }
        val bundles = mutableListOf<MergedBundle>()
        for ((type, typeEvents) in grouped) {
            val ordered = typeEvents.sortedBy { it.issuedMs }
            var bucket = mutableListOf(ordered.first())
            var anchor = ordered.first()
            for (event in ordered.drop(1)) {
                val inWindow = windowMs > 0L && event.issuedMs - anchor.issuedMs <= windowMs
                if (inWindow) {
                    bucket += event
                } else {
                    bundles += toBundle(type, bucket)
                    bucket = mutableListOf(event)
                    anchor = event
                }
            }
            bundles += toBundle(type, bucket)
        }
        return bundles.sortedWith(
            compareBy<MergedBundle> { it.type }.thenBy { it.latestIssuedMs },
        )
    }

    /** 一束汇总：最新时间戳取最大，条数取桶长，摘要去空白后拼接。 */
    private fun toBundle(type: String, bucket: List<ThrottleEvent>): MergedBundle {
        val summaries = bucket.map { it.summary }.filter { it.isNotBlank() }
        return MergedBundle(
            type = type,
            keys = bucket.map { it.key },
            latestIssuedMs = bucket.maxOf { it.issuedMs },
            mergedCount = bucket.size,
            summary = summaries.joinToString("；"),
        )
    }
}
