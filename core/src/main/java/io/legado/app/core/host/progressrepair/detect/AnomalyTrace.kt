package io.legado.app.core.host.progressrepair.detect

/**
 * 扫描留痕：检查条数、命中条数、跳过原因；不可变值语义。
 *
 * @property checkedCount 本次扫描纳入比对的快照对数。
 * @property hitCount 命中异常的条数。
 * @property skippedReasons 被跳过的快照对及原因（缺件 / 空白书号 / 非同书 / 时刻超前），逐条可回源。
 */
data class AnomalyTrace(
    val checkedCount: Int,
    val hitCount: Int,
    val skippedReasons: List<String>,
) {
    /** 被跳过的快照对数；跳过原因逐条记录，不合并成一句。 */
    val skippedCount: Int get() = skippedReasons.size

    companion object {
        /** 空批留痕：零检查、零命中、无跳过原因，供汇总兜底。 */
        val EMPTY = AnomalyTrace(0, 0, emptyList())

        /** 一对快照因单一原因被跳过：检查 1、命中 0、原因入痕。 */
        fun skipped(reason: String): AnomalyTrace = AnomalyTrace(1, 0, listOf(reason))
    }
}
