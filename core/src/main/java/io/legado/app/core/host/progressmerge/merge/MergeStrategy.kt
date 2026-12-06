package io.legado.app.core.host.progressmerge.merge

import io.legado.app.core.host.progressmerge.record.ProgressRecord
import io.legado.app.core.host.progressmerge.record.RecordClock

/**
 * 跨设备进度合并的三档裁决策略。
 *
 * [LATEST] 取最新：按逻辑时钟取时刻最晚者；同时刻按设备标识确定性定序。
 * [FARTHEST] 取最远：章序优先大，同章字符下标大；并列再走时钟兜底。
 * [MANUAL_FIRST] 以手动跳转为准：有手动跳转记录时只在手动组内取最新；
 *   无手动记录时回落到取最新——全是自动上报也不空转，仍给出一个采纳结论。
 */
enum class MergeStrategy {
    LATEST,
    FARTHEST,
    MANUAL_FIRST;

    /** 从候选中裁决一条；空候选返回 null（调用方按空态兜底，不抛异常）。 */
    fun select(candidates: List<ProgressRecord>): ProgressRecord? {
        if (candidates.isEmpty()) return null
        return when (this) {
            LATEST -> candidates.reduce { a, b -> RecordClock.latestOf(a, b) }
            FARTHEST -> candidates.reduce { a, b -> if (isFarther(a, b) >= 0) a else b }
            MANUAL_FIRST -> {
                val manual = candidates.filter { it.manualJump }
                val pool = if (manual.isEmpty()) candidates else manual
                pool.reduce { a, b -> RecordClock.latestOf(a, b) }
            }
        }
    }

    /** 远者判定：章序大 → 同章下标大 → 时钟兜底；返回正 = a 更远。 */
    private fun isFarther(a: ProgressRecord, b: ProgressRecord): Int {
        val byChapter = a.chapter.compareTo(b.chapter)
        if (byChapter != 0) return byChapter
        val byOffset = a.charOffset.compareTo(b.charOffset)
        if (byOffset != 0) return byOffset
        return RecordClock.compare(a, b)
    }
}
