package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.ArmyType
import io.legado.app.ui.map.crossing.model.Cell
import io.legado.app.ui.map.crossing.model.Intent
import io.legado.app.ui.map.crossing.model.visionRadiusCells

/**
 * M10 侦察指令与情报时效（纯 JVM：无时钟、无随机、不改快照 / 入参）。
 *
 * 状态层只收口裁决口径：当回合视野扩位、陈旧情报龄期衰减、侦察代价、敌情探测闸门；
 * 接入控制器回合流程、暴露姿态回写、情报表落条目属后续接线单（见交付报告交接记录）。
 *
 * 口径复用（不另造表 / 字面量）：
 * - 兵种基础视野真源为 model 层 [ArmyType.visionRadiusCells]；
 * - 情报龄期模糊半径复用 CampaignController 纯时间衰减锚点 [CampaignController.fuzzyRadiusCells]；
 * - 疲劳步长与上限引用 [MoraleSystem] 既有常量，不另造平衡倍率。
 */
object ScoutIntel {

    /**
     * 侦察当回合视野放大系数：主动侦察临时扩大周边视野；1.5 即外扩半档。
     * 落点：骑兵 6→9、精锐 5→7、常规 4→6、民兵 3→4，各兵种均有可见增益；
     * 外扩不翻倍，避免一眼看半图（M10 目标：逼玩家持续侦察而非一次看全图）。
     * 为什么写成单个具名常量：放大系数是本机制唯一新平衡位，落地后须表驱动穷举单测，
     * 与既有伏击 ×2.0、高地 ×1.5 倍率对齐，不散落成多个字面量。
     */
    const val SCOUT_VISION_MULTIPLIER: Double = 1.5

    /** 侦察强度档位上限：强度 1..3，越界钳制，避免代价 / 暴露按非法强度放大。 */
    const val MAX_SCOUT_INTENSITY: Int = 3

    /**
     * 命令层映射落点：侦察指令复用既有封闭意图档位（不新增 SCOUT 枚举档），
     * 按 M10 基线口径映射到 RAPID（急行侦察）/ FLANK（侧翼迂回）；本集合即视野放大与
     * 代价判定回查位。回滚点：若裁决认为 FLANK 应保留机动语义、不享受侦察视野放大，
     * 命令层只映射 RAPID 即可，本集合单点收敛，无需改引擎裁决公式。
     */
    private val SCOUT_INTENT_SLOTS: Set<Intent> = setOf(Intent.RAPID, Intent.FLANK)

    /**
     * 侦察当回合有效视野半径（格）。
     * 非侦察意图回落兵种基础视野；侦察意图按 [SCOUT_VISION_MULTIPLIER] 外扩，
     * 向下取整且不小于基础半径（防放大系数向下取整后半径不增反降）。
     */
    fun scoutVisionRadiusCells(type: ArmyType, intent: Intent): Int {
        if (intent !in SCOUT_INTENT_SLOTS) return type.visionRadiusCells
        val boosted = (type.visionRadiusCells * SCOUT_VISION_MULTIPLIER).toInt()
        return boosted.coerceAtLeast(type.visionRadiusCells)
    }

    /**
     * 陈旧情报模糊半径（格）：复用 CampaignController 纯时间衰减锚点口径——
     * 基准取兵种视野半径，每回合按龄期外扩，封顶 MAX_STALE_RADIUS_CELLS。
     * 龄期 ≤ 0（刚目睹 / 回滚边界）视同刚目睹，半径 0。
     */
    fun staleReportRadiusCells(type: ArmyType, ageTurns: Int): Int =
        CampaignController.fuzzyRadiusCells(type, ageTurns)

    /** 侦察代价输出：疲劳增量与暴露标记；不回写调用方运行态，状态回写属接线层。 */
    data class ScoutCost(
        val fatigueAdded: Double,
        val resultingFatigue: Double,
        val exposed: Boolean,
    )

    /**
     * 侦察代价：主动侦察扩大视野同时暴露阵位并消耗疲劳。
     * 疲劳步长引用 [MoraleSystem.SUPPLY_CUT_FATIGUE_ADD]（0.5），不另造倍率；
     * 强度 [intensity] 钳到 1..[MAX_SCOUT_INTENSITY]；结果疲劳钳到
     * [MoraleSystem.FATIGUE_MAX]，不越界成负疲劳或超上限。
     *
     * @param fatigueBefore 侦察军当前疲劳（只读注入）。
     * @param intensity 侦察强度 1..3；强度越高疲劳代价越大。
     */
    fun scoutCost(fatigueBefore: Double, intensity: Int): ScoutCost {
        val level = intensity.coerceIn(1, MAX_SCOUT_INTENSITY)
        val added = MoraleSystem.SUPPLY_CUT_FATIGUE_ADD * level
        val resulting = (fatigueBefore + added).coerceIn(0.0, MoraleSystem.FATIGUE_MAX)
        // 主动侦察意味着阵位被周边获知：暴露姿态置真，与 Corps.exposed 回合级口径一致。
        return ScoutCost(fatigueAdded = added, resultingFatigue = resulting, exposed = true)
    }

    /** 敌情探测结果：未探测即不下发坐标 / 距离，避免情报雾被透视。 */
    sealed interface ScoutContact {
        /** 未探测：敌军不在本回合有效视野内；无坐标、无距离透出。 */
        object NotDetected : ScoutContact

        /** 已探测：目击格与八向格距（沿用 octile 双精度口径）。 */
        data class Detected(val enemyCell: Cell, val distanceCells: Double) : ScoutContact
    }

    /**
     * 敌情探测闸门：敌军格距 ≤ 有效视野半径才落 [ScoutContact.Detected]；
     * 超出半径返回 [ScoutContact.NotDetected]，不返回上次已知位置或推测方位。
     * 距离度量复用顶层 [octile]，与 updateIntelligence 的八向格距单源一致。
     */
    fun probeEnemy(scoutPos: Cell, enemyPos: Cell, visionRadiusCells: Int): ScoutContact {
        val dist = octile(scoutPos, enemyPos)
        return if (dist <= visionRadiusCells) {
            ScoutContact.Detected(enemyPos, dist)
        } else {
            ScoutContact.NotDetected
        }
    }
}
