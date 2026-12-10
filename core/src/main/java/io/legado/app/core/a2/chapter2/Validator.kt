package io.legado.app.core.a2.chapter2

/**
 * 待校验切片：一章在全文里的区间 [start, end)。
 *
 * @param ordinal 章顺序号
 * @param start 区间起点（含）
 * @param end 区间终点（不含）
 * @param content 章正文；空串对应空章
 */
data class Slice(
    val ordinal: Int,
    val start: Int,
    val end: Int,
    val content: String,
)

/**
 * 校验后的切片：区间已钳回合法边界，标记位保留原始问题结论。
 *
 * @param overlap 与前章区间重叠或自身越界；区间已钳回前章边界 / 全书终点
 * @param emptyChapter 空章：钳制后起点等于终点，单列保留不丢弃
 * @param orderBroken 章序非单调：当前 ordinal 未超过前一章
 */
data class ValidatedSlice(
    val ordinal: Int,
    val start: Int,
    val end: Int,
    val overlap: Boolean,
    val emptyChapter: Boolean,
    val orderBroken: Boolean,
)

/**
 * 校验结果快照。
 *
 * @param slices 校验后切片序列
 * @param totalLength 全书总字数；<0 表示长度未就绪，跳过越界钳制
 */
data class ValidationOutcome(
    val slices: List<ValidatedSlice>,
    val totalLength: Int,
)

/**
 * 切分结果校验：章序单调、区间不重叠、空章单列。
 *
 * 为什么校验与归并分层：契约层回答「候选章合不合格」，本层回答「切片区间
 * 落得对不对」；两层输入口径不同（章长 vs 区间），混在一起会让一次误判
 * 同时改写章型与边界，对账时分不清是哪层出的问题。
 */
object Validator {

    /**
     * 校验切片序列。
     *
     * @param slices 待校验切片；按出现次序传入
     * @param totalLength 全书总字数；<0 跳过越界检查
     */
    fun validate(slices: List<Slice>, totalLength: Int): ValidationOutcome {
        var previousEnd = 0
        var previousOrdinal = -1
        val validated = mutableListOf<ValidatedSlice>()

        for (slice in slices) {
            var start = slice.start
            var end = slice.end
            var overlap = false
            val orderBroken = slice.ordinal <= previousOrdinal

            if (start < previousEnd) {
                // 重叠钳回：起点拉到前章终点，不保留两段正文互相压着的区间。
                overlap = true
                start = previousEnd
            }
            if (end < start) {
                // 起点被钳回后终点可能落在起点之前，先把终点托回起点，避免倒区间。
                end = start
            }
            if (totalLength >= 0 && end > totalLength) {
                // 越界钳回：终点截到全书长度；越界与重叠同属区间错位，共用 overlap 标记。
                overlap = true
                end = totalLength
            }

            val emptyChapter = end <= start
            validated.add(
                ValidatedSlice(
                    ordinal = slice.ordinal,
                    start = start,
                    end = end,
                    overlap = overlap,
                    emptyChapter = emptyChapter,
                    orderBroken = orderBroken,
                ),
            )
            previousEnd = end
            previousOrdinal = slice.ordinal
        }

        return ValidationOutcome(slices = validated, totalLength = totalLength)
    }
}
