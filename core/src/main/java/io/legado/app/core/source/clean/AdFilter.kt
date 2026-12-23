package io.legado.app.core.source.clean

/**
 * 广告行过滤器：子串命中 + 短行无汉字兜底（纯字符串判定，纯 JVM）。
 *
 * 〔判定口径〕一行被判为广告行（应丢弃）当且仅当满足任一：
 * - 命中构造时传入的任一广告子串（字面包含，大小写敏感，不做正则）；
 * - 去首尾空白后长度 < 2，且整行不含汉字——这类残片多是标签碎渣、页码符号或分隔星号，
 *   不承载正文语义。含单个汉字（如「一」）的短行保留，不误伤独字短句。
 *
 * 〔为什么用子串而不是正则〕广告词表多为固定话术（书名推广、群号、水印尾巴），子串
 * 足够且成本可控；复杂模式归规则引擎。空模式条目在构造时滤除，不参与匹配。
 *
 * 〔边界口径〕入参列表不被修改；判定不抛异常；词表为空时只剩短行兜底规则。
 *
 * @param patterns 广告子串表；空串条目忽略
 */
class AdFilter(patterns: List<String>) {

    private val patterns: List<String> = patterns.filter { it.isNotEmpty() }

    /**
     * 判定单行是否应丢弃。
     *
     * @param line 待判行（不要求先清洗；内部会去首尾空白再判短行）
     * @return true 表示该行是广告 / 碎渣行，应从正文剔除
     */
    fun shouldDrop(line: String): Boolean {
        if (patterns.any { line.contains(it) }) return true
        val trimmed = line.trim()
        return trimmed.length < 2 && !hasHan(trimmed)
    }

    /** 批量过滤：保留所有 [shouldDrop] 为 false 的行，顺序与入参一致。 */
    fun filter(lines: List<String>): List<String> = lines.filterNot { shouldDrop(it) }

    /** 是否含 CJK 统一表意文字（基本区 U+4E00..U+9FFF）；扩展区字符本件不纳入。 */
    private fun hasHan(text: String): Boolean = text.any { it in '\u4e00'..'\u9fff' }
}
