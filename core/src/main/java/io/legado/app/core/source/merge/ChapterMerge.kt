package io.legado.app.core.source.merge

import io.legado.app.core.source.clean.ChapterText

/**
 * 章节合并器：同名章节归并 + 相邻同标题正文拼接（纯列表处理，纯 JVM）。
 *
 * 〔两条口径，按位置关系区分〕
 * - **相邻同标题**：连续两章标题相同（翻页重叠、目录分段重复），正文拼接为一章，
 *   非空正文之间以 `\n` 连接；
 * - **非相邻同标题**：标题相同但中间隔了别的章节（多源串书、目录重复收录），
 *   保留正文较长者；长度相等时保留先到的一章，后到的丢弃。
 *
 * 〔顺序保持〕输出顺序按首次出现位置落位；被丢弃的短章不占位。标题比较按字面相等，
 * 不做归一化（大小写、空白差异归前序清洗层处理）。
 *
 * 〔边界口径〕空标题章节按同标题口径参与比较；入参不被修改；不抛异常。
 */
object ChapterMerge {

    /**
     * 合并章节列表。
     *
     * @param list 原始章节序列；顺序即目录顺序
     * @return 归并后的新序列，长度 ≤ 入参长度
     */
    fun merge(list: List<ChapterText>): List<ChapterText> {
        val out = mutableListOf<ChapterText>()
        for (ch in list) {
            val last = out.lastOrNull()
            when {
                last != null && last.title == ch.title ->
                    // 相邻同标题：正文拼接，原位更新
                    out[out.lastIndex] = last.copy(body = joinBody(last.body, ch.body))

                out.any { it.title == ch.title } -> {
                    // 非相邻同标题：保留正文较长者；平手保留先到者
                    val idx = out.indexOfFirst { it.title == ch.title }
                    val prev = out[idx]
                    if (ch.body.length > prev.body.length) out[idx] = ch
                }

                else -> out.add(ch)
            }
        }
        return out
    }

    /** 拼接两段正文：任一为空则取另一段；都非空以换行连接。 */
    private fun joinBody(a: String, b: String): String {
        if (a.isEmpty()) return b
        if (b.isEmpty()) return a
        return "$a\n$b"
    }
}
