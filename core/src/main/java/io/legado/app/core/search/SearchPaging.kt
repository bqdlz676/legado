package io.legado.app.core.search

/**
 * FU-225 搜索去重与分页（Compute，纯 JVM 内核；只落本文件与对应单测）。
 *
 * 为什么存在：多路召回（章节内 / 全书 / 历史词）汇入结果列表前，同一处正文位置
 * 可能被重复命中；跨源归并之后还需要按相关度排序、翻页切片。本件只做三件纯规则判定：
 * 同位置命中去重、去重后分页、两路已排序结果双路归并。不读索引、不起线程、不碰皮肤
 * 与渲染；召回打分归 [SearchRecallRanker]，片段切取归 [HitSnippetCutter]，本件只面向
 * 「命中列表」出清单与翻页游标。
 *
 * 〔去重口径〕去重键 = (docId, chapterIndex, lineIndex) 三元组；同键视为同一处命中。
 * 保留 score 最高者；score 相同保留先出现者；输出顺序按首次出现位置稳定排列。
 *
 * 〔分页口径〕先去重再分页；cursor 为去重后序列的 0 起始下标偏移。size ≤ 0 视为 1。
 * cursor 非法（< 0）或越界（> 去重后总数）夹取到合法区间，并强制 hasMore = false。
 *
 * 〔归并口径〕输入 a / b 各自已按 score 降序、同分按 docId 字典序升序；双路归并不重排
 * 输入内部顺序；score 与 docId 全同时按稳定序，a 先于 b。本件不去重。
 *
 * 〔边界〕空输入返回空表 / 空页；全重复去重后剩一条；跨页拼接（第 1 页尾 + 第 2 页首）
 * 等于去重后原序列，不丢不重。纯函数、确定性：同一输入两次调用逐字段一致；无 IO、无线程、
 * 无可变全局、无随机、不取时钟。
 */

/**
 * 一条检索命中（不可变纯数据）。
 *
 * @param docId 文档 / 书目标识；与章节、行下标共同定位一处正文
 * @param chapterIndex 章节序号（0 起始）
 * @param lineIndex 章节内行序号（0 起始）
 * @param score 相关度分值；越大越靠前；去重与归并的首要排序键
 * @param snippet 命中片段原文；去重保留某条时其 snippet 原样带走
 */
data class SearchHit(
    val docId: String,
    val chapterIndex: Int,
    val lineIndex: Int,
    val score: Int,
    val snippet: String,
)

/**
 * 一页检索结果（不可变纯数据）。
 *
 * @param items 本页命中；顺序与去重后序列一致
 * @param cursor 本页在去重后序列中的起始下标（非法 / 越界时已夹取）；下一页回传
 *   `cursor + items.size` 即可
 * @param hasMore 去重后序列在本页之后是否还有条目；cursor 非法 / 越界时恒 false
 * @param totalAfterDedup 去重后命中总数（跨页一致性基准）
 */
data class Page(
    val items: List<SearchHit>,
    val cursor: Int,
    val hasMore: Boolean,
    val totalAfterDedup: Int,
)

/** 去重键：同一处正文位置；data class 自带 equals / hashCode，可直接做 Map 键。 */
private data class HitKey(
    val docId: String,
    val chapterIndex: Int,
    val lineIndex: Int,
)

/**
 * 同位置命中去重。
 *
 * 规则：同 [HitKey] 视为同一条；保留 score 最高者；score 相同保留先出现者；
 * 输出按首次出现位置稳定排列。空输入返回空表。
 */
fun dedup(hits: List<SearchHit>): List<SearchHit> {
    // LinkedHashMap 保留首次出现顺序；值替换不挪动插入位置，保证输出稳定。
    val kept = LinkedHashMap<HitKey, SearchHit>()
    for (hit in hits) {
        val key = HitKey(hit.docId, hit.chapterIndex, hit.lineIndex)
        val existing = kept[key]
        when {
            existing == null -> kept[key] = hit
            hit.score > existing.score -> kept[key] = hit // 高分覆盖低分；同分保留先出现者
            else -> Unit // 同分或更低分：不替换，维持先出现者
        }
    }
    return kept.values.toList()
}

/**
 * 去重后分页。
 *
 * 规则：先 [dedup] 再切片；size ≤ 0 视为 1；cursor < 0 或 > 去重总数时夹取并置
 * hasMore = false；返回页的 `cursor` 为夹取后的起始下标。
 */
fun page(hits: List<SearchHit>, cursor: Int, size: Int): Page {
    val deduped = dedup(hits)
    val total = deduped.size
    // size 非法兜底为 1：0 / 负值一条也留不下，按最小合法页宽处理而不是抛异常。
    val pageSize = if (size <= 0) 1 else size
    val cursorValid = cursor in 0..total
    val clamped = cursor.coerceIn(0, total)
    val end = minOf(clamped + pageSize, total)
    // subList 是视图，toList 拷成独立快照，返回页不持有内部列表引用。
    val items = if (clamped >= total) emptyList() else deduped.subList(clamped, end).toList()
    // 游标非法 / 越界时不承诺后续页：夹取照给，hasMore 强制 false，避免上层误翻空页。
    val hasMore = cursorValid && end < total
    return Page(items = items, cursor = clamped, hasMore = hasMore, totalAfterDedup = total)
}

/**
 * 两路已排序结果双路归并。
 *
 * 规则：按 score 降序；同分按 docId 字典序升序；score 与 docId 全同时稳定保留
 * 输入先后（a 先于 b）。输入内部顺序不重排；本件不去重。任一为空返回另一路副本。
 */
fun mergeSorted(a: List<SearchHit>, b: List<SearchHit>): List<SearchHit> {
    val out = ArrayList<SearchHit>(a.size + b.size)
    var i = 0
    var j = 0
    while (i < a.size && j < b.size) {
        val x = a[i]
        val y = b[j]
        out += when {
            x.score > y.score -> a[i++]
            y.score > x.score -> b[j++]
            x.docId < y.docId -> a[i++] // 同分：docId 字典序升序
            y.docId < x.docId -> b[j++]
            else -> a[i++] // score 与 docId 全同：稳定序，a 先于 b
        }
    }
    while (i < a.size) out += a[i++]
    while (j < b.size) out += b[j++]
    return out
}
