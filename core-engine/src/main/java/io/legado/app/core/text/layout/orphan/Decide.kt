package io.legado.app.core.text.layout.orphan

/** 整页裁决状态。 */
enum class DecisionStatus {

    /** 整段挪页：段长不超过整页，整段顺延下一页，不在本页留残片。 */
    MOVED,

    /** 就地拆：整段比整页长，本页留段首、下一页接段末，两侧不破下限。 */
    SPLIT,

    /** 放宽收口：多段互挤在原下限下无解，按段长降序逐个把下限放到 1 行后落版。 */
    RELAXED,
}

/**
 * 一页内待裁段落：段落本身 + 本页槽位。
 *
 * @property paragraph 待裁段落。
 * @property linesOnPage 本段当前在本页占的槽位行数；供上层回贴挪页前后的页位变化，
 * 裁决分类本身只认 [Paragraph.totalLines] 与规格下限。
 */
data class PendingParagraph(
    val paragraph: Paragraph,
    val linesOnPage: Int,
)

/**
 * 单段裁决回执。
 *
 * @property paragraphId 对应段落 [Paragraph.id]。
 * @property status 裁决状态。
 * @property affectedLines 处置涉及行数：MOVED 为整段行数；SPLIT 为本页保留的段首行数；
 * RELAXED 为放宽后本页保留行数（下限 1 行）。
 */
data class Decision(
    val paragraphId: String,
    val status: DecisionStatus,
    val affectedLines: Int,
)

/**
 * 整页裁决结果。
 *
 * @property decisions 各段裁决，次序与入参 pending 一致，不返回空集。
 * @property relaxedCount 被放宽收口的段落数。
 * @property relaxationSteps 放宽轮数；每轮只放宽一段，上界为待裁段数，保证收敛不死循环。
 */
data class DecisionResult(
    val decisions: List<Decision>,
    val relaxedCount: Int,
    val relaxationSteps: Int,
)

/**
 * 一页待裁段落统一裁决：先整段挪，挪不动就地拆，多段互挤无解再按段长降序放宽到 1 行。
 *
 * 〔页内余量口径〕挪走的段落不占本页；就地拆的段首组要占本页槽位，余量按段首下限递减。
 * 余量放不下段首组、或段末接不齐下限的段落进放宽池。
 * 〔收敛口径〕放宽一轮只动一段，段长按长到短排；下限地板是 1 行，所有段放宽完必然落版，
 * 循环上界即待裁段数，不许死循环、不许返回空裁决。
 */
object Decide {

    /**
     * @param spec 孤行寡行规格。
     * @param pending 本页待裁段落；空集安全返回空结果。
     */
    fun decide(spec: OrphanSpec, pending: List<PendingParagraph>): DecisionResult {
        if (pending.isEmpty()) {
            return DecisionResult(emptyList(), relaxedCount = 0, relaxationSteps = 0)
        }

        val head = spec.minHeadLines
        val tail = spec.minTailLines
        val page = spec.pageLines

        val ordered = arrayOfNulls<Decision>(pending.size)
        val relaxPool = mutableListOf<Int>()
        var roomOnPage = page

        pending.forEachIndexed { index, item ->
            val total = item.paragraph.totalLines
            when {
                total <= 0 -> ordered[index] = Decision(item.paragraph.id, DecisionStatus.MOVED, 0)

                // 短于段首下限：短段不拆，整段跟着走。
                total < head -> ordered[index] = Decision(item.paragraph.id, DecisionStatus.MOVED, total)

                // 整段放得进一页：优先整段挪页，不在本页留残片。
                total <= page -> ordered[index] = Decision(item.paragraph.id, DecisionStatus.MOVED, total)

                else -> {
                    // 整段超页：就地拆，本页留段首 head 行，下一页段末不得低于 tail 行；
                    // 本页余量放不下段首组时进放宽池，交给多段互挤收口。
                    val tailAfterHead = total - head
                    if (tailAfterHead >= tail && roomOnPage >= head) {
                        ordered[index] = Decision(item.paragraph.id, DecisionStatus.SPLIT, head)
                        roomOnPage -= head
                    } else {
                        relaxPool.add(index)
                    }
                }
            }
        }

        // 无解池按段长降序：先放宽最长段（它最容易挤占邻段，是互挤死锁的主因）。
        val relaxed = relaxPool.sortedByDescending { pending[it].paragraph.totalLines }
        var steps = 0
        for (index in relaxed) {
            steps += 1
            val total = pending[index].paragraph.totalLines
            val affected = if (total >= 2) 1 else total.coerceAtLeast(0)
            ordered[index] = Decision(pending[index].paragraph.id, DecisionStatus.RELAXED, affected)
        }

        return DecisionResult(
            decisions = ordered.map { it!! },
            relaxedCount = relaxed.size,
            relaxationSteps = steps,
        )
    }
}
