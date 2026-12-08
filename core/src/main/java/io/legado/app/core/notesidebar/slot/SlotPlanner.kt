package io.legado.app.core.notesidebar.slot

/**
 * 槽位分配产出：已分配槽位清单（末尾可附一枚降级计数槽）+ 统计留痕。
 *
 * @param slots 输出槽位；正常槽在前，降级计数槽在末位（若有）
 * @param report 处置统计与留痕
 */
data class SlotOutcome(
    val slots: List<SideSlot>,
    val report: SlotReport,
)

/**
 * 侧栏槽位分配纯规则内核（纯 JVM，零平台依赖）。
 *
 * 为什么归 core：「哪些注记进哪枚槽位、同章多注是否并枚、超出容量如何降级为计数」
 * 是给定落位清单后的纯规则计算；不读时钟、不读全局状态、不持视图。生成时刻由
 * 候选项自带 [SideNote.placedAtMs] 灌入，本层禁读系统钟。
 *
 * 〔口径冻结〕
 * - 脏落位剔除留痕：章序 <0、页序 <0、落点 <0、noteId 空白，一律不进分配。
 * - 重复 noteId：首现保留，后续同 id 判重剔除留痕，避免同一注记双占槽位。
 * - 同章合并：开关开时按章序号并枚（跨章绝不并），组内保持候选项入参先后；关时一条一槽。
 * - 容量降级：合法组数超过 [maxSlots] 时，前 N 枚正常分配，其余注记并入末位一枚
 *   降级计数槽（[SideSlot.downgraded] = true），逐条留痕，不静默丢身份。
 * - 槽位间按章序、首落点、首 id 稳定排序；同输入两次调用逐字一致。
 */
object SlotPlanner {

    /** 缺省槽位容量：侧栏一屏可排八枚注记槽，超出部分进计数槽。 */
    const val DEFAULT_MAX_SLOTS: Int = 8

    /** 缺省同章合并开关：同章多注并枚，避免侧栏被同章注记占满。 */
    const val DEFAULT_MERGE_SAME_CHAPTER: Boolean = true

    /**
     * 分配入口：脏项剔除 → 判重 → 同章并枚 → 确定性排序 → 容量内分配 / 超容量降级。
     *
     * 为什么收口在本入口：候选项清单只由上层注入，本入口不就地改写；剔除、判重、
     * 并枚、降级只随本入口推进，同输入重复分配结论一致。
     *
     * @param notes 入参候选项清单；空表出空结果，不抛运行时异常
     * @param maxSlots 正常槽位容量；<1 时回落 [DEFAULT_MAX_SLOTS]
     * @param mergeSameChapter 同章多注是否并枚；关时每条注记独占一枚候选槽
     */
    fun plan(
        notes: List<SideNote>,
        maxSlots: Int = DEFAULT_MAX_SLOTS,
        mergeSameChapter: Boolean = DEFAULT_MERGE_SAME_CHAPTER,
    ): SlotOutcome {
        val traces = mutableListOf<SlotTrace>()
        var invalid = 0
        val seenIds = mutableSetOf<String>()
        val valid = mutableListOf<SideNote>()

        for (note in notes) {
            // 脏章序：章节序号 <0 无对应正文，剔除留痕。
            if (note.chapterIndex < 0) {
                invalid++
                traces += SlotTrace(note.noteId, note.chapterIndex, "章节序号越界（<0），剔除留痕")
                continue
            }
            // 脏页号：页序号 <0 无对应版面，剔除留痕。
            if (note.pageIndex < 0) {
                invalid++
                traces += SlotTrace(note.noteId, note.chapterIndex, "页序号越界（<0），剔除留痕")
                continue
            }
            // 脏落点：字位 <0 不吸附任何字，剔除留痕。
            if (note.lineOffset < 0) {
                invalid++
                traces += SlotTrace(note.noteId, note.chapterIndex, "落点下标为负，剔除留痕")
                continue
            }
            // 空身份：noteId 空白无法回显注记身份，剔除留痕。
            if (note.noteId.isBlank()) {
                invalid++
                traces += SlotTrace(note.noteId, note.chapterIndex, "注记 id 空白，剔除留痕")
                continue
            }
            // 重复 id：同一批注重复落位只留首现，后续判重剔除。
            if (!seenIds.add(note.noteId)) {
                invalid++
                traces += SlotTrace(note.noteId, note.chapterIndex, "重复 noteId，保留首现")
                continue
            }
            valid += note
        }

        // 容量非法回落缺省：避免调用方传 0 / 负数导致全量降级。
        val capacity = if (maxSlots < 1) DEFAULT_MAX_SLOTS else maxSlots

        // 分组：开合并按章序号并枚；关合并每条自成一组。组内顺序即入参先后。
        val groups: List<List<SideNote>> = if (mergeSameChapter) {
            valid.groupBy { it.chapterIndex }.values.toList()
        } else {
            valid.map { listOf(it) }
        }

        // 组间确定性排序：章序 → 首落点 → 首 id；避免哈希遍历顺序污染输出。
        val ordered = groups.sortedWith(
            compareBy(
                { it.first().chapterIndex },
                { it.first().lineOffset },
                { it.first().noteId },
            ),
        )

        val head = ordered.take(capacity)
        val overflow = ordered.drop(capacity)

        val slots = mutableListOf<SideSlot>()
        head.forEachIndexed { index, group ->
            slots += SideSlot(
                slotIndex = index,
                chapterIndex = group.first().chapterIndex,
                pageIndex = group.first().pageIndex,
                count = group.size,
                noteIds = group.map { it.noteId },
                firstOffset = group.first().lineOffset,
                downgraded = false,
            )
        }

        // 超容量降级：溢出各池并入末位一枚计数槽；逐条留痕，身份不丢。
        val pooledOverflow = overflow.flatten()
        var downgradedCount = 0
        if (pooledOverflow.isNotEmpty()) {
            val anchor = pooledOverflow.first()
            slots += SideSlot(
                slotIndex = slots.size,
                chapterIndex = anchor.chapterIndex,
                pageIndex = anchor.pageIndex,
                count = pooledOverflow.size,
                noteIds = pooledOverflow.map { it.noteId },
                firstOffset = anchor.lineOffset,
                downgraded = true,
            )
            downgradedCount = pooledOverflow.size
            for (note in pooledOverflow) {
                traces += SlotTrace(note.noteId, note.chapterIndex, "超出槽位容量，降级为计数槽")
            }
        }

        val headNotes = head.sumOf { it.size }
        val report = SlotReport(
            inputCount = notes.size,
            allocatedSlots = head.size,
            mergedNotes = headNotes - head.size,
            downgradedCount = downgradedCount,
            invalidDropped = invalid,
            traces = traces,
        )
        return SlotOutcome(slots, report)
    }
}
