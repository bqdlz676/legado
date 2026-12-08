package io.legado.app.core.host.dictstack

/**
 * 多源释义栈宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 合并口径：
 * - 脏条目剔除：来源标识空白或释义正文空白，不计入序列，留痕 rejected。
 * - 排序：优先级数值越小越靠前；同优先级按来源标识字典序，再按释义正文，
 *   保证同口径输入结果稳定可复现。
 * - 去重：释义按「去空白 + 小写」归一键判重，首现保留，重复条目剔除留痕。
 * - 来源标记：最终序列中出现过的来源标识，按首现顺序去重。
 * - 输入空表进 Empty；条目全脏进 Failed；排序去重后正常出栈。
 */
class DictstackHost {

    private val recorder = DictstackStatsRecorder()

    private val buffer: MutableList<DictStackEntry> = mutableListOf()
    private var initialized = false
    private var lastSequence: DictStackSequence = DictStackSequence(emptyList(), emptyList())
    private var lastMark: StackMark = StackMark.OK

    /**
     * 投递一个释义栈事件，返回合并后的只读序列。
     * 为什么事件分流：Push 整栈替换、Append 单条追加、Reset 回空栈；视觉侧只发事件不改栈项。
     */
    fun accept(event: StackEvent): DictStackSequence = when (event) {
        is StackEvent.Push -> push(event.entries)
        is StackEvent.Append -> append(event.entry)
        is StackEvent.Reset -> onReset()
    }

    /** 批量压入一组释义，替换当前栈并重算。为什么整栈替换：批量入口不带旧缓冲混入，排序去重口径与追加一致。 */
    fun push(entries: List<DictStackEntry>): DictStackSequence {
        buffer.clear()
        buffer.addAll(entries)
        return recompute()
    }

    /** 追加单条释义到当前栈，重算整栈。为什么追加也整栈重算：新条目参与排序与去重，避免局部插入破坏名次。 */
    fun append(entry: DictStackEntry): DictStackSequence {
        buffer.add(entry)
        return recompute()
    }

    /** 当前合并序列只读快照；序列字段全为 val，引用透出后内部缓冲不被外部改乱。 */
    fun state(): DictStackSequence = lastSequence

    /** 当前宿主显式状态；视觉层按枚举分流，不必逐条合并标记做 when。 */
    fun stage(): StackStage = when {
        !initialized -> StackStage.Empty
        lastMark == StackMark.INVALID -> StackStage.Failed
        lastMark == StackMark.EMPTY -> StackStage.Empty
        lastMark == StackMark.DEDUPED -> StackStage.Degraded
        else -> StackStage.Ready
    }

    /** 当前累计统计只读快照；键名固定，观测层与测试按名取值。 */
    fun stats(): DictstackStats = recorder.snapshot()

    private fun onReset(): DictStackSequence {
        buffer.clear()
        initialized = false
        lastSequence = DictStackSequence(emptyList(), emptyList())
        lastMark = StackMark.OK
        return lastSequence
    }

    private fun recompute(): DictStackSequence {
        recorder.recordPush()
        if (buffer.isEmpty()) {
            recorder.recordSources(0)
            initialized = true
            lastSequence = DictStackSequence(emptyList(), emptyList())
            lastMark = StackMark.EMPTY
            return lastSequence
        }
        val valid = mutableListOf<DictStackEntry>()
        for (entry in buffer) {
            if (entry.sourceId.trim().isEmpty() || entry.definition.trim().isEmpty()) {
                recorder.recordRejected()
            } else {
                valid.add(entry)
            }
        }
        if (valid.isEmpty()) {
            recorder.recordSources(0)
            initialized = true
            lastSequence = DictStackSequence(emptyList(), emptyList())
            lastMark = StackMark.INVALID
            return lastSequence
        }
        val sorted = valid.sortedWith(
            compareBy<DictStackEntry> { it.priority }
                .thenBy { it.sourceId }
                .thenBy { it.definition },
        )
        val seen = mutableSetOf<String>()
        val items = mutableListOf<DictStackItem>()
        val sources = mutableListOf<String>()
        for (entry in sorted) {
            val key = entry.definition.trim().lowercase()
            if (!seen.add(key)) {
                recorder.recordDeduped()
                continue
            }
            if (!sources.contains(entry.sourceId)) {
                sources.add(entry.sourceId)
            }
            items.add(
                DictStackItem(
                    definition = entry.definition,
                    sourceId = entry.sourceId,
                    rank = items.size,
                ),
            )
        }
        recorder.recordSources(sources.size)
        val deduped = items.size < valid.size
        initialized = true
        lastSequence = DictStackSequence(items = items, sources = sources)
        lastMark = if (deduped) StackMark.DEDUPED else StackMark.OK
        return lastSequence
    }
}
