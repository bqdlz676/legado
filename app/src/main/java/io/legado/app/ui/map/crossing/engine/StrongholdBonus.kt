package io.legado.app.ui.map.crossing.engine

/**
 * M9 据点据守增益（纯 JVM 状态层：无时钟、无随机、不改快照、不接 UI）。
 *
 * 基线口径对齐：
 * - 归属表 `pointHolders`（CampaignController.kt:114，据点标识 → 阵营 id）与连续据守计数
 *   `captureHold`（CampaignController.kt:98，据点标识 → 连续回合数）由控制器跟踪；本对象只读其
 *   抽象事实，不反向写这两张表。
 * - 防御倍率沿用既有高地口径 [CombatResolver.HIGH_GROUND_MULTIPLIER]（×1.5），不新造独立倍率表；
 * - 疲劳缓解量取既有疲劳增量口径 [MoraleSystem.SUPPLY_CUT_FATIGUE_ADD]，上限钳在
 *   [MoraleSystem.FATIGUE_MAX]，不另立缓解数值。
 *
 * 边界：据点表为空、守方未知、非关隘 / 据点点位、据守回合未达阈值 → 回落系数 1.0、缓解 0.0，不抛异常。
 * 兵力守恒：本对象只输出系数与缓解量，不含兵力入参、不增减 strength；实际损耗仍由 CombatResolver
 * 既有链路收口，避免增益绕过兵力守恒直接改兵。
 */
object StrongholdBonus {

    /**
     * 增益触发所需的最低连续据守回合数（经验默认值，待用户校；与 CampaignController B12 风温系数
     * 同属待标定经验档位）。适用条件：刚占下的首回合不算「据守」，达到本阈值起驻防收益生效；
     * 重标定时实现与本单测试须同批修改，避免断言与实现错位。
     */
    const val HOLD_BONUS_THRESHOLD_ROUNDS: Int = 2

    /** 单个据点的据守事实，对应基线 pointHolders × captureHold 的一条目投影。 */
    data class StrongholdFact(
        val pointKey: String,
        val holderSideId: String?,
        val holdRounds: Int,
        /**
         * 是否为关隘 / 据点点位。基线尚无 ChokePoint / FieldMarks 类型（规格引用的 FieldMarks.kt
         * 在基线未落地），故由接线侧按点位分类置位；野地传 false，本层不臆造点位类型。
         */
        val isStronghold: Boolean,
    )

    /** 据守增益裁决结果（不可变；纯系数输出，不含任何兵力改动）。 */
    data class Bonus(
        val pointKey: String?,
        val defenderSideId: String?,
        val qualified: Boolean,
        /** 守方防御系数：合格取 [CombatResolver.HIGH_GROUND_MULTIPLIER]，否则 1.0；钳在 1.0..倍率上限。 */
        val defenseCoefficient: Double,
        /** 疲劳缓解量：合格取 [MoraleSystem.SUPPLY_CUT_FATIGUE_ADD]，否则 0.0；钳在 0.0..[MoraleSystem.FATIGUE_MAX]。 */
        val fatigueRelief: Double,
        val holdRounds: Int,
    )

    /**
     * 裁决某守方在给定据守事实下的增益。
     *
     * @param facts 据点事实表（基线 pointHolders × captureHold 的抽象投影）；空表回落无增益。
     * @param defenderSideId 待裁决守方阵营 id；null 或表中无该方据守 → 无增益。
     * @return 增益最高的据点裁决；无据守则回落系数 1.0、缓解 0.0。
     */
    fun evaluate(facts: List<StrongholdFact>, defenderSideId: String?): Bonus {
        if (defenderSideId == null) return noBonus(null, null)
        val held = facts.filter { it.holderSideId == defenderSideId && it.isStronghold }
        if (held.isEmpty()) return noBonus(null, defenderSideId)
        // 多据点同时据守时取据守回合数最长者；倍率档位唯一（×1.5），不按回合数叠档，择先仅保确定可复算。
        val best = held.maxByOrNull { it.holdRounds.coerceAtLeast(0) }
            ?: return noBonus(null, defenderSideId)
        val rounds = best.holdRounds.coerceAtLeast(0)
        val qualified = rounds >= HOLD_BONUS_THRESHOLD_ROUNDS
        val coefficient = if (qualified) CombatResolver.HIGH_GROUND_MULTIPLIER else 1.0
        val relief = if (qualified) MoraleSystem.SUPPLY_CUT_FATIGUE_ADD else 0.0
        return Bonus(
            pointKey = best.pointKey,
            defenderSideId = defenderSideId,
            qualified = qualified,
            defenseCoefficient = coefficient.coerceIn(1.0, CombatResolver.HIGH_GROUND_MULTIPLIER),
            fatigueRelief = relief.coerceIn(0.0, MoraleSystem.FATIGUE_MAX),
            holdRounds = rounds,
        )
    }

    /**
     * 易主 / 续占后的新连续据守计数（对应 captureHold 一条目的回合推进）。
     *
     * 规则：
     * - 新回合无占据方 → 计数归零；
     * - 占据方与上一回合相同 → 连续计数 +1；
     * - 占据方变更（失守易主）→ 新占方从 1 起算，不继承旧据守回合（对齐 CampaignController
     *   restorePointHolders 旧档「历史占回合数不臆造」口径）。
     */
    fun nextHoldCount(prevHolder: String?, prevCount: Int, newHolder: String?): Int {
        if (newHolder == null) return 0
        val prev = prevCount.coerceAtLeast(0)
        return if (prevHolder == newHolder) prev + 1 else 1
    }

    /** 无增益回落态：系数 1.0、缓解 0.0、未达阈值；供各回落分支统一收口。 */
    private fun noBonus(pointKey: String?, sideId: String?): Bonus = Bonus(
        pointKey = pointKey,
        defenderSideId = sideId,
        qualified = false,
        defenseCoefficient = 1.0,
        fatigueRelief = 0.0,
        holdRounds = 0,
    )
}
