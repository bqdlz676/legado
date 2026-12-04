package io.legado.app.a.state

/**
 * 阶段画像只读快照。
 *
 * @param migrations 已裁决迁移总数（含放行与驳回）
 * @param rejected 被驳回的非法迁移数
 * @param dwell 各态停留（进入）计数，键为阶段简单名
 */
data class PhaseStats(
    val migrations: Long,
    val rejected: Long,
    val dwell: Map<String, Long>,
) {
    companion object {
        /** 空基线：计数全零，停留表为空。 */
        val Empty: PhaseStats = PhaseStats(0, 0, emptyMap())
    }
}

/**
 * 迁移计数累加器：逐次上报裁决结果，快照冻结一帧。
 *
 * 为什么 dwell 同时记源态：驳回时状态未变，停留仍在源态；
 * 放行时源态与目标态各记一次进入，便于对账两个方向的停留分布。
 */
class PhaseStatsRecorder {

    private var migrations = 0L
    private var rejected = 0L
    private val dwell = LinkedHashMap<String, Long>()

    /** 上报一次裁决：[from] 为源态，[result] 为 Machine 裁决结果。 */
    fun record(from: LoadStage, result: TransitionResult) {
        migrations++
        if (result.rejected) {
            rejected++
            bump(from)
        } else {
            bump(from)
            bump(result.state)
        }
    }

    /** 取只读快照；停留表复制一帧，外部拿不到半更新状态。 */
    fun snapshot(): PhaseStats = PhaseStats(migrations, rejected, LinkedHashMap(dwell))

    private fun bump(stage: LoadStage) {
        val key = stage.javaClass.simpleName.ifBlank { stage.toString() }
        dwell[key] = (dwell[key] ?: 0L) + 1L
    }
}
