package io.legado.app.core.notesidebar.stack

/**
 * 堆叠分组产出：同类堆叠清单 + 统计留痕。
 *
 * @param groups 输出堆叠，按类别键、首条时刻、首条身份 id 确定性排列
 * @param report 处置统计与留痕
 */
data class StackOutcome(
    val groups: List<StackGroup>,
    val report: StackReport,
)

/**
 * 同类堆叠分组纯规则内核（纯 JVM，零平台依赖）。
 *
 * 为什么归 core：「哪些注记归一类、组内按什么顺序展开、超出上限截掉哪些并留痕」
 * 是给定候选清单后的纯规则计算；不读时钟、不读全局状态、不持视图。条目时刻由
 * [StackEntry.createdAtMs] 灌入，本层禁读系统钟。
 *
 * 〔口径冻结〕
 * - 脏落位剔除留痕：章序 <0、页序 <0、落点 <0、entryId 空白，一律不进分组。
 * - 类别归一：kind 空白不归为脏数据，统一并入默认类并留痕。
 * - 重复 entryId：首现保留，后续同 id 判重剔除留痕。
 * - 组内展开顺序：时刻升序 → 落点升序 → 身份 id 升序，确定性可复核。
 * - 上限截断：每组保留前 [maxPerStack] 条，其余逐条留痕，堆叠标 [StackGroup.truncated]。
 * - 组间按类别键、首条时刻、首条 id 稳定排序；同输入两次调用逐字一致。
 */
object StackGrouper {

    /** 缺省每组保留条目数：侧栏一枚堆叠展开五条预览，超出进截断计数。 */
    const val DEFAULT_MAX_PER_STACK: Int = 5

    /** 类别键空白时的兜底类名；与显式类别键区分，便于接线层识别未归类条目。 */
    const val DEFAULT_KIND: String = "__default__"

    /**
     * 分组入口：脏项剔除 → 类别归一 → 判重 → 同类并组 → 组内排序 → 上限截断留痕。
     *
     * 为什么收口在本入口：候选条目清单只由上层注入，本入口不就地改写；归一、判重、
     * 并组、截断只随本入口推进，同输入重复分组结论一致。
     *
     * @param entries 入参候选条目清单；空表出空结果，不抛运行时异常
     * @param maxPerStack 每组保留上限；<1 时回落 [DEFAULT_MAX_PER_STACK]
     */
    fun group(
        entries: List<StackEntry>,
        maxPerStack: Int = DEFAULT_MAX_PER_STACK,
    ): StackOutcome {
        val traces = mutableListOf<StackTrace>()
        var invalid = 0
        val seenIds = mutableSetOf<String>()
        val valid = mutableListOf<StackEntry>()

        for (entry in entries) {
            // 脏章序：章节序号 <0 无对应正文，剔除留痕。
            if (entry.chapterIndex < 0) {
                invalid++
                traces += StackTrace(entry.entryId, entry.kind, "章节序号越界（<0），剔除留痕")
                continue
            }
            // 脏页号：页序号 <0 无对应版面，剔除留痕。
            if (entry.pageIndex < 0) {
                invalid++
                traces += StackTrace(entry.entryId, entry.kind, "页序号越界（<0），剔除留痕")
                continue
            }
            // 脏落点：字位 <0 不吸附任何字，剔除留痕。
            if (entry.lineOffset < 0) {
                invalid++
                traces += StackTrace(entry.entryId, entry.kind, "落点下标为负，剔除留痕")
                continue
            }
            // 空身份：entryId 空白无法回显条目，剔除留痕。
            if (entry.entryId.isBlank()) {
                invalid++
                traces += StackTrace(entry.entryId, entry.kind, "条目 id 空白，剔除留痕")
                continue
            }
            // 重复 id：同一批注重复入组只留首现，后续判重剔除。
            if (!seenIds.add(entry.entryId)) {
                invalid++
                traces += StackTrace(entry.entryId, entry.kind, "重复 entryId，保留首现")
                continue
            }
            valid += entry
        }

        // 类别归一：kind 空白并入默认类，留痕但不判脏。
        val normalized = valid.map { entry ->
            if (entry.kind.isBlank()) {
                traces += StackTrace(entry.entryId, entry.kind, "kind 空白归入默认类")
                entry.copy(kind = DEFAULT_KIND)
            } else {
                entry
            }
        }

        // 同类并组；组内展开顺序：时刻 → 落点 → 身份 id。
        val grouped = normalized.groupBy { it.kind }.map { (kind, group) ->
            val ordered = group.sortedWith(
                compareBy({ it.createdAtMs }, { it.lineOffset }, { it.entryId }),
            )
            val cap = if (maxPerStack < 1) DEFAULT_MAX_PER_STACK else maxPerStack
            val head = ordered.take(cap)
            val dropped = ordered.drop(cap)
            for (entry in dropped) {
                traces += StackTrace(entry.entryId, kind, "超出堆叠上限，截断留痕")
            }
            StackGroup(
                kind = kind,
                entries = head,
                count = head.size,
                truncated = dropped.isNotEmpty(),
            ) to dropped.size
        }

        // 组间确定性排序：类别键 → 首条时刻 → 首条身份 id。
        val groups = grouped.map { it.first }.sortedWith(
            compareBy(
                { it.kind },
                { it.entries.firstOrNull()?.createdAtMs ?: 0L },
                { it.entries.firstOrNull()?.entryId ?: "" },
            ),
        )
        val truncatedDropped = grouped.sumOf { it.second }

        val report = StackReport(
            inputCount = entries.size,
            groupCount = groups.size,
            entryCount = groups.sumOf { it.count },
            truncatedDropped = truncatedDropped,
            invalidDropped = invalid,
            traces = traces,
        )
        return StackOutcome(groups, report)
    }
}
