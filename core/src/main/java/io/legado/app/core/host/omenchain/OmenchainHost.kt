package io.legado.app.core.host.omenchain

/**
 * 征应链状态机迁移器（纯 JVM，可单测）。
 *
 * 成链要点（对应派单主题：征应链）：
 * - 按原始顺序扫描环节，异象先挂起，下一个征应与之配成完整链节；
 * - 异象后无征应，闭环节标缺「征应」；征应前无异象，链节标缺「异象」；
 * - 任一链节缺段即落 Degraded；空序列落 Empty；源缺失落 Failed。
 */
class OmenchainHost {

    /** 当前成链快照（不可变，外部只读）。 */
    var state: ChainState = ChainState(emptyList(), 0, 0, 0L)
        private set

    /** 宿主显式状态。 */
    var stage: ChainStage = ChainStage.Empty
        private set

    /** Empty / Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ChainMark = ChainMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: OmenchainStats = OmenchainStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: OmenchainEvent): ChainState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is OmenchainEvent.ChainReady -> onChainReady(event.segments, event.nowMs)
            is OmenchainEvent.ChainMissing -> onChainMissing(event.reason)
            OmenchainEvent.Reset -> onReset()
        }
        return state
    }

    private fun onChainReady(segments: List<ChainSegment>, nowMs: Long) {
        if (segments.isEmpty()) {
            state = ChainState(emptyList(), 0, 0, nowMs)
            stage = ChainStage.Empty
            reason = "环节序列为空"
            lastMark = ChainMark.PLAIN
            return
        }
        val links = mutableListOf<ChainLink>()
        var pendingOmen: Pending? = null
        segments.forEachIndexed { index, seg ->
            when (seg.role) {
                ROLE_OMEN -> {
                    val old = pendingOmen
                    if (old != null) {
                        links.add(
                            ChainLink(
                                omenText = old.text,
                                responseText = "",
                                omenIndex = old.index,
                                responseIndex = -1,
                                missing = MISS_RESPONSE,
                            ),
                        )
                    }
                    pendingOmen = Pending(index, seg.text)
                }
                ROLE_RESPONSE -> {
                    val pending = pendingOmen
                    if (pending != null) {
                        links.add(
                            ChainLink(
                                omenText = pending.text,
                                responseText = seg.text,
                                omenIndex = pending.index,
                                responseIndex = index,
                                missing = "",
                            ),
                        )
                        pendingOmen = null
                    } else {
                        links.add(
                            ChainLink(
                                omenText = "",
                                responseText = seg.text,
                                omenIndex = -1,
                                responseIndex = index,
                                missing = MISS_OMEN,
                            ),
                        )
                    }
                }
                else -> stats = stats.copy(unknownCount = stats.unknownCount + 1)
            }
        }
        pendingOmen?.let { pending ->
            links.add(
                ChainLink(
                    omenText = pending.text,
                    responseText = "",
                    omenIndex = pending.index,
                    responseIndex = -1,
                    missing = MISS_RESPONSE,
                ),
            )
        }
        val complete = links.count { it.missing.isEmpty() }
        val missing = links.size - complete
        state = ChainState(links, links.size, complete, nowMs)
        stats = stats.copy(missingCount = stats.missingCount + missing)
        stats = stats.copy(linkCount = stats.linkCount + links.size)
        reason = ""
        when {
            links.isEmpty() -> {
                stage = ChainStage.Empty
                lastMark = ChainMark.PLAIN
            }
            missing > 0 -> {
                stage = ChainStage.Degraded
                lastMark = ChainMark.DEGRADED
            }
            else -> {
                stage = ChainStage.Ready
                lastMark = ChainMark.PLAIN
            }
        }
    }

    private fun onChainMissing(reason: String) {
        state = ChainState(emptyList(), 0, 0, 0L)
        stage = ChainStage.Failed
        this.reason = reason
        lastMark = ChainMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun onReset() {
        state = ChainState(emptyList(), 0, 0, 0L)
        stage = ChainStage.Empty
        reason = ""
        lastMark = ChainMark.PLAIN
    }

    private data class Pending(val index: Int, val text: String)

    companion object {
        /** 环节角色：异象。 */
        const val ROLE_OMEN: String = "异象"

        /** 环节角色：征应。 */
        const val ROLE_RESPONSE: String = "征应"

        /** 缺段标记：缺后文征应。 */
        const val MISS_RESPONSE: String = "征应"

        /** 缺段标记：缺前导异象。 */
        const val MISS_OMEN: String = "异象"
    }
}
