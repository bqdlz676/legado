package io.legado.app.core.text.glossary

/**
 * 一个词条数据源的纯描述（不含任何 IO）。
 *
 * 为什么纯数据：列位、配额、最短词长都是台账契约的一部分，随源清单一并登记；装载动作
 * 归 [GlossaryEntryLoader]，本件被 Catalog、缓存签名、单测夹具复用而不绑定读文件方式。
 * 列序以各 TSV 文件头 `#` 行为准，[termColumn] / [idColumn] 均为零基下标；[idColumn]
 * 为 null 时词条自身即 id（无独立标识列的台账，如度量、古地名坐标表）。
 */
data class GlossarySource(

    /** 源标识，如 `allusion_lemma`；统计与失败留痕按此回查。 */
    val id: String,

    /** 本源归属类别。 */
    val kind: GlossaryKind,

    /** 台账相对路径（相对 assets 根；实际读取由注入的 LineReader 解析）。 */
    val relPath: String,

    /** 词条列下标（表头第几列）。 */
    val termColumn: Int,

    /** 标识列下标；null 表示无独立 id 列，回退用词条文本。 */
    val idColumn: Int? = null,

    /** 建索引最多收录条数；大表按配额截断，不整表入内存。 */
    val quota: Int,

    /** 词条最短长度；短于该长度的行计为坏行跳过，避免单字专名误命中。 */
    val minTermLen: Int = DEFAULT_MIN_TERM_LEN,
) {

    companion object {
        /** 默认最短词长：单字词在古籍正文里歧义过大，默认不收入索引。 */
        const val DEFAULT_MIN_TERM_LEN: Int = 2
    }
}
