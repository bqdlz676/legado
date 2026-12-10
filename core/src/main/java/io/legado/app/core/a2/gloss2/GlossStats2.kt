package io.legado.app.core.a2.gloss2

/**
 * 注释译注画像只读快照。
 *
 * 为什么括注数 / 引用数 / 条目数 / 悬空数 / 孤儿数分列：上层对账要能分清「正文摘出多少注记」
 * 「回填配平几对」「还悬着几个引用」「几条注文没人引」，五类信号各指不同修复动作。
 *
 * @param rounds 累计解析回执条数
 * @param inlineNoteCount 行内括注个数
 * @param refCount 正文注号引用个数
 * @param entryCount 注文条目个数
 * @param danglingCount 悬空注号个数（有引用无注文）
 * @param orphanCount 孤儿注文个数（有注文无引用）
 * @param assumedCount 推定条目数（圈码 / 上标 / 全角括号启发式归并）
 * @param clampedCount 钳制条目数（残缺注号按可识别部分截取）
 * @param invalidCount 非法条目数（空串 / 纯空白）
 */
data class GlossStats2(
    val rounds: Int,
    val inlineNoteCount: Int,
    val refCount: Int,
    val entryCount: Int,
    val danglingCount: Int,
    val orphanCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: GlossStats2 = GlossStats2(0, 0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            inlineNoteCount: Int,
            refCount: Int,
            entryCount: Int,
            danglingCount: Int,
            orphanCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
        ): GlossStats2 = GlossStats2(
            rounds = rounds,
            inlineNoteCount = inlineNoteCount,
            refCount = refCount,
            entryCount = entryCount,
            danglingCount = danglingCount,
            orphanCount = orphanCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
        )
    }
}

/**
 * 可变累加器：逐份回执就地递增，取 [snapshot] 冻结一帧上报。
 * 实例内部可变，不挂全局单例，跨回执互不串账。
 */
class GlossStats2Recorder {

    private var rounds = 0
    private var inlineNoteCount = 0
    private var refCount = 0
    private var entryCount = 0
    private var danglingCount = 0
    private var orphanCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0

    /** 上报一段正文解析回执。 */
    fun report(report: GlossReport2) {
        rounds++
        inlineNoteCount += report.inlineNotes.size
        refCount += report.refs.size
        when (report.mark) {
            GlossMark2.ASSUMED -> assumedCount++
            GlossMark2.CLAMPED -> clampedCount++
            GlossMark2.INVALID -> invalidCount++
            else -> Unit
        }
    }

    /** 上报一次回填结果，累计悬空与孤儿。 */
    fun bind(bind: GlossBind2) {
        danglingCount += bind.danglingRefs.size
        orphanCount += bind.orphanEntries.size
    }

    /** 上报一条注文条目。 */
    fun entry(entry: GlossEntry2?) {
        if (entry != null) entryCount++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): GlossStats2 = GlossStats2.snapshot(
        rounds = rounds,
        inlineNoteCount = inlineNoteCount,
        refCount = refCount,
        entryCount = entryCount,
        danglingCount = danglingCount,
        orphanCount = orphanCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
    )
}
