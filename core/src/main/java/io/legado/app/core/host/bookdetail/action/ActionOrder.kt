package io.legado.app.core.host.bookdetail.action

/**
 * 主动作 / 次动作分组。
 *
 * 为什么最多 3 个主动作：详情页主按钮位有限，超出的主动作候选下沉次动作，
 * 避免主区堆叠；不可用动作一律不进主动作区。
 */
class ActionOrder {

    /** 分组结果（不可变快照）。 */
    data class ActionGroups(
        val primary: List<DetailAction>,
        val secondary: List<DetailAction>,
    )

    companion object {
        /** 主动作数量上限。 */
        const val MAX_PRIMARY = 3

        /** 主动作候选档位与排序名次：数小者排前；不在表内的档位属次动作。 */
        private val PRIMARY_RANK: Map<ActionKind, Int> = mapOf(
            ActionKind.CONTINUE_READ to 0,
            ActionKind.START_READ to 1,
            ActionKind.ADD_TO_SHELF to 2,
        )
    }

    /**
     * 分组：可用的主动作候选按名次排序，裁到 [MAX_PRIMARY]；其余全部进次动作，保持原顺序。
     *
     * 判据：
     * ① 仅 [DetailAction.enabled] 为真的动作可进主动作。
     * ② 主动作候选按 [PRIMARY_RANK] 名次升序，超出上限的部分下沉次动作。
     * ③ 次动作 = 不可用动作 + 未入选主动作候选，按入参原顺序排列。
     */
    fun group(actions: List<DetailAction>): ActionGroups {
        val primaryCandidates = actions.filter { it.enabled && it.kind in PRIMARY_RANK }
            .sortedBy { PRIMARY_RANK.getValue(it.kind) }
        val primary = primaryCandidates.take(MAX_PRIMARY)
        val primaryKinds = primary.map { it.kind }.toSet()
        val secondary = actions.filter { it.kind !in primaryKinds }
        return ActionGroups(primary, secondary)
    }
}
