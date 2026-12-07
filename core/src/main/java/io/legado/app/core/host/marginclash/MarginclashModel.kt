package io.legado.app.core.host.marginclash

/**
 * 单条批注纵向区间：id 标识，top 为上沿，height 为高度，区间为 [top, top+height)。
 * 为什么用左闭右开：相邻区间在边界相接不算重叠，与排版换行的像素口径一致。
 */
data class MarginclashNote(
    val id: Int,
    val top: Int,
    val height: Int
)

/** 外移后的单条记录：originalTop 原上沿，finalTop 重排后上沿，delta 下移距离。 */
data class ShiftedEntry(
    val id: Int,
    val originalTop: Int,
    val finalTop: Int,
    val delta: Int
)

/**
 * 冲突排布输入：notes 全部批注，minGap 相邻注文之间至少留的纵向间距；nowMs 时刻入参。
 * 为什么 minGap 走入参：不同字号与行高要求的间距不同，内核不写死。
 */
data class MarginclashInput(
    val notes: List<MarginclashNote>,
    val minGap: Int,
    val nowMs: Long
)

/**
 * 冲突排布结果四态，禁 null 兜底。
 * Ready 给出重叠对数与逐条外移记录；Degraded 超出单页条数上限，截断保留前若干条；
 * Empty 没有批注；Failed 入参非法。
 */
sealed class MarginclashResult {

    /** Ready：overlapPairs 原始区间互相重叠的对数；shifted 为发生下移的条目；maxShift 最大下移距离。 */
    data class Ready(
        val overlapPairs: Int,
        val shifted: List<ShiftedEntry>,
        val maxShift: Int,
        val movedCount: Int,
        val nowMs: Long
    ) : MarginclashResult()

    /** Degraded：kept 为截断后参与排布的条目，droppedCount 被丢弃条数，reasonKey 给提示。 */
    data class Degraded(
        val kept: List<ShiftedEntry>,
        val droppedCount: Int,
        val reasonKey: String,
        val nowMs: Long
    ) : MarginclashResult()

    /** Empty：批注列表为空，不存在冲突可排。 */
    data class Empty(
        val reasonKey: String,
        val nowMs: Long
    ) : MarginclashResult()

    /** Failed：入参非法，code 区分类别。 */
    data class Failed(
        val code: Int,
        val reasonKey: String,
        val nowMs: Long
    ) : MarginclashResult()
}

/** 文案键、上限与错误码集中处。 */
object MarginclashKey {
    const val MAX_NOTES = 64
    const val CODE_GAP_NEGATIVE = 1
    const val CODE_NOTE_NEGATIVE = 2
    const val CODE_DUP_ID = 3
    const val KEY_GAP_NEGATIVE = "marginclash.gap_negative"
    const val KEY_NOTE_NEGATIVE = "marginclash.note_negative"
    const val KEY_DUP_ID = "marginclash.dup_id"
    const val KEY_NOTE_EMPTY = "marginclash.note_empty"
    const val KEY_TOO_MANY = "marginclash.too_many"
}
