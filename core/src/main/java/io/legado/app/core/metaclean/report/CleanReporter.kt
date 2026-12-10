package io.legado.app.core.metaclean.report

/**
 * 清洗报告文本渲染：逐行「键: 值」稳定输出，行序固定，便于 diff 与落盘比对。
 * 冲突行额外带候选数量，候选值用顿号拼接；不依赖 locale，避免不同环境排序漂移。
 */
object CleanReporter {

    /** 固定行序：汇总计数先行，冲突明细随后；冲突按报告内顺序输出。 */
    fun render(r: CleanReport): List<String> {
        val out = mutableListOf<String>()
        out.add("cleaned: ${r.cleaned}")
        out.add("merged: ${r.merged}")
        out.add("skipped: ${r.skipped}")
        out.add("builtAtMs: ${r.builtAtMs}")
        out.add("conflicts: ${r.conflicts.size}")
        // 候选数写进行内括号，阅读时无需再数 values 长度；值列表保持首现序。
        r.conflicts.forEach { c ->
            out.add("conflict: ${c.key} (${c.values.size} candidates): ${c.values.joinToString("、")}")
        }
        return out
    }
}
