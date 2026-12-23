package io.legado.app.core.stats.model

/**
 * 里程碑类别。仅标注口径与阈值对照，不承担视图文案；文案、勋章图标归表现层另单。
 */
enum class MilestoneKind {
    /** 累计阅读分钟数阈值。 */
    Minutes,

    /** 累计读过的书籍数阈值。 */
    Books,

    /** 累计阅读天数阈值（天数口径由上层摘要注入，见里程碑引擎映射注释）。 */
    Days,

    /** 连续阅读天数阈值。 */
    Streak,
}

/**
 * 一条里程碑（不可变纯数据）。
 *
 * 未达成时 [reachedAtMs] 为 `null`；达成后才回填达成时刻。时刻由上层摘要裁决时入参注入，
 * 本件不读系统钟。引擎重复裁决时已达成的条目保留原时刻，不刷新、不重复标记（幂等）。
 *
 * @param id 稳定标识，如 `minutes_100`；供上层回源与去重。
 * @param kind 对照口径，见 [MilestoneKind]。
 * @param threshold 达标阈值（单位随 [kind]：分钟 / 本 / 天 / 天）。
 * @param reachedAtMs 达成时刻（epoch 毫秒）；未达成 `null`。
 */
data class Milestone(
    val id: String,
    val kind: MilestoneKind,
    val threshold: Long,
    val reachedAtMs: Long?,
)
