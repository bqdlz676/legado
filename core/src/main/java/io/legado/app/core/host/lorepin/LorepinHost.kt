package io.legado.app.core.host.lorepin

/**
 * 人物定位回源宿主（纯 JVM，无 IO / 协程 / 日志 / 随机 / 系统时钟）。
 *
 * 规则口径：
 * - 在每条候选条目原文里做子串定位，命中即记一条命中，偏移为左闭右开区间。
 * - 恰好一条命中落 [LorepinState.Ready]；多于一条记歧义落 [LorepinState.Degraded]；
 *   一条都落不上落 [LorepinState.Empty]。
 * - 提及空白，或条目编号 / 原文空白，判非法，落 [LorepinState.Failed]。
 */
sealed interface LorepinState {

    /** 唯一命中，偏移区间明确。 */
    data class Ready(
        val hit: PinHit,
    ) : LorepinState

    /** 命中多条条目；[hits] 为全部命中，等待消歧。 */
    data class Degraded(
        val hits: List<PinHit>,
    ) : LorepinState

    /** 提及无法归属到任何条目。 */
    data object Empty : LorepinState

    /** 入参非法：携带可读原因，等待下一次回源恢复。 */
    data class Failed(
        val reason: String,
    ) : LorepinState
}

/** 宿主显式状态枚举，供视觉层按态分流；与 [LorepinState] 一一对应。 */
enum class LorepinStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 回源宿主：一次 [locate] 调用迁移一次状态；统计只读累计，不参与回源判定。
 */
class LorepinHost {

    private var stats: LorepinStats = LorepinStats.Empty

    private var state: LorepinState = LorepinState.Empty

    /**
     * 把提及 [mention] 回源到 [entries]。[nowMs] 为入参时刻，透传统计，不读系统钟。非法入参不抛异常，落 Failed。
     */
    fun locate(mention: String, entries: List<PinEntry>, nowMs: Long): LorepinState {
        stats = stats.bumpProbe(nowMs)
        if (mention.isBlank()) {
            state = LorepinState.Failed("mention invalid")
            stats = stats.bumpMiss()
            return state
        }
        val invalid = entries.firstOrNull { it.id.isBlank() || it.text.isBlank() }
        if (invalid != null) {
            state = LorepinState.Failed("entry id/text invalid")
            stats = stats.bumpMiss()
            return state
        }
        if (entries.isEmpty()) {
            state = LorepinState.Empty
            stats = stats.bumpMiss()
            return state
        }
        val hits = entries.mapNotNull { entry ->
            val start = entry.text.indexOf(mention)
            if (start < 0) return@mapNotNull null
            PinHit(
                entryId = entry.id,
                mention = mention,
                start = start,
                end = start + mention.length,
            )
        }
        state = when {
            hits.size == 1 -> LorepinState.Ready(hits.single())
            hits.size > 1 -> LorepinState.Degraded(hits)
            else -> LorepinState.Empty
        }
        stats = stats.bumpHit(hits.size)
        if (hits.size > 1) stats = stats.bumpAmbiguous()
        if (hits.isEmpty()) stats = stats.bumpMiss()
        return state
    }

    /** 当前状态只读副本。 */
    fun state(): LorepinState = state

    /** 当前宿主显式状态。 */
    fun stage(): LorepinStage = when (state) {
        is LorepinState.Ready -> LorepinStage.Ready
        is LorepinState.Degraded -> LorepinStage.Degraded
        is LorepinState.Empty -> LorepinStage.Empty
        is LorepinState.Failed -> LorepinStage.Failed
    }

    /** 当前累计统计只读快照。 */
    fun stats(): LorepinStats = stats
}
