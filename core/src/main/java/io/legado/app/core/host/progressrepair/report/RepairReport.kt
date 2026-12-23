package io.legado.app.core.host.progressrepair.report

import io.legado.app.core.host.progressrepair.detect.AnomalyHit
import io.legado.app.core.host.progressrepair.detect.ProgressSnapshot
import io.legado.app.core.host.progressrepair.repair.RepairOption

/**
 * 一本书的修复报告：异常清单、选定档位、产出结果、判定理由；不可变值语义。
 *
 * @property bookId 归一化后的书 id。
 * @property anomalies 该书命中的异常清单；构造时复制为只读快照。
 * @property option 实际落档的修复档位。
 * @property result 修复后新记录；保持不动 / 无结果时为 null。
 * @property reason 判定与挑选理由，非空。
 * @property note 面向用户的短句解释，非空。
 */
data class RepairReport(
    val bookId: String,
    val anomalies: List<AnomalyHit>,
    val option: RepairOption,
    val result: ProgressSnapshot?,
    val reason: String,
    val note: String,
) {
    /** 命中异常条数。 */
    val anomalyCount: Int get() = anomalies.size

    /** 是否至少命中一条异常。 */
    val hasAnomaly: Boolean get() = anomalies.isNotEmpty()

    companion object {
        /** 构造报告；异常清单入参先复制，避免外部可变列表回写内部。 */
        fun of(
            bookId: String,
            anomalies: List<AnomalyHit>,
            option: RepairOption,
            result: ProgressSnapshot?,
            reason: String,
            note: String,
        ) = RepairReport(bookId, anomalies.toList(), option, result, reason, note)
    }
}
