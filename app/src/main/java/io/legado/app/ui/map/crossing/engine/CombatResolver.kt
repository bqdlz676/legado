package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.ArmyType
import io.legado.app.ui.map.crossing.model.Corps
import io.legado.app.ui.map.crossing.model.Morale
import io.legado.app.ui.map.crossing.model.TerrainKind

/**
 * 遭遇战结算（纯 JVM，§三 第 4 步 兰彻斯特简化；GOTY M5 交战修正矩阵）。
 *
 * 战斗力 = 兵力平方 × 伏击/高地既有倍率 × 四类表驱动效率修正（兵种相克、临战士气、
 * 断粮惩罚、地形据守）× 守方据点防御系数（P3-17，缺省 1.0 不叠层）。伏击 ×2.0、高地 ×1.5、
 * 损耗率 0.4 为既有口径，新表只在其上叠乘，不覆盖、不削弱既有倍率。伤亡按双方战斗力占比分摊
 * 基础交战损耗；败方后撤 1 格 + 士气降一级由调用侧执行。本对象只算损耗数值，不改军队状态，
 * 便于单测穷举兵力比 / 伏击 / 高地 / 修正组合。
 */
object CombatResolver {

    data class Outcome(
        val attackerLoss: Double,
        val defenderLoss: Double,
        val attackerWon: Boolean,
        val defenderRetreated: Boolean,
        val ambushed: Boolean,
        val highGroundDef: Boolean,
    )

    /**
     * 既有四参入口：守方地形按 [TerrainKind.PLAIN] 中性处理，行为与 M5 之前逐值一致。
     *
     * 为什么保留四参重载而非改既有签名：既有调用点（CampaignController.resolveEncounters）
     * 与基线快照测试锁定四参口径；改签名会逼调用侧与基线测试同步改。新地形位先以可选中性值
     * 接入，后续控制器取格面地形时再切到五参重载。
     */
    fun resolve(
        attacker: Corps,
        defender: Corps,
        ambushed: Boolean,
        highGroundDef: Boolean,
    ): Outcome = resolve(attacker, defender, ambushed, highGroundDef, TerrainKind.PLAIN)

    /**
     * 五参入口：显式传入守方据守地形类别。
     *
     * @param defenderTerrain 守方所在格面类别；山地 / 丘陵据守抬高守方效率，其余中性。
     * @param defenderStrongholdDefense 守方据点防御系数（P3-17）：来自控制器据点增益缓存，
     *        缺省 1.0 表示无据点增益；叠乘在守方效率链既有层之上，钳在 1.0..[HIGH_GROUND_MULTIPLIER]，
     *        不覆盖伏击 / 高地 / 地形既有倍率。攻方效率链不读此系数。
     */
    fun resolve(
        attacker: Corps,
        defender: Corps,
        ambushed: Boolean,
        highGroundDef: Boolean,
        defenderTerrain: TerrainKind,
        defenderStrongholdDefense: Double = 1.0,
    ): Outcome {
        val effA = attacker.strength * attacker.strength
            .times(if (ambushed) AMBUSH_MULTIPLIER else 1.0)
            .times(typeFactor(attacker.type, defender.type))
            .times(moraleFactor(attacker.morale))
            .times(supplyCutFactor(attacker))
        val effD = defender.strength * defender.strength
            .times(if (highGroundDef) HIGH_GROUND_MULTIPLIER else 1.0)
            .times(typeFactor(defender.type, attacker.type))
            .times(moraleFactor(defender.morale))
            .times(supplyCutFactor(defender))
            .times(terrainDefFactor(defenderTerrain))
            // 据点防御系数叠乘位（P3-17）：仅作用于守方效率；兜底钳位防止坏入参越档。
            .times(defenderStrongholdDefense.coerceIn(1.0, HIGH_GROUND_MULTIPLIER))
        val effSum = effA + effD

        // 基础交战损耗池：双方当前兵力均值 × 损耗率，再按战斗力占比分配。
        val pool = ((attacker.strength + defender.strength) * 0.5) * CASUALTY_RATE
        val attackerLoss = if (effSum <= 0.0) pool * 0.5 else pool * (effD / effSum)
        val defenderLoss = if (effSum <= 0.0) pool * 0.5 else pool * (effA / effSum)

        val attackerWon = effA >= effD
        val defenderRetreated = !attackerWon && defenderLoss <= attackerLoss
        return Outcome(
            // 损耗钳制：上限不超过当前兵力，下限钳到 0，杜绝负损耗（与 applyLoss 守恒口径对齐）。
            attackerLoss = attackerLoss.coerceAtMost(attacker.strength).coerceAtLeast(0.0),
            defenderLoss = defenderLoss.coerceAtMost(defender.strength).coerceAtLeast(0.0),
            attackerWon = attackerWon,
            defenderRetreated = defenderRetreated,
            ambushed = ambushed,
            highGroundDef = highGroundDef,
        )
    }

    // ── 兵种相克表（攻方视角边际系数，M5）──────────────────────────────────────
    // 为什么表驱动而非散落在公式里：平衡调整只改这一张表；四类修正互不为来源，新增兵种档位
    // 只扩表、不动裁决主链。数值取常识边际：骑兵冲散民兵最明显，对精锐 / 列阵骑兵不占便宜；
    // 民兵反冲骑兵吃亏。同档对同档中性 1.0，保证基线等力对局效率不变。
    private val TYPE_MATCHUP: Map<Pair<ArmyType, ArmyType>, Double> = mapOf(
        // 攻 CAVALRY
        ArmyType.CAVALRY to ArmyType.ELITE to 0.95,
        ArmyType.CAVALRY to ArmyType.REGULAR to 1.10,
        ArmyType.CAVALRY to ArmyType.MILITIA to 1.35,
        ArmyType.CAVALRY to ArmyType.CAVALRY to 1.00,
        // 攻 ELITE
        ArmyType.ELITE to ArmyType.ELITE to 1.00,
        ArmyType.ELITE to ArmyType.REGULAR to 1.05,
        ArmyType.ELITE to ArmyType.MILITIA to 1.15,
        ArmyType.ELITE to ArmyType.CAVALRY to 0.95,
        // 攻 REGULAR
        ArmyType.REGULAR to ArmyType.ELITE to 0.95,
        ArmyType.REGULAR to ArmyType.REGULAR to 1.00,
        ArmyType.REGULAR to ArmyType.MILITIA to 1.05,
        ArmyType.REGULAR to ArmyType.CAVALRY to 0.90,
        // 攻 MILITIA
        ArmyType.MILITIA to ArmyType.ELITE to 0.85,
        ArmyType.MILITIA to ArmyType.REGULAR to 0.90,
        ArmyType.MILITIA to ArmyType.MILITIA to 1.00,
        ArmyType.MILITIA to ArmyType.CAVALRY to 0.80,
    )

    /** 兵种相克系数：攻方 [attacker] 对守方 [defender] 的边际效率；未知组合兜底 1.0。 */
    fun typeFactor(attacker: ArmyType, defender: ArmyType): Double =
        TYPE_MATCHUP[attacker to defender] ?: 1.0

    // ── 临战士气折减（M5）───────────────────────────────────────────────────
    // 士气越高己方效率越足；BROKEN 溃散部队组织度崩塌，效率压到 0.70。STEADY 中性 1.0，
    // 基线稳态对局不被改动。
    private val MORALE_EFFICIENCY: Map<Morale, Double> = mapOf(
        Morale.HIGH to 1.15,
        Morale.STEADY to 1.00,
        Morale.WAVERING to 0.85,
        Morale.BROKEN to 0.70,
    )

    /** 士气效率系数；未知档位兜底 1.0（与 Morale.fromLabel 保守兜底口径一致）。 */
    fun moraleFactor(morale: Morale): Double = MORALE_EFFICIENCY[morale] ?: 1.0

    // ── 断粮惩罚（M5）───────────────────────────────────────────────────────
    // 触发口径与 MoraleSystem 推进一致：supply <= 0 且断粮连续回合超阈。阈值引用
    // MoraleSystem.SUPPLY_CUT_TURNS，不另立字面量，避免疲劳加速与战斗折减阈值漂移。
    private const val SUPPLY_CUT_EFFICIENCY: Double = 0.75

    /** 断粮军队的效率折减；补给未断或断粮未超阈返回 1.0。 */
    fun supplyCutFactor(corps: Corps): Double =
        if (corps.supply <= 0 && corps.supplyCutTurns > MoraleSystem.SUPPLY_CUT_TURNS) {
            SUPPLY_CUT_EFFICIENCY
        } else {
            1.0
        }

    // ── 地形据守（M5）───────────────────────────────────────────────────────
    // 山林 / 丘陵据守抬高守方效率；既有 highGroundDef 高地 ×1.5 独立叠乘，本表不替代它。
    // 水 / 雪 / 平原不在据守加成内：水域对攻守双方都不利，Snow 与 PLAIN 同口径中性。
    private val TERRAIN_DEFENSE: Map<TerrainKind, Double> = mapOf(
        TerrainKind.WATER to 1.00,
        TerrainKind.PLAIN to 1.00,
        TerrainKind.HILL to 1.10,
        TerrainKind.MOUNTAIN to 1.25,
        TerrainKind.SNOW to 1.00,
    )

    /** 守方地形据守系数；未收录地形兜底 1.0。 */
    fun terrainDefFactor(terrain: TerrainKind): Double = TERRAIN_DEFENSE[terrain] ?: 1.0

    /** 伏击方伤害倍率（§三：伏击中伏击方优先判定、伤害 +2x）。 */
    const val AMBUSH_MULTIPLIER: Double = 2.0

    /** 制高点防御倍率（§三：一方在制高点 → 防御 +1.5x）。 */
    const val HIGH_GROUND_MULTIPLIER: Double = 1.5

    /** 单场遭遇基础损耗率（占双方兵力均值的比例）。 */
    const val CASUALTY_RATE: Double = 0.4
}
