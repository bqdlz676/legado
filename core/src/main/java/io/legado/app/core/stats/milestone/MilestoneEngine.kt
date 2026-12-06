package io.legado.app.core.stats.milestone

import io.legado.app.core.stats.model.Milestone
import io.legado.app.core.stats.model.MilestoneKind
import io.legado.app.core.stats.model.StatsSummary

/**
 * 里程碑裁决引擎：对照目录与摘要快照，标出刚达成的里程碑。
 *
 * 为什么幂等：裁决是纯映射，不就地改目录、不记内部状态。已达成条目（[Milestone.
 * reachedAtMs] 非空）原样保留原时刻——重复裁决不刷新时间、不重复发奖、不产生第二条同 id
 * 条目；未达成且本次达阈值才回填 [nowMs]。上层可把引擎上一轮输出再次喂回 [evaluate]，
 * 结果与第一次一致。
 *
 * 时刻口径：达成时刻取入参 [nowMs]，引擎不调 `System.currentTimeMillis()`；摘要快照本身
 * 也是上层算好的只读标量。
 *
 * 口径备注：摘要目前携带 streakDays（连续天）而未携带累计活跃天；[MilestoneKind.Days]
 * 暂以连续天代理对照，上层补齐累计活跃天字段后仅需替换 [measure] 内一处映射。
 */
class MilestoneEngine(
    private val catalog: List<Milestone>,
) {

    /**
     * 裁决一轮里程碑。
     *
     * @param summary 阅读统计摘要（只读快照）。
     * @param nowMs 本次裁决时刻（epoch 毫秒，入参注入）。
     * @return 与目录同序的里程碑列表；达成条目带时刻，未达成保持 `null`。
     */
    fun evaluate(summary: StatsSummary, nowMs: Long): List<Milestone> =
        catalog.map { base ->
            when {
                base.reachedAtMs != null -> base
                measure(base.kind, summary) >= base.threshold -> base.copy(reachedAtMs = nowMs)
                else -> base
            }
        }

    /** 类别 → 摘要对照值；阈值比较统一转 Long，防 Int 阈值溢出口径不一。 */
    private fun measure(kind: MilestoneKind, summary: StatsSummary): Long = when (kind) {
        MilestoneKind.Minutes -> summary.totalMinutes.toLong()
        MilestoneKind.Books -> summary.totalBooks.toLong()
        MilestoneKind.Days -> summary.streakDays.toLong()
        MilestoneKind.Streak -> summary.streakDays.toLong()
    }
}
