package io.legado.app.core.stats.milestone

import io.legado.app.core.stats.model.Milestone
import io.legado.app.core.stats.model.MilestoneKind

/**
 * 里程碑阈值目录：四类口径各三档，未达成时 [Milestone.reachedAtMs] 一律为 `null`。
 *
 * 阈值表（单位随类别）：
 * - [MilestoneKind.Minutes]：累计阅读分钟 100 / 1000 / 10000；
 * - [MilestoneKind.Books]：累计读过书 1 / 10 / 100；
 * - [MilestoneKind.Days]：累计阅读天 7 / 30 / 365；
 * - [MilestoneKind.Streak]：连续阅读天 3 / 30 / 100。
 *
 * 目录是纯静态快照：不读时钟、不持久化、不记达成状态；达成时刻由引擎裁决时回填。
 */
object MilestoneCatalog {

    /** 全部里程碑，按 分钟 → 书 → 天 → 连读 的类别顺序展开。 */
    fun all(): List<Milestone> =
        MilestoneKind.entries.flatMap { byKind(it) }

    /**
     * 取指定类别的三档里程碑，阈值升序。
     */
    fun byKind(kind: MilestoneKind): List<Milestone> = when (kind) {
        MilestoneKind.Minutes -> thresholds(kind, listOf(100L, 1000L, 10_000L))
        MilestoneKind.Books -> thresholds(kind, listOf(1L, 10L, 100L))
        MilestoneKind.Days -> thresholds(kind, listOf(7L, 30L, 365L))
        MilestoneKind.Streak -> thresholds(kind, listOf(3L, 30L, 100L))
    }

    /** 按类别与阈值生成未达成条目；id 形如 `minutes_100`，供上层回源去重。 */
    private fun thresholds(kind: MilestoneKind, values: List<Long>): List<Milestone> =
        values.map { threshold ->
            Milestone(
                id = "${kind.name.lowercase()}_$threshold",
                kind = kind,
                threshold = threshold,
                reachedAtMs = null,
            )
        }
}
