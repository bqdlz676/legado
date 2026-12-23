package io.legado.app.ui.map.crossing.shell

import io.legado.app.ui.map.crossing.engine.DiplomacySystem
import io.legado.app.ui.map.crossing.engine.FireAttackOutcome
import io.legado.app.ui.map.crossing.engine.ScoutIntel
import io.legado.app.ui.map.crossing.model.SideDef
import io.legado.app.ui.map.crossing.model.TurnSnapshot
import kotlin.math.roundToInt

/**
 * 军令面板壳层纯函数接线（纯 JVM：不引 Android / Compose 类型，可在普通 JVM 单测断言）。
 *
 * 分层口径：目标 / 外交 / 侦察候选集只从不可变快照与静态定义只读投影，不回写控制器、不推进回合、
 * 不写 history / overrides / feedbackCues；可读回执短句由本层按裁决结论拼出，壳层不自行拼话术。
 *
 * 兜底口径：入参 null / 空表 / 空白 sideId / 未知阵营一律走可读占位句，不抛异常、不返回空串；
 * 文案只陈述事实与刻度，不贴判语、不占卜口吻。
 */

/** 火攻候选目标：已存活、已被观测、且不属于己方阵营。 */
internal data class FireTargetView(
    val id: String,
    val name: String,
    val sideId: String,
    val sideName: String,
)

/** 外交可操作阵营：除己方外的静态阵营；盟约标记由调用方按盟友视图注入。 */
internal data class DiplomacyOptionView(
    val sideId: String,
    val sideName: String,
    val allied: Boolean,
)

/** 侦察执行军：己方存活部队。 */
internal data class ScoutCorpsView(
    val id: String,
    val name: String,
    val sideId: String,
)

/** 侦察探测目标：存活且不属于己方阵营的部队。 */
internal data class ProbeTargetView(
    val id: String,
    val name: String,
    val sideId: String,
    val sideName: String,
)

internal object CommandPanelWire {

    /**
     * 火攻候选集：存活、已观测、非己方；盲区敌军与阵亡军不进候选，避免玩家对情报雾目标下令。
     *
     * @param snapshot 当前回合不可变快照；null 回落空表。
     * @param ownSideId 己方阵营 id；空白视为未绑定，不过滤阵营。
     * @param sides 静态阵营定义，用于解析阵营名；未知阵营回落占位名。
     */
    fun fireTargets(
        snapshot: TurnSnapshot?,
        ownSideId: String?,
        sides: List<SideDef>?,
    ): List<FireTargetView> {
        val own = ownSideId?.trim().orEmpty()
        val sideNames = sides.orEmpty().associate { it.id to it.name }
        return snapshot?.corps.orEmpty()
            .filter { c -> c.alive && c.observed && c.sideId.trim() != own }
            .map { c ->
                FireTargetView(
                    id = c.id,
                    name = c.name.ifBlank { c.id },
                    sideId = c.sideId,
                    sideName = sideNames[c.sideId] ?: sideNameFallback(c.sideId),
                )
            }
    }

    /**
     * 外交候选集：静态定义中除己方外的阵营；盟约 / 未结盟标记由 [alliedSideIds] 判定。
     *
     * @param alliedSideIds 与己方结盟的阵营 id 集合；null 回落空集，全部按未结盟展示。
     */
    fun diplomacyOptions(
        sides: List<SideDef>?,
        ownSideId: String?,
        alliedSideIds: Set<String>?,
    ): List<DiplomacyOptionView> {
        val own = ownSideId?.trim().orEmpty()
        val allies = alliedSideIds.orEmpty()
        return sides.orEmpty()
            .filter { it.id.trim() != own }
            .map { s ->
                DiplomacyOptionView(
                    sideId = s.id,
                    sideName = s.name.ifBlank { s.id },
                    allied = s.id in allies,
                )
            }
    }

    /** 侦察执行军候选：己方存活部队；快照 null / 无存活军回落空表。 */
    fun scoutCorps(snapshot: TurnSnapshot?, ownSideId: String?): List<ScoutCorpsView> {
        val own = ownSideId?.trim().orEmpty()
        return snapshot?.corps.orEmpty()
            .filter { it.alive && it.sideId.trim() == own }
            .map { c ->
                ScoutCorpsView(
                    id = c.id,
                    name = c.name.ifBlank { c.id },
                    sideId = c.sideId,
                )
            }
    }

    /** 侦察探测目标候选：存活且非己方阵营；不要求已观测（探测结论由侦察闸门裁决）。 */
    fun probeTargets(
        snapshot: TurnSnapshot?,
        ownSideId: String?,
        sides: List<SideDef>?,
    ): List<ProbeTargetView> {
        val own = ownSideId?.trim().orEmpty()
        val sideNames = sides.orEmpty().associate { it.id to it.name }
        return snapshot?.corps.orEmpty()
            .filter { c -> c.alive && c.sideId.trim() != own }
            .map { c ->
                ProbeTargetView(
                    id = c.id,
                    name = c.name.ifBlank { c.id },
                    sideId = c.sideId,
                    sideName = sideNames[c.sideId] ?: sideNameFallback(c.sideId),
                )
            }
    }

    /**
     * 火攻回执：null 表示目标缺失 / 已出局，走一句事实口吻回执；非空带裁决档位、折损比例与士气变化。
     * 折损比例按 0..1 钳制后以一位小数百分比展示；裁决备注空白时不拼空句。
     */
    fun fireOutcomeText(outcome: FireAttackOutcome?): String {
        if (outcome == null) return "目标不在军册，火攻未生效。"
        val frac = formatOneDecimal(outcome.damageFrac.coerceIn(0.0, 1.0) * 100.0)
        val morale = if (outcome.moraleDrops) "，士气降一级" else ""
        val note = outcome.note.trim()
        val notePart = if (note.isBlank()) "" else "。$note"
        return "${outcome.rule.label}：折损 $frac%$morale$notePart"
    }

    /**
     * 外交回执：优先取裁决条目可读文案；条目为空时按事件理由与是否转移组合成一句；
     * 两者都缺省时给关系是否转移的事实短句。null 入参走命令未生效兜底句。
     */
    fun diplomacyOutcomeText(outcome: DiplomacySystem.DiplomacyOutcome?): String {
        if (outcome == null) return "外交命令未生效。"
        val entries = outcome.entries.orEmpty()
            .map { it.text.trim() }
            .filter { it.isNotBlank() }
        if (entries.isNotEmpty()) return entries.joinToString("；")
        val reasons = outcome.events.orEmpty()
            .map { it.reason.trim() }
            .filter { it.isNotBlank() }
        if (reasons.isNotEmpty()) {
            return if (outcome.changed) {
                reasons.joinToString("；")
            } else {
                "关系未转移：" + reasons.joinToString("；")
            }
        }
        return if (outcome.changed) "关系已转移。" else "关系未转移。"
    }

    /**
     * 探测回执：null 入参 / 军册缺失给「目标不在军册」；未探明附视野半径格数，半径缺失时给缺失占位；
     * 已探明目击格距按一位小数展示，不下发坐标方位。
     */
    fun contactText(contact: ScoutIntel.ScoutContact?, radiusCells: Int?): String {
        return when (contact) {
            null -> "目标不在军册。"
            is ScoutIntel.ScoutContact.NotDetected -> {
                val radius = radiusCells
                if (radius == null) {
                    "未探明（视野信息缺失）"
                } else {
                    "未探明（超出视野 $radius 格）"
                }
            }
            is ScoutIntel.ScoutContact.Detected -> {
                "已探明：距 ${formatOneDecimal(contact.distanceCells)} 格"
            }
        }
    }

    /**
     * 侦察代价回执：null 入参 / 军册缺失给「侦察军不在军册」；非空按强度档、疲劳增量、残余疲劳与暴露姿态
     * 拼一句；强度越界钳到 1..[ScoutIntel.MAX_SCOUT_INTENSITY]。
     */
    fun costText(cost: ScoutIntel.ScoutCost?, intensity: Int): String {
        if (cost == null) return "侦察军不在军册。"
        val level = intensity.coerceIn(1, ScoutIntel.MAX_SCOUT_INTENSITY)
        val exposure = if (cost.exposed) "，阵位暴露" else "，阵位未暴露"
        return "强度 $level：疲劳 +${formatOneDecimal(cost.fatigueAdded)}，" +
            "残余疲劳 ${formatOneDecimal(cost.resultingFatigue)}$exposure"
    }

    /** 未知阵营占位名：空白 id 给「未登记阵营」，非空白原样回带 id，不臆造阵营名。 */
    private fun sideNameFallback(sideId: String): String =
        sideId.trim().ifBlank { "未登记阵营" }

    /** 一位小数刻度：按整十分位拼串，避免本地化小数分隔符；负值按 0 钳制。 */
    private fun formatOneDecimal(value: Double): String {
        val tenths = (value.coerceAtLeast(0.0) * 10.0).roundToInt()
        return "${tenths / 10}.${tenths % 10}"
    }
}
