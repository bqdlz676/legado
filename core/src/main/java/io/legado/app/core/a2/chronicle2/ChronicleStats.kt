package io.legado.app.core.a2.chronicle2

/**
 * 年表统计画像：累计事件总数、已知/未知年数、朝代分布，出账冻结只读快照。
 *
 * 为什么统计与单次年表分件：单次归并是即时结论，画像是跨轮累计回显；累计放 [Recorder]，
 * 快照拷出后外部拿不到可变状态，避免上层读到半更新计数。
 */
object ChronicleStats {

    /**
     * 只读统计快照（不可变纯数据）。
     * @param total 事件条目累计。
     * @param knownYear 有明确公元年的条目累计。
     * @param unknownYear 年份缺失走未知态的条目累计。
     * @param dynastyCount 各朝代条目分布。
     * @param assumed 年份待考、暂沿用记录的条目累计。
     * @param clamped 被跨度裁剪掉的条目累计。
     * @param invalid 纪年非法条目累计。
     */
    data class Snapshot(
        val total: Int,
        val knownYear: Int,
        val unknownYear: Int,
        val dynastyCount: Map<String, Int>,
        val assumed: Int,
        val clamped: Int,
        val invalid: Int,
    ) {
        /** 空基线：无记录各桶归零，朝代分布为空表。 */
        companion object {
            val Empty: Snapshot = Snapshot(0, 0, 0, emptyMap(), 0, 0, 0)
        }

        /** 合并两份快照：朝代分布按朝代名相加，其余各桶累加。 */
        fun merge(other: Snapshot): Snapshot {
            val mergedDistribution = dynastyCount.toMutableMap()
            for ((dynasty, count) in other.dynastyCount) {
                mergedDistribution[dynasty] = (mergedDistribution[dynasty] ?: 0) + count
            }
            return Snapshot(
                total = total + other.total,
                knownYear = knownYear + other.knownYear,
                unknownYear = unknownYear + other.unknownYear,
                dynastyCount = mergedDistribution,
                assumed = assumed + other.assumed,
                clamped = clamped + other.clamped,
                invalid = invalid + other.invalid,
            )
        }
    }

    /** 累计记录器：逐条吃年表事件。实例独立累计，勿改全局单例避免串账。 */
    class Recorder {

        private var total = 0
        private var knownYear = 0
        private var unknownYear = 0
        private val dynastyCount = mutableMapOf<String, Int>()
        private var assumed = 0
        private var clamped = 0
        private var invalid = 0

        /** 计入一组年表事件；重复记录会重复计数，去重归调用方。 */
        fun recordEvents(events: List<ChronicleEvent>) {
            for (event in events) {
                total++
                if (event.year == null) {
                    unknownYear++
                    assumed++
                } else {
                    knownYear++
                }
                dynastyCount[event.dynasty] = (dynastyCount[event.dynasty] ?: 0) + 1
            }
        }

        /** 计入一个被跨度裁剪掉的事件。 */
        fun recordClipped() {
            clamped++
        }

        /** 出只读快照；无记录时各桶归零，不猜分布。 */
        fun snapshot(): Snapshot = Snapshot(
            total = total,
            knownYear = knownYear,
            unknownYear = unknownYear,
            dynastyCount = dynastyCount.toMap(),
            assumed = assumed,
            clamped = clamped,
            invalid = invalid,
        )
    }
}
