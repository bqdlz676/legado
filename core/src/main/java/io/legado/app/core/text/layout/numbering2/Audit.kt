package io.legado.app.core.text.layout.numbering2

/**
 * 正文引用：种类、章号、编号。
 *
 * @property kind 被引种类。
 * @property chapter 章号；null 同缺章号口径归 0 比对。
 * @property number 被引编号（1 基）。
 */
data class Ref(
    val kind: Kind,
    val chapter: Int?,
    val number: Int,
)

/**
 * 缺号留痕：某种类某章应有 1..max，缺号列表。
 *
 * @property missing 缺失的编号（1 基）。
 */
data class Gap(
    val kind: Kind,
    val chapter: Int,
    val missing: List<Int>,
)

/**
 * 重复号留痕：同种类同章同一编号出现多处，两处（及以上）入参序号。
 *
 * @property positions 重复条目的 [AssignedEntry.slot] 列表。
 */
data class Duplicate(
    val kind: Kind,
    val chapter: Int,
    val number: Int,
    val positions: List<Int>,
)

/**
 * 章内乱序留痕：同组后一条编号小于前一条。
 *
 * @property slot 乱序条目的入参序号。
 * @property previous 同组前一条编号。
 * @property actual 本条编号。
 */
data class OutOfOrder(
    val kind: Kind,
    val chapter: Int,
    val slot: Int,
    val previous: Int,
    val actual: Int,
)

/**
 * 悬空引用留痕：正文引用找不到对应编号；悬空引用不许静默丢弃。
 *
 * @property refSlot 引用在 refs 表中的序号（0 基）。
 */
data class DanglingRef(
    val kind: Kind,
    val chapter: Int,
    val number: Int,
    val refSlot: Int,
)

/**
 * 核对报告：四类问题清单与全通过标记。
 *
 * @property clean 四类清单全空才为真；任一问题存在即假。
 */
data class AuditReport(
    val gaps: List<Gap>,
    val duplicates: List<Duplicate>,
    val outOfOrder: List<OutOfOrder>,
    val danglingRefs: List<DanglingRef>,
    val clean: Boolean,
)

/**
 * 编号核对内核：纯函数，不回写分配结果；只出问题清单与留痕，不重排编号。
 *
 * 〔口径〕缺号按「同种类同章 1..max 连续」判；重复号按种类+章+编号同键判；
 * 乱序按入参顺序同组前后比较；悬空引用按种类+章+编号在分配表中查不到判。
 */
object NumberingAudit {

    /**
     * 核对一趟分配结果与正文引用表。
     *
     * @param entries 分配后的编号条目。
     * @param refs 正文引用表；空表不产悬空留痕。
     */
    fun audit(entries: List<AssignedEntry>, refs: List<Ref> = emptyList()): AuditReport {
        val gaps = collectGaps(entries)
        val duplicates = collectDuplicates(entries)
        val outOfOrder = collectOutOfOrder(entries)
        val danglingRefs = collectDangling(entries, refs)

        val clean = gaps.isEmpty() && duplicates.isEmpty() &&
            outOfOrder.isEmpty() && danglingRefs.isEmpty()
        return AuditReport(gaps, duplicates, outOfOrder, danglingRefs, clean)
    }

    /** 缺号：组内取最大值，1..max 中未出现的号即缺号。 */
    private fun collectGaps(entries: List<AssignedEntry>): List<Gap> =
        entries.groupBy { it.kind to it.chapter }.mapNotNull { (key, group) ->
            val numbers = group.map { it.number }.toSet()
            val max = numbers.maxOrNull() ?: return@mapNotNull null
            val missing = (1..max).filter { it !in numbers }
            if (missing.isEmpty()) null else Gap(key.first, key.second, missing)
        }

    /** 重复号：同种类同章同编号出现两次及以上，记各处入参序号。 */
    private fun collectDuplicates(entries: List<AssignedEntry>): List<Duplicate> =
        entries.groupBy { Triple(it.kind, it.chapter, it.number) }
            .mapNotNull { (key, group) ->
                if (group.size < 2) {
                    null
                } else {
                    Duplicate(key.first, key.second, key.third, group.map { it.slot })
                }
            }

    /** 乱序：同组按入参顺序，后一条编号小于前一条即乱序。 */
    private fun collectOutOfOrder(entries: List<AssignedEntry>): List<OutOfOrder> {
        val lastByGroup = mutableMapOf<Pair<Kind, Int>, Int>()
        val out = mutableListOf<OutOfOrder>()
        for (entry in entries) {
            val key = entry.kind to entry.chapter
            val previous = lastByGroup[key]
            if (previous != null && entry.number < previous) {
                out += OutOfOrder(
                    kind = entry.kind,
                    chapter = entry.chapter,
                    slot = entry.slot,
                    previous = previous,
                    actual = entry.number,
                )
            }
            lastByGroup[key] = entry.number
        }
        return out
    }

    /** 悬空引用：种类+章+编号在分配表中查不到，逐条留痕不许静默。 */
    private fun collectDangling(
        entries: List<AssignedEntry>,
        refs: List<Ref>,
    ): List<DanglingRef> {
        val indexed = entries.map { Triple(it.kind, it.chapter, it.number) }.toSet()
        return refs.mapIndexedNotNull { refSlot, ref ->
            val chapter = ref.chapter ?: 0
            val hit = Triple(ref.kind, chapter, ref.number) in indexed
            if (hit) null else DanglingRef(ref.kind, chapter, ref.number, refSlot)
        }
    }
}
