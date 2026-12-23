package io.legado.app.core.imports.dup

/**
 * 判重阈值组。
 * 为什么做成可注入数据类：不同书库对同名异书的容忍度不同，阈值不能写死在裁决器里；
 * 调用方可按宽松/严格两套口径注入，裁决器本身保持无状态。
 */
data class DupThresholds(
    /** 标题相似度下限（字符集 Jaccard，0~1），达到才算标题对上。 */
    val titleMin: Double = 0.8,

    /** 作者相似度下限，达到才算作者对上。 */
    val authorMin: Double = 0.8,

    /** 字数差异容忍比：|差|/max(字数) ≤ 此值视为字数相符。 */
    val wordCountRatio: Double = 0.15,

    /** 降级路径（标题 + 首段指纹）下首段相似度下限。 */
    val fingerprintMin: Double = 0.8,
) {
    companion object {
        /** 缺省阈值：日常书架判重口径；严格口径由调用方另造实例覆盖。 */
        val default: DupThresholds = DupThresholds()
    }
}
