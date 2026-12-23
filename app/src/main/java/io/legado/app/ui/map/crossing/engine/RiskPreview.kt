package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.CorpsView
import io.legado.app.ui.map.crossing.model.Geo
import io.legado.app.ui.map.crossing.model.Intent
import io.legado.app.ui.map.crossing.model.Morale
import io.legado.app.ui.map.crossing.model.visionRadiusCells
import io.legado.app.ui.map.crossing.terrain.GeoProjection
import io.legado.app.ui.map.crossing.terrain.TerrainCost
import kotlin.math.roundToInt

/**
 * M6 下令前风险预演（纯 JVM 只读投影，沙盘推演-GOTY标杆设计-20261218.md §机制 M6）。
 *
 * 下令前对选中军快照做只读估算：是否可能接战、疲劳与士气走向、情报盲区提示；
 * 不写运行态、不推进回合、无时钟、无随机、不接 UI。
 *
 * 字段边界（基线 54acf5034）：[CorpsView] 不下发 supply / supplyCutTurns / 地形类别 /
 * 高地标志（GOTY-03 未合入本基线），本预演一律不引用这些字段；断粮与高地风险待视图层
 * 补齐字段后再扩。阈值与折减全部复用既有口径：[MoraleSystem] 疲劳档位、[TerrainCost]
 * 疲劳速度折减与天候折减、[ArmyType.visionRadiusCells] 视野半径、
 * [CampaignController.BASE_DAILY_CELLS] 日行基数；本层不新造平衡倍率。
 */
object RiskPreview {

    /** 预演风险三档：安全 / 可能接战 / 高危冒进（M6 分档口径）。 */
    enum class RiskTier { SAFE, CONTACT, HAZARDOUS }

    /** 疲劳走向：平稳 / 偏高（逼近士气降级线）/ 临界（触顶）。 */
    enum class FatigueTrend { STABLE, RISING, CRITICAL }

    // ── hazard 旗标：只做语义标签，壳层按标签挂文案，不映射纯色块 ──

    /** 选中军缺失 / 溃散 / 投降 / 无兵力：预演回落安全档。 */
    const val FLAG_DEGRADED: String = "DEGRADED"

    /** 疲劳超过士气降级线（复用 [MoraleSystem.FATIGUE_MORALE_DROP]）。 */
    const val FLAG_FATIGUE_HIGH: String = "FATIGUE_HIGH"

    /** 疲劳触顶（复用 [MoraleSystem.FATIGUE_MAX]）。 */
    const val FLAG_FATIGUE_MAX: String = "FATIGUE_MAX"

    /** 士气动摇。 */
    const val FLAG_MORALE_WAVERING: String = "MORALE_WAVERING"

    /** 士气溃散。 */
    const val FLAG_MORALE_BROKEN: String = "MORALE_BROKEN"

    /** 预判进入已观测敌军接触圈。 */
    const val FLAG_CONTACT: String = "CONTACT"

    /** 本回合暴露姿态（视图层既有字段，只读引用）。 */
    const val FLAG_EXPOSED: String = "EXPOSED"

    /** 本回合侧翼路线被迫降级（视图层既有字段，只读引用）。 */
    const val FLAG_ROUTE_DEGRADED: String = "ROUTE_DEGRADED"

    /** 存在未观测（情报盲区）敌军；本层只计数，不下发其位置与意图。 */
    const val FLAG_INTEL_BLIND: String = "INTEL_BLIND"

    /** 选中军缺目标点。 */
    const val FLAG_TARGET_MISSING: String = "TARGET_MISSING"

    /** 缺投影口径，距离接战判定未能核验；只按意图信号给接触提示。 */
    const val FLAG_CONTACT_UNVERIFIABLE: String = "CONTACT_UNVERIFIABLE"

    /**
     * 视为主动接战的敌军意图；口径对齐 [IntentResolver] 优先级表中的进攻类意图，
     * 撤退 / 支援 / 据守 / 维持不计入主动接触。
     */
    private val HOSTILE_INTENTS: Set<Intent> = setOf(
        Intent.FIGHT,
        Intent.ADVANCE,
        Intent.FLANK,
        Intent.SEIZE,
        Intent.RAPID,
        Intent.BREAKOUT,
        Intent.AMBUSH,
    )

    /**
     * 预演结论：档位 + 接触预判 + 旗标 + 疲劳走向 + 日行预算 + 敌我观测计数。
     * 结论内不含任何敌军姓名 / 坐标：盲区敌军只经 [blindEnemyCount] 计数。
     */
    data class RiskPreviewResult(
        val tier: RiskTier,
        val contact: Boolean,
        val hazardFlags: Set<String>,
        val fatigueTrend: FatigueTrend,
        val moraleAtRisk: Boolean,
        val reachBudgetCells: Int,
        val observedEnemyCount: Int,
        val blindEnemyCount: Int,
        val degraded: Boolean,
    )

    /**
     * 预演一支选中军的下令风险。
     *
     * @param selected 选中军快照；null / 未存活 / 投降 / 兵力 ≤0 → 退化回落安全档，不抛。
     * @param enemies 快照内其余军队视图；本层自行区分已观测与盲区，盲区敌军只计数、不泄露具体信息。
     * @param weatherCondition 天候定性标签（`WeatherDef.condition`）；null / 未知按晴朗基准 1.0，
     *        折减复用 [TerrainCost.weatherModifier]。
     * @param projection 投影（提供米制距离与单格边长）；null 时距离接触判定跳过，
     *        只按敌军意图信号判接触并挂 [FLAG_CONTACT_UNVERIFIABLE]，不因此崩。
     */
    fun preview(
        selected: CorpsView?,
        enemies: List<CorpsView>,
        weatherCondition: String? = null,
        projection: GeoProjection? = null,
    ): RiskPreviewResult {
        val flags = mutableSetOf<String>()

        // 退化输入：选中军不可作战 → 安全档；盲区计数仍如实上报，不抛异常。
        if (selected == null || !selected.alive || selected.surrendered || selected.strength <= 0.0) {
            val blind = enemies.count { !it.observed }
            flags += FLAG_DEGRADED
            if (blind > 0) flags += FLAG_INTEL_BLIND
            return RiskPreviewResult(
                tier = RiskTier.SAFE,
                contact = false,
                hazardFlags = flags,
                fatigueTrend = FatigueTrend.STABLE,
                moraleAtRisk = false,
                reachBudgetCells = 0,
                observedEnemyCount = enemies.count { it.observed },
                blindEnemyCount = blind,
                degraded = true,
            )
        }

        val observedEnemies = enemies.filter { it.observed }
        val blindEnemies = enemies.filter { !it.observed }
        if (blindEnemies.isNotEmpty()) flags += FLAG_INTEL_BLIND

        // 疲劳走向：阈值复用 MoraleSystem 既有档位（>4 降一级，封顶 5）。
        val fatigue = selected.fatigue.coerceAtLeast(0.0)
        val fatigueTrend = when {
            fatigue >= MoraleSystem.FATIGUE_MAX -> FatigueTrend.CRITICAL
            fatigue > MoraleSystem.FATIGUE_MORALE_DROP -> FatigueTrend.RISING
            else -> FatigueTrend.STABLE
        }
        when {
            fatigue >= MoraleSystem.FATIGUE_MAX -> flags += FLAG_FATIGUE_MAX
            fatigue > MoraleSystem.FATIGUE_MORALE_DROP -> flags += FLAG_FATIGUE_HIGH
        }

        // 士气风险：动摇 / 溃散，或疲劳已压到士气降级线以上。
        val moraleAtRisk = selected.morale == Morale.WAVERING ||
            selected.morale == Morale.BROKEN ||
            fatigue > MoraleSystem.FATIGUE_MORALE_DROP
        if (selected.morale == Morale.WAVERING) flags += FLAG_MORALE_WAVERING
        if (selected.morale == Morale.BROKEN) flags += FLAG_MORALE_BROKEN

        if (selected.exposed) flags += FLAG_EXPOSED
        if (selected.routeDegraded) flags += FLAG_ROUTE_DEGRADED
        if (selected.targetLat == null || selected.targetLng == null) flags += FLAG_TARGET_MISSING

        // 接触预判：已观测敌军在其自身视野圈内（watchedBy 口径，半径取兵种视野），
        // 或其意图属于主动接战类。盲区敌军不参与接触判定（位置 / 意图被掩码）。
        var contact = false
        var contactUnverifiable = false
        val ownGeo = Geo(selected.lat, selected.lng)
        for (enemy in observedEnemies) {
            if (enemy.intent?.let { it in HOSTILE_INTENTS } == true) contact = true
            val reportLat = enemy.reportLat
            val reportLng = enemy.reportLng
            if (projection != null && reportLat != null && reportLng != null) {
                val meters = projection.distanceMeters(ownGeo, Geo(reportLat, reportLng))
                val cells = meters / projection.cellSizeMeters
                if (cells <= enemy.type.visionRadiusCells) contact = true
            } else if (reportLat != null && reportLng != null) {
                contactUnverifiable = true
            }
        }
        if (contact) flags += FLAG_CONTACT
        if (contactUnverifiable) flags += FLAG_CONTACT_UNVERIFIABLE

        // 日行预算估算：基数 × 兵种速度 × 天候折减 × 疲劳折减。视图层无地形类别，
        // 此处不叠地形速度系数；地形代价由寻路层在实际行军时按既有口径处理。
        val weatherMod = TerrainCost.weatherModifier(weatherCondition)
        val fatiguePenalty = 1.0 / (1.0 + fatigue * TerrainCost.FATIGUE_SPEED_PENALTY)
        val reachBudget = (CampaignController.BASE_DAILY_CELLS * selected.type.speedBase *
            weatherMod * fatiguePenalty).roundToInt().coerceAtLeast(1)

        // 档位裁决（单调：疲劳升高 / 士气走低只会让 weakened 由假转真，档位不允许回落）：
        // 溃散 → 高危；接触且自身虚弱 → 高危；接触或自身虚弱 → 可能接战；其余安全。
        val tier = when {
            selected.morale == Morale.BROKEN -> RiskTier.HAZARDOUS
            contact && moraleAtRisk -> RiskTier.HAZARDOUS
            contact || moraleAtRisk -> RiskTier.CONTACT
            else -> RiskTier.SAFE
        }

        return RiskPreviewResult(
            tier = tier,
            contact = contact,
            hazardFlags = flags,
            fatigueTrend = fatigueTrend,
            moraleAtRisk = moraleAtRisk,
            reachBudgetCells = reachBudget,
            observedEnemyCount = observedEnemies.size,
            blindEnemyCount = blindEnemies.size,
            degraded = false,
        )
    }
}
