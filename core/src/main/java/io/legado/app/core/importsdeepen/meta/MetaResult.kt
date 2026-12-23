package io.legado.app.core.importsdeepen.meta

/**
 * 元数据抽取结论：三项字段 + 各自兜底标记 + 留痕列表。
 *
 * 为什么兜底标记单独成字段：上层要区分「真抓到作者」与「兜底未知」，决定后续是否再去
 * 文件名 / 目录名补抓；只看字段值分不清这两种来源。
 */
data class MetaResult(
    val title: String,
    val author: String,
    val intro: String,
    /** 书名是否走了「未知」兜底。 */
    val titleUnknown: Boolean,
    /** 作者是否走了「未知」兜底。 */
    val authorUnknown: Boolean,
    /** 简介是否走了「未知」兜底。 */
    val introUnknown: Boolean,
    val notes: List<MetaNote>,
) {
    companion object {
        /** 兜底常量：抓不到一律给同一份「未知」，不在各处写裸串，口径统一。 */
        const val UNKNOWN = "未知"
    }
}
