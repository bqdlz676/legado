package io.legado.app.core.progressbar.tick

/**
 * 刻度规划产出：归一去重后的刻度清单 + 统计留痕。
 *
 * @param ticks 输出刻度，按位置、章序、文案升序（确定性排序，同输入两次调用逐字一致）
 * @param report 处置统计与留痕
 */
data class TickOutcome(
    val ticks: List<TickMark>,
    val report: TickReport,
)

/**
 * 进度条刻度规划纯规则内核（纯 JVM，零平台依赖）。
 *
 * 为什么归 core：章界强制刻度、重合去重、密度自适应都是给定刻度清单后的纯规则计算，
 * 不读时钟、不读全局状态、不持有视图状态；渲染落位、长按拖拽归接线层另单。
 *
 * 〔口径冻结〕
 * - 位置归一化到闭区间 [0f, 1f]；越界值钳制后留痕，不直接剔除。
 * - 章序 <0 判脏，剔除留痕，不参与后续任何计算。
 * - 去重口径：排序后与上一保留刻度的位置差绝对值 < [TickDensity.minGap] 判重合，保留先现者。
 * - 密度自适应：输出条数超 [TickDensity.maxTicks] 时，强制刻度优先保留，非强制刻度按
 *   等距抽样稀疏化；强制开关关闭时所有刻度同权参与稀疏化。
 * - 浮点容差：位置比较统一走 minGap 阈值，不做 == 精确比较（见 TickDensity 注释）。
 */
object TickPlanner {

    /**
     * 规划入口：归一 → 脏章序剔除 → 排序 → 重合去重 → 章界强制保留 → 密度稀疏化。
     *
     * 为什么收口在本入口：刻度清单只由上层注入，本入口不就地改写；归一、剔除、去重与
     * 稀疏化只随本入口推进，同输入重复规划结论一致。
     *
     * @param raw 入参刻度清单；空表出空结果，不抛运行时异常
     * @param density 密度口径策略；缺省走 [TickDensity.defaultDensity]
     * @param nowMs 规划时刻（毫秒，入参化，禁读系统钟）
     */
    fun plan(
        raw: List<TickMark>,
        density: TickDensity = TickDensity.defaultDensity(),
        nowMs: Long,
    ): TickOutcome {
        val traces = mutableListOf<TickTrace>()
        var dedupDropped = 0
        var densityTrimmed = 0
        var invalidDropped = 0

        val normalized = mutableListOf<TickMark>()
        for (item in raw) {
            // 脏章序：章节序号 < 0 无对应正文，剔除留痕。
            if (item.chapterIndex < 0) {
                invalidDropped++
                traces += TickTrace(item.position, item.chapterIndex, item.label, "章节序号越界（<0），剔除留痕", nowMs)
                continue
            }

            // 位置钳制：超出 [0,1] 的刻度收回到边界，留痕后进入去重队列。
            val clampedPos = when {
                item.position < 0f -> 0f
                item.position > 1f -> 1f
                else -> item.position
            }
            if (clampedPos != item.position) {
                traces += TickTrace(item.position, item.chapterIndex, item.label, "位置越界已钳制到 [0,1]", nowMs)
            }
            normalized += item.copy(position = clampedPos)
        }

        // 确定性排序：位置 → 章序 → 文案，保证去重「先现者」与输出顺序可复核。
        val sorted = normalized.sortedWith(
            compareBy({ it.position }, { it.chapterIndex }, { it.label }),
        )

        // 重合去重：与上一保留刻度间距小于 minGap 即判重合，保留先现者。
        val kept = mutableListOf<TickMark>()
        for (item in sorted) {
            val last = kept.lastOrNull()
            if (last != null && kotlin.math.abs(item.position - last.position) < density.minGap) {
                dedupDropped++
                traces += TickTrace(item.position, item.chapterIndex, item.label, "与相邻刻度间距小于最小阈值，重合去重", nowMs)
                continue
            }
            kept += item
        }

        // 密度自适应：超上限时强制刻度优先，非强制刻度等距抽样到预算内。
        val forced = mutableListOf<TickMark>()
        val free = mutableListOf<TickMark>()
        for (item in kept) {
            val isForced = item.forced && density.forceChapterBoundaries
            if (isForced) forced += item else free += item
        }

        val budget = when {
            density.maxTicks <= 0 -> 0
            else -> (density.maxTicks - forced.size).coerceAtLeast(0)
        }
        val chosenFree = thinEvenly(free, budget)
        densityTrimmed = kept.size - forced.size - chosenFree.size

        val output = (forced + chosenFree).sortedWith(
            compareBy({ it.position }, { it.chapterIndex }, { it.label }),
        )
        val report = TickReport(
            inputCount = raw.size,
            outputCount = output.size,
            dedupDropped = dedupDropped,
            densityTrimmed = densityTrimmed,
            forcedKept = forced.size,
            invalidDropped = invalidDropped,
            traces = traces,
            nowMs = nowMs,
        )
        return TickOutcome(output, report)
    }

    /**
     * 等距抽样：从候选清单中确定性取出至多 [budget] 条，首末优先覆盖。
     * 为什么等距：稀疏化后刻度仍沿条均匀分布，避免抽样把某一段挤成空白；
     * 纯下标计算，同输入两次调用结果一致。
     */
    private fun thinEvenly(candidates: List<TickMark>, budget: Int): List<TickMark> {
        if (candidates.size <= budget) return candidates
        if (budget <= 0) return emptyList()
        if (budget == 1) return listOf(candidates.first())
        val span = candidates.size - 1
        return buildList {
            for (i in 0 until budget) {
                add(candidates[i * span / (budget - 1)])
            }
        }
    }
}
