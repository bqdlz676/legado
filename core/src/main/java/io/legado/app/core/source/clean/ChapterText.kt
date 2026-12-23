package io.legado.app.core.source.clean

/**
 * 章节文本快照：标题 + 正文（纯数据，不含平台类型、不含 IO 句柄）。
 *
 * @param title 章节标题，已去首尾空白与全角空格
 * @param body 章节正文，行间以 `\n` 分隔，已走清洗流水线
 */
data class ChapterText(val title: String, val body: String)

/**
 * 规范化一章：标题去空白；正文按 **clean → filter → dedupe** 流水线处理。
 *
 * 〔流水线顺序为什么不可调换〕
 * 1. 先 [TextCleaner.clean] 去标签、归并空白与换行——不先洗净，广告子串可能被标签碎渣
 *    拆散而漏判；
 * 2. 再 [AdFilter.filter] 剔广告行与碎渣行——过滤前相邻重复尚未合并，避免重复行各自
 *    参与广告判定口径不一致；
 * 3. 最后 [DuplicateLineRemover.dedupe] 合并相邻重复——去重在过滤之后，被剔掉的行不会
 *    留在相邻比较里制造伪重复。
 *
 * @param c 原始章节快照；本函数不修改入参
 * @param ads 广告过滤器（由调用方按书源词表构造，本件不持有词表状态）
 * @return 规范化后的新 [ChapterText]
 */
fun normalize(c: ChapterText, ads: AdFilter): ChapterText {
    val cleanBody = TextCleaner.clean(c.body)
    val lines = cleanBody.split("\n")
    val filtered = ads.filter(lines)
    val deduped = DuplicateLineRemover.dedupe(filtered)
    return ChapterText(
        title = trimOuter(c.title),
        body = deduped.joinToString("\n"),
    )
}

/** 去首尾半角/全角空白；全角空格 U+3000 显式剥除，避免不同 trim 口径残留。 */
private fun trimOuter(raw: String): String {
    var text = raw.trim()
    while (text.startsWith("\u3000")) text = text.removePrefix("\u3000")
    while (text.endsWith("\u3000")) text = text.removeSuffix("\u3000")
    return text.trim()
}
