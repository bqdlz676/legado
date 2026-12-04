package io.legado.app.core.text.layout.readpos

/**
 * 取回位置回执。
 *
 * @property slot 命中槽；未命中为 null（交上层走首页，本层不伪造位置）。
 * @property hit 书号在台账中命中。
 * @property miss 书号不存在；返 null。
 * @property chapterOnly 命中但 pageIndex <0：只能落章首，界面须明示。
 * @property staleStamp 槽时间戳为 0：时间不可信，位置仍可用。
 */
data class RestoreResult(
    val slot: Slot?,
    val hit: Boolean,
    val miss: Boolean,
    val chapterOnly: Boolean,
    val staleStamp: Boolean,
)

/**
 * 从台账取回某书上次读到的位置。
 *
 * 为什么未命中返 null 而不造默认槽：伪造一个章首位置会把读者跳错章；未命中交上层
 * 走首页流程，本层只如实报告命中与否。
 */
object Restore {

    /**
     * @param ledger 台账；null 视为未命中。
     * @param bookKey 书号；空白视为未命中。
     * @param stats 可选统计记账。
     */
    fun restore(ledger: Ledger?, bookKey: String, stats: ReadPosStats? = null): RestoreResult {
        val slot = ledger?.slotFor(bookKey)
        if (slot == null || bookKey.isBlank()) {
            stats?.recordMiss()
            return RestoreResult(
                slot = null,
                hit = false,
                miss = true,
                chapterOnly = false,
                staleStamp = false,
            )
        }

        val chapterOnly = slot.noPage
        val staleStamp = slot.stampMs <= 0L
        stats?.let {
            it.recordHit()
            if (chapterOnly) it.recordChapterOnly()
            if (staleStamp) it.recordStaleStamp()
        }
        return RestoreResult(
            slot = slot,
            hit = true,
            miss = false,
            chapterOnly = chapterOnly,
            staleStamp = staleStamp,
        )
    }
}
