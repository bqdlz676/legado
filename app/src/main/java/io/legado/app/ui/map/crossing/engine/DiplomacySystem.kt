package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.DiplomacyDef
import io.legado.app.ui.map.crossing.model.EventAttribution
import io.legado.app.ui.map.crossing.model.EventEntry
import io.legado.app.ui.map.crossing.model.Relation

/**
 * 外交命令裁决纯函数层（纯 JVM：无时钟、无随机、不引 Android / Compose 类型，可在普通 JVM 单测断言）。
 *
 * 背景与边界：既有 [CampaignController] 的盟友映射是构造期按静态 JSON `diplomacy` 预建的双向表
 * （`CampaignController.kt:185-196` `alliedSidesBySide`、`:717-720` `alliedSidesWith`），
 * 一场战役内静态不变；玩家无法结盟 / 背盟。本单只在模型 / 裁决层补「临时结盟 / 背盟」命令体与纯函数转移：
 * 输入当前关系表 + 命令 → 输出新关系表 + 可读事件条目；盟友不互耗，背盟转敌对进入结算。
 * UI 命令入口与控制器接线另立单，本层不接按钮、不改 [CampaignController]、不造数值平衡。
 *
 * 伤害口径对齐既有控制器（`CampaignController.kt:861-872` `filterEnemiesOf`）：
 * 同方或盟友之间不结算伤害；其余关系（HOSTILE / NEUTRAL）进入结算。
 * 关系表为对称双向表；sideId 为 null / 空白或未登记侧 → 查询回落空集 / null，命令不抛异常。
 */
object DiplomacySystem {

    /**
     * 外交命令体。只携带发起方与目标方；回合号、时钟、兵力等外层状态由状态机持有，
     * 本层是纯函数，不读时钟、不记回合。
     */
    sealed interface DiplomacyCommand {
        val initiator: String
        val target: String

        /** 临时结盟：双方由当前关系转为 [Relation.ALLIED]（重复结盟为空操作并告警）。 */
        data class FormAlliance(override val initiator: String, override val target: String) : DiplomacyCommand

        /** 背盟：双方解除盟约转为 [Relation.HOSTILE]；当前并非盟约时为空操作并告警。 */
        data class BreakAlliance(override val initiator: String, override val target: String) : DiplomacyCommand
    }

    /**
     * 结构化外交事件：关系转移前 → 后，供回放 / 壳层与测试逐条对账；
     * 可读文案另由 [EventEntry] 承载，二者不互相反推（对齐 B8R6 归属口径）。
     */
    data class DiplomacyEvent(
        val a: String,
        val b: String,
        val from: Relation?,
        val to: Relation,
        val kind: String,
        val reason: String,
    ) {
        /** 事件分类键：缔盟 / 背盟 / 被拒绝（空操作、无效命令）。 */
        companion object {
            const val FORM_ALLIANCE = "FORM_ALLIANCE"
            const val BREAK_ALLIANCE = "BREAK_ALLIANCE"
            const val REJECTED = "REJECTED"
        }
    }

    /** 命令裁决结果：新关系表（不可变）、结构化事件与可读日志条目、是否发生关系转移。 */
    data class DiplomacyOutcome(
        val state: DiplomacyState,
        val events: List<DiplomacyEvent>,
        val entries: List<EventEntry>,
        val changed: Boolean,
    )

    /**
     * 对称关系表：sideId → 对方 sideId → 关系。
     *
     * 为什么两层 map：盟友 / 敌对查询走 O(1) 查表，口径对齐控制器构造期缓存的
     * `alliedSidesBySide`；内层只存已登记侧，未知侧查不到即回落空集，不抛。
     */
    class DiplomacyState internal constructor(
        private val relations: Map<String, Map<String, Relation>>,
    ) {
        /** 两侧关系；null 表示未登记 / 空侧（不臆造 NEUTRAL，由调用层按缺省口径处理）。 */
        fun relationBetween(a: String?, b: String?): Relation? {
            val x = a?.trim().orEmpty()
            val y = b?.trim().orEmpty()
            if (x.isEmpty() || y.isEmpty()) return null
            return relations[x]?.get(y)
        }

        /** 与 [sideId] 结盟的阵营 id 集合；未知侧返回空集。 */
        fun alliesOf(sideId: String?): Set<String> {
            val x = sideId?.trim().orEmpty()
            if (x.isEmpty()) return emptySet()
            return relations[x]?.filterValues { it == Relation.ALLIED }?.keys.orEmpty()
        }

        fun isAllied(a: String?, b: String?): Boolean = relationBetween(a, b) == Relation.ALLIED

        fun isHostile(a: String?, b: String?): Boolean = relationBetween(a, b) == Relation.HOSTILE

        /**
         * 伤害结算口径：同方或盟友不互耗；其余（HOSTILE / NEUTRAL）进入结算。
         * 对齐控制器 `filterEnemiesOf`：盟友不在敌军集，非盟友且非同方才是交战方。
         * 未登记 / 未知侧按 NEUTRAL 口径处理：不在盟友表即视为交战方，进入结算；
         * 与基线控制器 `enemiesOf` 对未登记侧的处理一致，不臆造盟约。
         */
        fun shouldSettleDamage(a: String?, b: String?): Boolean {
            val x = a?.trim().orEmpty()
            val y = b?.trim().orEmpty()
            if (x.isEmpty() || y.isEmpty() || x == y) return false
            return !isAllied(x, y)
        }

        /** 侧是否已登记；供裁决层判断未知阵营，不外泄内层 map。 */
        internal fun hasSide(sideId: String): Boolean = relations.containsKey(sideId)

        /** 复制当前关系表的可变副本（转移命令时深拷贝，不回写入参状态）。 */
        internal fun copyRelations(): HashMap<String, MutableMap<String, Relation>> =
            HashMap(relations.mapValues { (_, v) -> HashMap(v) })
    }

    /** 从静态战役定义播种初始关系表；非法 / 缺失关系标签由 [Relation.fromLabel] 兜底 NEUTRAL，不崩。 */
    fun fromDefs(defs: List<DiplomacyDef>?): DiplomacyState {
        val acc = HashMap<String, MutableMap<String, Relation>>()
        defs?.forEach { def ->
            val a = def.a.trim()
            val b = def.b.trim()
            if (a.isEmpty() || b.isEmpty()) return@forEach
            val rel = Relation.fromLabel(def.relation.name)
            acc.getOrPut(a) { HashMap() }[b] = rel
            acc.getOrPut(b) { HashMap() }[a] = rel
        }
        return DiplomacyState(acc.mapValues { it.value.toMap() })
    }

    /** 空关系表：战役未声明外交时的初始态；查询回落空集。 */
    fun empty(): DiplomacyState = DiplomacyState(emptyMap())

    /**
     * 应用一条外交命令（纯函数：不修改入参状态，返回新状态；被拒绝时原样返回旧状态实例）。
     * 边界回落：空侧、同方对同方、重复结盟、对非盟约关系背盟 → 状态不变，记 REJECTED 告警条目，不抛。
     */
    fun applyCommand(state: DiplomacyState, command: DiplomacyCommand): DiplomacyOutcome {
        val a = command.initiator.trim()
        val b = command.target.trim()
        if (a.isEmpty() || b.isEmpty()) return reject(state, command, "发起方或目标方为空")
        if (a == b) return reject(state, command, "同一阵营不得对自身下达外交命令")
        // 未知阵营：任一侧未登记时不臆造盟约 / 敌对，告警回落，状态不变。
        if (!state.hasSide(a) || !state.hasSide(b)) {
            return reject(state, command, "未知阵营：$a 与 $b 未登记，外交命令无效")
        }

        val current = state.relationBetween(a, b) ?: Relation.NEUTRAL
        return when (command) {
            is DiplomacyCommand.FormAlliance -> {
                if (current == Relation.ALLIED) {
                    reject(state, command, "$a 与 $b 已结盟，无需重复缔盟")
                } else {
                    transition(
                        state, a, b, current, Relation.ALLIED,
                        DiplomacyEvent.FORM_ALLIANCE, "$a 与 $b 缔结盟约，并肩作战",
                    )
                }
            }
            is DiplomacyCommand.BreakAlliance -> {
                if (current != Relation.ALLIED) {
                    reject(state, command, "$a 与 $b 当前并非盟约，背盟无效")
                } else {
                    transition(
                        state, a, b, current, Relation.HOSTILE,
                        DiplomacyEvent.BREAK_ALLIANCE, "$a 背弃盟约，$b 转为敌对",
                    )
                }
            }
        }
    }

    private fun transition(
        state: DiplomacyState,
        a: String,
        b: String,
        from: Relation,
        to: Relation,
        kind: String,
        reason: String,
    ): DiplomacyOutcome {
        val acc = state.copyRelations()
        acc.getOrPut(a) { HashMap() }[b] = to
        acc.getOrPut(b) { HashMap() }[a] = to
        val newState = DiplomacyState(acc.mapValues { it.value.toMap() })
        val event = DiplomacyEvent(a, b, from, to, kind, reason)
        val entry = EventEntry(
            attribution = EventAttribution.NEUTRAL,
            text = "$reason（$a ↔ $b：$from → $to）",
        )
        return DiplomacyOutcome(newState, listOf(event), listOf(entry), changed = true)
    }

    private fun reject(
        state: DiplomacyState,
        command: DiplomacyCommand,
        reason: String,
    ): DiplomacyOutcome {
        val a = command.initiator.trim()
        val b = command.target.trim()
        val current = state.relationBetween(a, b) ?: Relation.NEUTRAL
        val event = DiplomacyEvent(
            a = a,
            b = b,
            from = current,
            to = current,
            kind = DiplomacyEvent.REJECTED,
            reason = reason,
        )
        val entry = EventEntry(EventAttribution.NEUTRAL, "外交告警：$reason")
        return DiplomacyOutcome(state, listOf(event), listOf(entry), changed = false)
    }
}
