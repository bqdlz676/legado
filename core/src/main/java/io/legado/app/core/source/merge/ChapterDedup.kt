package io.legado.app.core.source.merge

import io.legado.app.core.source.clean.ChapterText

/**
 * 按正文内容去重器（纯列表处理，纯 JVM）。
 *
 * 〔判定口径〕取每章正文前 [sampleLen] 个字作指纹：指纹相同即视为同一章，保留首次出现，
 * 后续相同指纹的章节丢弃；顺序按首次出现位置保持。用前缀采样而不是整篇比对，是为了
 * 避免长书逐字比较的成本，也容忍章节尾部被书源追加不同水印尾巴造成的全文差异。
 *
 * 〔边界口径〕
 * - [sampleLen] 为负按 0 处理；为 0 时指纹恒为空串，全部章节互判同章，只留首章——
 *   这是显式退化口径，调用方应传正数；
 * - 正文短于采样长度时，整篇正文即指纹；
 * - 标题不参与指纹判定，只看正文前缀；入参不被修改，不抛异常。
 */
object ChapterDedup {

    /**
     * 按正文前缀指纹去重。
     *
     * @param list 原始章节序列
     * @param sampleLen 前缀采样字数，默认 64
     * @return 去重后的新序列，保留首次出现
     */
    fun dedupByContent(list: List<ChapterText>, sampleLen: Int = 64): List<ChapterText> {
        val width = sampleLen.coerceAtLeast(0)
        val seen = mutableSetOf<String>()
        val out = mutableListOf<ChapterText>()
        for (ch in list) {
            val sample = ch.body.take(width)
            if (seen.add(sample)) out.add(ch)
        }
        return out
    }
}
