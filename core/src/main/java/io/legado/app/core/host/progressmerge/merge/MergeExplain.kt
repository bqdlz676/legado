package io.legado.app.core.host.progressmerge.merge

import io.legado.app.core.host.progressmerge.record.ProgressRecord

/**
 * 逐书合并解释：为何采纳这条，供留痕与上层向用户说明。
 *
 * @property bookId 书标识（trim 后）。
 * @property strategy 裁决策略名。
 * @property adoptedDevice 采纳记录来源设备；无采纳为 null。
 * @property adoptedAtMs 采纳记录时刻；无采纳为 null。
 * @property conflictCount 本书记下的冲突项数。
 * @property reason 确定性人类可读理由（不含随机数 / 时刻以外的环境信息）。
 */
data class MergeExplain(
    val bookId: String,
    val strategy: String,
    val adoptedDevice: String?,
    val adoptedAtMs: Long?,
    val conflictCount: Int,
    val reason: String,
) {
    companion object {
        /** 按策略生成逐书解释；无采纳记录时给出空态理由，不抛异常。 */
        fun explain(
            bookId: String,
            adopted: ProgressRecord?,
            strategy: MergeStrategy,
            conflicts: List<MergeConflict>,
        ): MergeExplain {
            val reason = when {
                adopted == null -> "无有效候选记录，未采纳"
                strategy == MergeStrategy.MANUAL_FIRST && adopted.manualJump ->
                    "手动跳转记录优先，采纳设备 ${adopted.deviceId} 时刻 ${adopted.updatedAtMs}"
                strategy == MergeStrategy.FARTHEST ->
                    "位置最远：第 ${adopted.chapter} 章下标 ${adopted.charOffset}，设备 ${adopted.deviceId}"
                else ->
                    "逻辑时钟最新：时刻 ${adopted.updatedAtMs}，设备 ${adopted.deviceId}"
            }
            return MergeExplain(
                bookId = bookId.trim(),
                strategy = strategy.name,
                adoptedDevice = adopted?.deviceId,
                adoptedAtMs = adopted?.updatedAtMs,
                conflictCount = conflicts.size,
                reason = reason,
            )
        }
    }
}
