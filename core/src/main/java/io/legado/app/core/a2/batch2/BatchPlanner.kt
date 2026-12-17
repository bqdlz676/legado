package io.legado.app.core.a2.batch2

/**
 * 待调度变更条目：键、影响面权重、依赖键清单。
 *
 * 为什么依赖只存键不存条目：批处理支路与拓扑支路按键对接，避免条目对象在两路之间
 * 互相持有引用；依赖是否满足由排序支路按键查索引判定。
 */
data class ChangeEntry(
    val key: String,
    val impact: Int,
    val dependsOn: List<String>,
)

/** 分批出口类型：正常排程 / 空批 / 超批截尾 / 输入非法。 */
enum class BatchExit {
    /** 全部条目按批排入，未触发截尾。 */
    SCHEDULED,

    /** 入集为空：合法空输入，显式出口而非空批次列表。 */
    EMPTY,

    /** 所需批数超过批次上限，尾部条目被截出到 dropped。 */
    OVER_CAPPED,

    /** 条目或配置非法：显式失败态，带兜底空批与原因，不抛异常。 */
    INVALID,
}

/**
 * 分批回执：批次清单、出口类型、被截尾键清单、非法原因。
 *
 * 为什么把截尾清单带回执：上层要知道哪些变更没进本轮排程，便于补偿或下轮补排；
 * 只回批次列表会让被截条目无声丢失。
 */
data class PlanBundle(
    val batches: List<List<ChangeEntry>>,
    val exit: BatchExit,
    val dropped: List<String>,
    val invalidReason: String?,
)

/**
 * 批处理调度内核：按影响面降序给变更分批，批内条数夹取到单批上限，超批显式截尾。
 *
 * 为什么先按影响面排序再分批：影响面大的变更先占位，避免高权重条目被挤到末批；
 * 同影响面保留入集顺序，保证同输入两次分批逐位一致。
 */
class BatchPlanner(
    private val maxBatchSize: Int,
    private val maxBatches: Int,
) {

    /** 配置是否失效：单批上限或批次上限非正。 */
    val invalid: Boolean = maxBatchSize <= 0 || maxBatches <= 0

    private val effBatchSize: Int = if (invalid) DEFAULT_BATCH_SIZE else maxBatchSize
    private val effMaxBatches: Int = if (invalid) DEFAULT_MAX_BATCHES else maxBatches

    private var runs: Long = 0L
    private var batches: Long = 0L
    private var placed: Long = 0L
    private var dropped: Long = 0L
    private var invalidRuns: Long = 0L

    /**
     * 对一组变更分批：先验畸形与空集，再去重、排序、切块，超批截尾。
     *
     * 为什么畸形条目整体判 Invalid：单条负影响面或空键会让排序与依赖对账失真，
     * 宁可本轮不出批次，也不把带脏数据的排程交给上层执行。
     */
    fun plan(entries: List<ChangeEntry>): PlanBundle {
        runs++
        if (invalid) {
            invalidRuns++
            return PlanBundle(
                batches = emptyList(),
                exit = BatchExit.INVALID,
                dropped = emptyList(),
                invalidReason = "planner config invalid: batchSize=$maxBatchSize maxBatches=$maxBatches",
            )
        }

        if (entries.isEmpty()) {
            return PlanBundle(
                batches = emptyList(),
                exit = BatchExit.EMPTY,
                dropped = emptyList(),
                invalidReason = null,
            )
        }

        for (entry in entries) {
            if (entry.key.isBlank() || entry.impact < 0 || entry.dependsOn.any { it.isBlank() }) {
                invalidRuns++
                return PlanBundle(
                    batches = emptyList(),
                    exit = BatchExit.INVALID,
                    dropped = emptyList(),
                    invalidReason = "malformed entry: key=${entry.key} impact=${entry.impact}",
                )
            }
        }

        val distinct = dedupe(entries)
        val ordered = distinct.sortedByDescending { it.impact }
        val chunks = chunk(ordered, effBatchSize)

        if (chunks.size <= effMaxBatches) {
            placed += chunks.sumOf { it.size }
            batches += chunks.size
            return PlanBundle(
                batches = chunks,
                exit = BatchExit.SCHEDULED,
                dropped = emptyList(),
                invalidReason = null,
            )
        }

        val kept = chunks.take(effMaxBatches)
        val tail = chunks.drop(effMaxBatches).flatten()
        val droppedKeys = tail.map { it.key }
        dropped += droppedKeys.size
        placed += kept.sumOf { it.size }
        batches += kept.size
        return PlanBundle(
            batches = kept,
            exit = BatchExit.OVER_CAPPED,
            dropped = droppedKeys,
            invalidReason = "required batches ${chunks.size} exceeded cap $effMaxBatches",
        )
    }

    /** 取调度侧计数只读快照；拓扑环路与未解析依赖归排序支路，此处归零。 */
    fun snapshot(): SchedulingStats = SchedulingStats(
        runs = runs,
        batches = batches,
        placed = placed,
        dropped = dropped,
        invalid = invalidRuns,
        cycles = 0L,
        unresolved = 0L,
    )

    /** 按键去重：重复键保留首次出现的条目，后到的同名变更不重复占位。 */
    private fun dedupe(entries: List<ChangeEntry>): List<ChangeEntry> {
        val seen = LinkedHashSet<String>()
        val out = ArrayList<ChangeEntry>(entries.size)
        for (entry in entries) {
            if (seen.add(entry.key)) out.add(entry)
        }
        return out
    }

    /** 按单批上限切块：每批不超过 effBatchSize 条，最后一批可短。 */
    private fun chunk(entries: List<ChangeEntry>, size: Int): List<List<ChangeEntry>> {
        val out = ArrayList<List<ChangeEntry>>()
        var index = 0
        while (index < entries.size) {
            val end = minOf(index + size, entries.size)
            out.add(entries.subList(index, end).toList())
            index = end
        }
        return out
    }

    companion object {
        /** 配置失效回落默认单批上限：8 条，兼顾批内聚合并行。 */
        const val DEFAULT_BATCH_SIZE: Int = 8

        /** 配置失效回落默认批次上限：4 批。 */
        const val DEFAULT_MAX_BATCHES: Int = 4
    }
}
