package io.legado.app.core.exportlayout.column

import kotlin.math.abs

/**
 * 分栏规划器：单栏通排或双栏并置；双栏在「整段不跨栏」约束下选高差最小切点，
 * 约束不可行时降级拆段并留痕（纯 JVM 纯函数，不读系统钟）。
 *
 * 为什么枚举切点而不是对半切：段落行数不均时，对半切往往让某一栏超容量；
 * 枚举所有段边界切点、在双栏都不超容量的切点中取高差最小，才同时满足容量与均衡。
 *
 * 顺序口径：归栏只挑段边界，不换段序；回执字数守恒供上层核对。
 */
object ColumnPlanner {

    /**
     * 规划分栏落版。
     *
     * @param paras 待排段落序列（阅读顺序）。
     * @param mode 单栏 / 双栏。
     * @param linesPerColumn 每栏可排整行数；≤0 判非法。
     * @param nowMs 调用方带入时间戳（毫秒）；本件不读系统钟。
     */
    fun plan(
        paras: List<ExportPara>,
        mode: ColumnMode,
        linesPerColumn: Int,
        nowMs: Long,
    ): ColumnPlan {
        // 容量判据：非正数不出分栏结果，落 InvalidParameter 留痕，不抛异常穿透。
        if (linesPerColumn <= 0) {
            return ColumnPlan(
                mode = mode,
                slots = emptyList(),
                traces = listOf(ColumnTrace.InvalidParameter("栏容量必须为正")),
                heightGap = 0,
                fallback = false,
                invalid = true,
                recordedAtMs = nowMs,
            )
        }
        // 空输入基线：无段可排，留 EmptyInput，不冒充空栏落版。
        if (paras.isEmpty()) {
            return ColumnPlan(
                mode = mode,
                slots = emptyList(),
                traces = listOf(ColumnTrace.EmptyInput),
                heightGap = 0,
                fallback = false,
                invalid = false,
                recordedAtMs = nowMs,
            )
        }
        // 单栏通排：全部段落归入第 0 栏，不做均衡裁决。
        if (mode == ColumnMode.Single) {
            val slot = ExportColumnSlot(0, paras)
            return ColumnPlan(
                mode = mode,
                slots = listOf(slot),
                traces = emptyList(),
                heightGap = 0,
                fallback = false,
                invalid = false,
                recordedAtMs = nowMs,
            )
        }

        val totalLines = paras.sumOf { it.lineCount }
        // 枚举段边界切点：左栏取前 k 段，两栏行高都不超容量才是可行切点。
        var leftLines = 0
        var bestCut = -1
        var bestGap = Int.MAX_VALUE
        for (k in 1 until paras.size) {
            leftLines += paras[k - 1].lineCount
            val rightLines = totalLines - leftLines
            if (leftLines <= linesPerColumn && rightLines <= linesPerColumn) {
                val gap = abs(leftLines - rightLines)
                // 均衡口径：高差最小；并列时先到的靠左切点胜出，避免右栏被拉长。
                if (gap < bestGap) {
                    bestGap = gap
                    bestCut = k
                }
            }
        }

        if (bestCut > 0) {
            val leftSlot = ExportColumnSlot(0, paras.subList(0, bestCut))
            val rightSlot = ExportColumnSlot(1, paras.subList(bestCut, paras.size))
            return ColumnPlan(
                mode = mode,
                slots = listOf(leftSlot, rightSlot),
                traces = listOf(ColumnTrace.Balanced(leftSlot.lineCount, rightSlot.lineCount)),
                heightGap = bestGap,
                fallback = false,
                invalid = false,
                recordedAtMs = nowMs,
            )
        }

        // 无可行切点：整段不跨栏硬约束失败，走贪心拆段兜底并留痕。
        return fallbackGreedy(paras, linesPerColumn, nowMs)
    }

    /**
     * 贪心兜底：左栏按容量装段；装不下的段拆行归两栏，余量段继续入右栏。
     * 为什么兜底仍按行厚而不是按字数：栏高均衡看行数，行厚口径与主路径一致。
     */
    private fun fallbackGreedy(
        paras: List<ExportPara>,
        capacity: Int,
        nowMs: Long,
    ): ColumnPlan {
        val left = mutableListOf<ExportPara>()
        val right = mutableListOf<ExportPara>()
        var leftH = 0
        var rightH = 0
        val traces = mutableListOf<ColumnTrace>()
        var splitDone = false

        for (p in paras) {
            when {
                !splitDone && leftH + p.lineCount <= capacity -> {
                    left += p
                    leftH += p.lineCount
                }
                !splitDone -> {
                    // 硬约束失败：本段拆行，能塞进左栏的行数归左，余量归右；只拆第一段。
                    // 字数口径：兜底拆行不掌握行内字数，字数整额记左片段，右片段记 0；
                    // 字数守恒只在非兜底路径保证，兜底路径以行厚与留痕为准。
                    val fit = (capacity - leftH).coerceAtLeast(0)
                    val remainder = (p.lineCount - fit).coerceAtLeast(0)
                    if (fit > 0) left += p.copy(lineCount = fit)
                    right += p.copy(lineCount = remainder, charCount = 0)
                    rightH += remainder
                    traces += ColumnTrace.ParagraphSplitFallback(p.id, fit)
                    splitDone = true
                }
                else -> {
                    // 兜底路径后续段整段入右栏；超容量余量由分页层接管，本层不二次拆段。
                    right += p
                    rightH += p.lineCount
                }
            }
        }

        val slots = listOf(ExportColumnSlot(0, left), ExportColumnSlot(1, right))
        return ColumnPlan(
            mode = ColumnMode.Double,
            slots = slots,
            traces = traces,
            heightGap = abs(leftH - rightH),
            fallback = true,
            invalid = false,
            recordedAtMs = nowMs,
        )
    }
}
