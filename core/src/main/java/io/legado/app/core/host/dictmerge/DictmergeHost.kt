package io.legado.app.core.host.dictmerge

/**
 * 多源释义合并宿主（纯 JVM，无 IO、无系统时钟、无协程、无正则、无浮点）。
 *
 * 合并口径：
 * - 先按源优先级 rank 升序；同优先级保持输入先后（稳定次序）。
 * - 按归一化文本去重：同一释义只保留优先级最高来源的一条，后来者计入被合并条数。
 * - 来源先后按去重过程中首次出现记录；分源计数只统计保留条数。
 * - 来源名为空白、优先级为负进 Failed 态；输入为空进 Empty 态；存在被合并条目降级展示。
 * - 调用时刻由事件入参 [nowMs] 带入，宿主自身不读系统时钟。
 */
class DictmergeHost {

    private val recorder = DictmergeStatsRecorder()

    private var initialized = false
    private var lastNowMs = 0L
    private var last: MergeResult = MergeResult(
        merged = emptyList(),
        order = emptyList(),
        keptCount = 0,
        droppedCount = 0,
        sourceCounts = emptyMap(),
        mark = MergeMark.OK,
    )

    /**
     * 投递一个合并事件，返回合并结果。
     * 事件先归入合并或复位两条支路，合并前先累计 combines 计数，统计与去重排序解耦，复位只清轨迹不清累计。
     */
    fun accept(event: MergeEvent): MergeResult = when (event) {
        is MergeEvent.Combine -> combine(event.senses, event.nowMs)
        is MergeEvent.Reset -> onReset()
    }

    /** 合并释义 [senses]；[nowMs] 为调用时刻入参。 */
    fun combine(senses: List<SourceSense>, nowMs: Long): MergeResult {
        recorder.recordCombine()
        lastNowMs = nowMs
        if (senses.isEmpty()) {
            recorder.recordEmpty()
            initialized = true
            last = MergeResult(emptyList(), emptyList(), 0, 0, emptyMap(), MergeMark.EMPTY)
            return last
        }
        for (sense in senses) {
            if (sense.source.isBlank() || sense.rank < 0) {
                recorder.recordInvalid()
                initialized = true
                last = MergeResult(emptyList(), emptyList(), 0, 0, emptyMap(), MergeMark.INVALID)
                return last
            }
        }
        val indexed = senses.withIndex()
        val ordered = indexed.sortedWith(compareBy({ it.value.rank }, { it.index }))
        val seen = mutableSetOf<String>()
        val merged = mutableListOf<String>()
        val order = mutableListOf<String>()
        val counts = mutableMapOf<String, Int>()
        var dropped = 0
        for (entry in ordered) {
            val sense = entry.value
            val key = normalize(sense.text)
            if (seen.contains(key)) {
                dropped++
                recorder.recordDropped()
                continue
            }
            seen.add(key)
            merged.add(key)
            if (!order.contains(sense.source)) order.add(sense.source)
            counts[sense.source] = (counts[sense.source] ?: 0) + 1
            recorder.recordKept()
        }
        recorder.recordSource()
        val mark = MergeMark.OK
        initialized = true
        last = MergeResult(
            merged = merged,
            order = order,
            keptCount = merged.size,
            droppedCount = dropped,
            sourceCounts = counts,
            mark = mark,
        )
        return last
    }

    /** 当前合并只读结果。 */
    fun state(): MergeResult = last

    /** 当前宿主显式状态。 */
    fun stage(): MergeStage = when {
        !initialized -> MergeStage.Empty
        last.mark == MergeMark.INVALID -> MergeStage.Failed
        last.mark == MergeMark.EMPTY -> MergeStage.Empty
        last.droppedCount > 0 -> MergeStage.Degraded
        else -> MergeStage.Ready
    }

    /** 最近一次调用时刻入参；未合并时为 0。 */
    fun lastNowMs(): Long = lastNowMs

    /** 当前累计统计只读快照。 */
    fun stats(): DictmergeStats = recorder.snapshot()

    private fun onReset(): MergeResult {
        initialized = false
        lastNowMs = 0L
        last = MergeResult(emptyList(), emptyList(), 0, 0, emptyMap(), MergeMark.OK)
        return last
    }

    /** 归一化：剥首尾空白与中英文标点，用于去重比较。 */
    private fun normalize(input: String): String {
        var left = 0
        var right = input.length
        while (left < right && isWrapChar(input[left])) left++
        while (right > left && isWrapChar(input[right - 1])) right--
        return input.substring(left, right)
    }

    private fun isWrapChar(ch: Char): Boolean = when {
        ch.isWhitespace() -> true
        ch in WRAP_PUNCTUATION -> true
        else -> false
    }

    private companion object {

        /** 首尾可剥标点：ASCII 标点 + 常见中文标点与括引。 */
        val WRAP_PUNCTUATION: Set<Char> = setOf(
            '.', ',', '!', '?', ';', ':', '(', ')', '[', ']', '{', '}', '<', '>',
            '-', '—', '…', '·', '~', '/', '\\', '|',
            '、', '，', '。', '；', '：', '？', '！', '“', '”', '‘', '’',
            '（', '）', '《', '》', '〈', '〉', '【', '】', '～',
        )
    }
}
