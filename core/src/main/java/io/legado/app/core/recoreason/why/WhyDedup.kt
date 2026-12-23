package io.legado.app.core.recoreason.why

/**
 * 理由去重结果回执。纯 JVM 只读数据。
 *
 * @param kept 去重后队列；顺序与输入首次出现顺序一致，非重复件不丢。
 * @param droppedCount 被归一化文案判重丢弃的条数；保留首次出现的一条。
 */
data class WhyDedupResult(
    val kept: List<WhyReason>,
    val droppedCount: Int,
)

/**
 * 理由去重件：按归一化文案判重，保首条。纯函数，不修改入参列表。
 *
 * 〔口径〕
 * 1. 归一化：修剪首尾空白、把连续空白折叠成单个空格；不做大小写折叠——
 *    英文理由大小写可能承载语义，中文本无大小写，避免过度归一误删异文；
 * 2. 同归一化文案只保留首次出现的一条；后到重复件丢弃计数，不覆盖首条文案；
 * 3. 判重只看文案，factorKey / id 不同但文案相同仍算重复：界面上同句理由重复出现
 *    对用户是噪声，因子出处差异由回执字段保留，不靠重复句子占位。
 */
object WhyDedup {

    /** 连续 ASCII 空白折叠为单个空格；全角空格属上层文案规范，本件不展开处理。 */
    private val WHITESPACE_RUN = Regex("\\s+")

    /**
     * 跑一轮理由去重。
     *
     * @param reasons 待去重理由队列；空表直接返空回执
     * @return 去重回执，含保留队列与丢弃条数
     */
    fun dedupe(reasons: List<WhyReason>): WhyDedupResult {
        val seen = mutableSetOf<String>()
        val kept = mutableListOf<WhyReason>()
        var dropped = 0

        for (reason in reasons) {
            val normalized = normalize(reason.text)
            if (!seen.add(normalized)) {
                // 重复文案：丢弃后到者，首条资料保留；计数供回放核对。
                dropped += 1
                continue
            }
            kept.add(reason)
        }

        return WhyDedupResult(kept = kept.toList(), droppedCount = dropped)
    }

    /** 文案归一：折叠连续空白并修剪；判重与留痕共用同一口径。 */
    private fun normalize(text: String): String =
        text.trim().replace(WHITESPACE_RUN, " ")
}
