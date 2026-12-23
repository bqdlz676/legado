package io.legado.app.core.source.clean

/**
 * 相邻重复行合并器（纯列表处理，纯 JVM）。
 *
 * 〔为什么只去重相邻、不做全局去重〕正文里同一句对白、同一句定场诗在不同章节反复出现
 * 是正常行文；全局去重会把后文真正重复的段落也抹掉，破坏阅读完整性。书源噪音里最常见
 * 的重复是抓取时同一行被连续写入两遍（翻页重叠、模板重复插行），这类重复一定相邻。
 * 故口径锁定「相邻逐行相等才合并，保留首次出现」，非相邻的相同行原样保留。
 *
 * 〔匹配口径〕整行字面相等（区分大小写、不忽略空白）；比较前不做二次清洗，
 * 清洗在流水线前序 [TextCleaner] 完成。空行相邻同样合并。
 */
object DuplicateLineRemover {

    /**
     * 合并相邻重复行：与上一保留行完全相等的行跳过，其余按原序保留。
     *
     * @param lines 原始行列表；本函数不修改入参
     * @return 相邻重复坍缩一行后的新列表，顺序与首次出现一致
     */
    fun dedupe(lines: List<String>): List<String> {
        val out = mutableListOf<String>()
        for (line in lines) {
            if (out.isEmpty() || out.last() != line) out.add(line)
        }
        return out
    }
}
