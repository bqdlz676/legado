package io.legado.app.core.readpace.pace

/**
 * 样本剔除 / 回落留痕载体。
 *
 * 为什么留痕而不是静默丢弃：离群样本可能是误触、挂后台或统计串段；剔除动作必须可回查，
 * 上层复盘节奏时能逐条核对「哪条样本、因什么原因没进估计」。
 *
 * @param reason 剔除 / 回落原因常量，见 [PaceThousandEstimator] 上的 REASON_*
 * @param sampleId 被处理样本标识；回落默认值场景为空串
 * @param detail 人读补充说明（数值口径、中位数带等），不含平台调用信息
 */
data class PaceThousandTrace(
    val reason: String,
    val sampleId: String,
    val detail: String,
)
