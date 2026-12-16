package io.legado.app.core.text.layout.inline

/**
 * 页末截断续接结果（不可变）。
 *
 * @property here 本页能放下的片段，保持原序。
 * @property next 推到下一页的剩余片段，保持原序。
 * @property splitAt 截断点在原切片序列中的下标：here = [0, splitAt)，next = [splitAt, size)；
 *   整片放下时 splitAt == slices.size。
 * @property pushed 整块被推走的占位片段；放不下的占位整块不切，与后续片段一起进 next。
 * @property fits 整行是否全部放下；false 时 next 非空。
 */
data class Continuation(
    val here: List<InlineSlice>,
    val next: List<InlineSlice>,
    val splitAt: Int,
    val pushed: List<InlineSlice>,
    val fits: Boolean,
)

/**
 * 页末续接裁决器：按剩余可容行数把片段序列切成「本页 / 下一页」。
 *
 * 〔续接口径〕
 * 1. 顺序遍历，逐片累加已用行数；容量为非正时第一片即推走，不留半空槽硬塞。
 * 2. 占位整块不切：当前占位整高放不下剩余容量时，占位本身标 pushed，
 *   连同其后所有片段一起推到下一页，不在占位中间劈半（劈半即图压字 / 表断行）。
 * 3. 正文片段在本层也以片段为界推走；片段内部再按字回折归 linebreak 兄弟层，
 *   本层不做单字回流，避免两套回折口径互相打架。
 */
object SliceContinuation {

    /**
     * 按剩余行数切分片段序列。
     *
     * @param slices 整行切片序列，须保持原文序。
     * @param capacityRows 本页剩余可容行数；非正视为零容量，第一片即推走。
     */
    fun split(slices: List<InlineSlice>, capacityRows: Int): Continuation {
        var remaining = capacityRows
        var splitAt = slices.size
        val pushed = ArrayList<InlineSlice>()

        for (index in slices.indices) {
            val slice = slices[index]
            if (slice.rows <= remaining) {
                remaining -= slice.rows
            } else {
                splitAt = index
                // 只有占位记整块推走；正文片越界归下一页，但不占 pushed 桶。
                if (slice.kind != InlineKind.BODY) pushed += slice
                break
            }
        }

        val here = slices.subList(0, splitAt).toList()
        val next = slices.drop(splitAt)
        return Continuation(
            here = here,
            next = next,
            splitAt = splitAt,
            pushed = pushed,
            fits = next.isEmpty(),
        )
    }
}
