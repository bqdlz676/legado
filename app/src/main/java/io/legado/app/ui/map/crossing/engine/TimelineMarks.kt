package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.BattleStatus
import io.legado.app.ui.map.crossing.model.Intent
import io.legado.app.ui.map.crossing.model.PivotEntry
import io.legado.app.ui.map.crossing.model.TurnSnapshot

/**
 * 时间轴打点种类。
 *
 * @param severity 同回合内排序权重：越大越靠前。排序一律读 [severity] 而不读枚举声明顺序，
 *        日后调整枚举条目顺序不会打乱时间轴次序。
 */
enum class MarkKind(val severity: Int) {
    /** 终局回合（胜 / 败 / 平）：信息量最高，排在回合内最前。 */
    RESULT(3),

    /** 玩家手动覆盖意图的决策转折点（台账条目）。 */
    PIVOT(2),
}

/**
 * 一条时间轴极简打点。
 *
 * @param turn 回合号；与 [TurnSnapshot.turn] / [PivotEntry.turn] 同源
 * @param kind 打点种类；排序权重取 [MarkKind.severity]
 * @param label 短文案；只引用快照真实字段，未观测敌军的名称 / 意图不得进入文案
 * @param corpsId 关联军队 id；null = 回合级打点（终局标记）。仅作回链定位用，不进 [label]
 */
data class TimelineMark(
    val turn: Int,
    val kind: MarkKind,
    val label: String,
    val corpsId: String? = null,
)

/**
 * 「回合快照链 → 时间轴打点」纯函数（GOTY-29）。
 *
 * 口径与边界：
 * - 只读不可变：只读 [TurnSnapshot] / [PivotEntry]，不改输入、不缓存、不持有可变状态；
 *   空链 / 空 pivots / 缺字段回落空表或最小条目，不抛异常。
 * - 打点来源：① 终局快照（status 非 ONGOING）出一条 [MarkKind.RESULT]；② 快照 pivots
 *   逐条出 [MarkKind.PIVOT]。事件日志（events）属独立事件面板表面，本期不折叠进时间轴，
 *   避免同一事件在两个表面重复渲染。
 * - 情报掩码：台账条目按同回合 [TurnSnapshot.corps] 交叉核对观测态；找不到对应视图、或视图
 *   observed=false 时，军名与意图一律不入 label（与 [io.legado.app.ui.map.crossing.model.CorpsView.observed]
 *   掩码口径同源，不另建可见性判断）。
 * - 确定性：无时钟、无随机、无 Android 类型；同输入两次输出逐字相等。
 * - 排序：回合升序 → 同回合 severity 降序 → 种类名 / 军队 id / 文案升序兜底，保证同回合
 *   多条打点顺序可复现。
 * - 文案口径：引擎层只暴露枚举原名（[Enum.name]）；中文措辞映射留在 shell 层既有私有
 *   label() 单一来源，引擎不复制第二张表，避免改平衡时两处漂移。
 */
object TimelineMarks {

    /** 未观测条目文案占位：不含任何军名 / 意图线索。 */
    private const val UNKNOWN = "未探明"

    /**
     * 由快照链产出全部时间轴打点。
     * @param snapshots 按任意顺序传入的回合快照链；返回值已按确定性规则排序
     */
    fun fromSnapshots(snapshots: List<TurnSnapshot>): List<TimelineMark> {
        val marks = mutableListOf<TimelineMark>()
        snapshots.forEach { snap ->
            if (snap.status != BattleStatus.ONGOING) {
                marks += TimelineMark(
                    turn = snap.turn,
                    kind = MarkKind.RESULT,
                    label = snap.status.name,
                )
            }
            snap.pivots.forEach { entry -> marks += pivotMark(snap, entry) }
        }
        return marks.sortedWith(
            compareBy(
                { it.turn },
                { -it.kind.severity },
                { it.kind.name },
                { it.corpsId ?: "" },
                { it.label },
            ),
        )
    }

    /** 单条台账条目 → 打点；观测态以同回合快照内的军队视图为准。 */
    private fun pivotMark(snap: TurnSnapshot, entry: PivotEntry): TimelineMark {
        val view = snap.corps.firstOrNull { it.id == entry.corpsId }
        // 找不到视图按未观测处理：没有观测证据时不允许泄露军名（保守掩码原则）。
        val name = view?.takeIf { it.observed }?.name
        val label = if (name != null) {
            "$name：${intentName(entry.fromIntent)} → ${intentName(entry.toIntent)}"
        } else {
            // 未观测：名称 / 意图全部掩码，只留品类提示，不指向具体军队。
            "$UNKNOWN：意图变更"
        }
        return TimelineMark(
            turn = entry.turn,
            kind = MarkKind.PIVOT,
            label = label,
            corpsId = entry.corpsId,
        )
    }

    /** 意图文案；null 表示情报掩码（未观测），用占位符表达，不以缺省意图冒充情报。 */
    private fun intentName(intent: Intent?): String = intent?.name ?: "?"
}
