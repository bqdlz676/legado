package io.legado.app.core.search.orchestra.merge

/**
 * 合并留痕（不可变快照）：去重了多少、按书 / 全局各裁掉多少，供排查与上层展示「共命中 N 条」。
 *
 * 〔口径〕
 * - [inputCount]：进入合并的原始条数（含重复）。
 * - [dedupCount]：被同位置重复命中合并掉的条数；= 输入数 - 去重后条数。
 * - [perBookKept]：去重后按书保留条数，键为 bookId；未出现的书不入表。
 * - [trimmedByBook]：每书上限裁剪掉的条数（MergeLimit 回填）。
 * - [trimmedGlobal]：全局上限裁剪掉的条数（MergeLimit 回填）。
 *
 * 〔边界〕留痕只记计数与分组，不回挂被裁条目本体；纯数据、无 IO、无随机。
 */
data class MergeTrace(
    val inputCount: Int,
    val dedupCount: Int,
    val perBookKept: Map<String, Int>,
    val trimmedByBook: Int = 0,
    val trimmedGlobal: Int = 0,
) {
    /** 去重后（尚未裁剪）的保留条数。 */
    val keptAfterDedup: Int get() = inputCount - dedupCount

    /** 最终被合并 / 裁剪丢弃的总条数。 */
    val droppedTotal: Int get() = dedupCount + trimmedByBook + trimmedGlobal

    /** 回填裁剪计数，返回新快照；不改动本实例。 */
    fun withTrim(byBook: Int, global: Int): MergeTrace =
        copy(trimmedByBook = byBook, trimmedGlobal = global)
}
