package io.legado.app.core.a2.definite2

/**
 * definite2 统计画像只读快照：块数、条目数、空释义 / 续行 / 内联 / 嵌套计数与三态分桶。
 *
 * 为什么空释义与续行分列：上层对账要分清「哪些条目缺释义待补」「哪些释义跨了多行」
 * 「哪些是同行配对」，三类信号各指不同的补录与排版动作。
 *
 * @param rounds           入账轮次（每上报一个定义块记一轮）
 * @param blockCount       累计定义块数
 * @param entryCount       累计条目数
 * @param emptyDefCount    累计空释义条目数
 * @param continuationCount 累计续行释义行数（不含内联首行）
 * @param inlineCount      累计内联形态条目数
 * @param nestedCount      累计层级 > 0 的条目数
 * @param assumedCount     推定态条目数
 * @param clampedCount     钳制态条目数
 * @param invalidCount     非法态条目数
 */
data class Definite2Stats2(
    val rounds: Int,
    val blockCount: Int,
    val entryCount: Int,
    val emptyDefCount: Int,
    val continuationCount: Int,
    val inlineCount: Int,
    val nestedCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Definite2Stats2 = Definite2Stats2(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：定义块回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；术语配对 / 续行合并 / 层级推断归 [DefKernel2]。
 */
class Definite2Stats2Recorder {

    private var rounds = 0
    private var blocks = 0
    private var entries = 0
    private var emptyDef = 0
    private var continuations = 0
    private var inline = 0
    private var nested = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    private fun bump(mark: Definite2Mark2) {
        when (mark) {
            Definite2Mark2.ASSUMED -> assumed++
            Definite2Mark2.CLAMPED -> clamped++
            Definite2Mark2.INVALID -> invalid++
            Definite2Mark2.PLAIN -> Unit
        }
    }

    /** 上报一个定义块回执。 */
    fun record(block: DefBlock2) {
        rounds++
        blocks++
        entries += block.entries.size
        emptyDef += block.entries.count { it.emptyDef }
        continuations += block.entries.sumOf {
            if (it.inline) it.definition.size - 1 else it.definition.size
        }
        inline += block.entries.count { it.inline }
        nested += block.entries.count { it.level > 0 }
        block.entries.forEach { bump(it.mark) }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Definite2Stats2 = Definite2Stats2(
        rounds = rounds,
        blockCount = blocks,
        entryCount = entries,
        emptyDefCount = emptyDef,
        continuationCount = continuations,
        inlineCount = inline,
        nestedCount = nested,
        assumedCount = assumed,
        clampedCount = clamped,
        invalidCount = invalid,
    )
}
