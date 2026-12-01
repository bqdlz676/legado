package io.legado.app.core.campaign

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * 战役沙盘 · 多路斥候情报合成与可信度推演内核（纯 JVM，功能侧冻结项）。
 *
 * 〔本件定位〕多路斥候（降卒口供 / 逃兵目击 / 乡民传闻）报回同一敌情的兵力、方位、动向，
 * 按经验、距离、能见度、来源、新旧逐条给可信度权重：一致则提置信，矛盾则给区间并标注矛盾点，
 * 权重过低落不可靠，缺位越界落数据不足；另按动兵方位与粮道方向背离估算诈兵嫌疑与再探建议。
 * 只出不可变快照与封闭结论，不持状态、不读时钟、不抛运行时异常。
 *
 * 〔分工·冻结〕W101 围点打援 [SiegeReliefContract] 消费本件结论做攻城节奏决策；本件只合成情报，
 * **不下战役决策**（不判急攻 / 阻援 / 打援 / 弃围）。W117 行军日程 [MarchScheduleContract]
 * 另算己方部队行程粮草；本件不算行程、不排日程。情报卡、沙盘迷雾、斥候标记与镜头联动归视觉侧；
 * core 零 `android.*` / `io.legado.app.ui.*` import（纯度闸 check-core-purity.py 机械判红）。
 *
 * 〔模型口径〕权重 = 经验 × 距离 × 能见度 × 来源 × 时间衰减 × 自陈可信度，连乘夹回 [0,1]，
 * 阈值集中在 [Contract]。结论优先级：数据闸门 → 整体不可靠 → 矛盾 → 一致收口。
 * 〔边界冻结〕空表 / 兵力 ≤ 0 / 方位 ∉ [0,360) / 经验 ∉ [0,5] / 距离 < 0 / 可信度 ∉ [0,1] /
 * 时间戳 < 0 或晚于参考时（未来倒序）→ InsufficientData；全权重低于下限 → Unreliable；
 * 字段矛盾 → Conflicted；一致可靠 → Judged。不抛异常、不补默认值、不猜敌情、不出空白态。
 */
interface ScoutIntelContract {

    /** 消息来源：四类出处，各带来源因子（基准 1.00 = 斥候亲探）；档位口径见 [Contract]。 */
    enum class IntelSource(val sourceFactor: Double) {
        SCOUT(1.00),      // 斥候亲探：目视近察可复核，基准档。
        DESERTER(0.80),   // 降卒口供：亲历但有求生饰辞倾向，推演档 0.80。
        FUGITIVE(0.65),   // 逃兵目击：见闻片面、惊魂未定，推演档 0.65。
        VILLAGER(0.50),   // 乡民传闻：道听途说辗转转述，最远一档 0.50。
    }

    /** 天气能见度：四类侦察环境，各带能见度因子（基准 1.00 = 晴）。 */
    enum class Visibility(val visibilityFactor: Double) {
        CLEAR(1.00),   // 晴：目视无阻，基准档。
        CLOUDY(0.85),  // 阴：远物轮廓模糊，推演档 0.85。
        FOGGY(0.55),   // 雾：近可见远难辨，推演档 0.55。
        NIGHT(0.60),   // 夜：灯火辨识方位易偏，推演档 0.60。
    }

    /** 敌方动向候选：进逼 / 后撤 / 侧翼机动 / 扎营待机；合成后按加权票序列出候选。 */
    enum class EnemyMovement {
        ADVANCE, RETREAT, FLANK, CAMPED,
    }

    /** 兵力闭区间（不可变）；[lower] 保守下限、[upper] 宽松上限，两端夹回 ≥ 0。 */
    data class StrengthInterval(val lower: Double, val upper: Double)

    /** 方位闭区间（不可变，度）；跨 0° 接缝的环形歧义本件不做归并，交上层地图侧标注。 */
    data class BearingInterval(val lowerDeg: Double, val upperDeg: Double)

    /**
     * 动向候选（不可变）：[confidence] 综合置信 ∈ [0,1]；[weightedShare] 加权票占比 ∈ [0,1]。
     */
    data class MovementCandidate(
        val movement: EnemyMovement,
        val confidence: Double,
        val weightedShare: Double,
    )

    /**
     * 合成情报快照（不可变纯数据）：区间、候选、诈兵嫌疑与再探建议均为确定性派生值。
     * @param recommendRecon 是否建议再探：置信不足或嫌疑过高时为 true
     * @param reasons 逐条写明合成依据与口径
     */
    data class SynthesizedIntel(
        val strength: StrengthInterval,
        val bearing: BearingInterval,
        val candidates: List<MovementCandidate>,
        val feintSuspicion: Double,
        val weightedMeanStrength: Double,
        val weightedMeanBearing: Double,
        val recommendRecon: Boolean,
        val reasons: List<String>,
    )

    /**
     * 斥候情报请求快照（不可变纯数据）；空白标识 / 越界字段落 InsufficientData，不补默认值。
     * @param grainRouteDirectionDeg 我方粮道方位（度，0..360），用于诈兵方位背离比对
     * @param now 参考时间戳（毫秒，0 基）；晚于本值的回报按未来倒序拒绝
     * @param intel 多路情报表；空表 = 无斥候回报，不按「敌情平稳」兜底
     */
    data class ScoutIntelRequest(
        val armyId: String,
        val grainRouteDirectionDeg: Double,
        val now: Long,
        val intel: List<ScoutIntel>,
    )

    /**
     * 单路斥候情报快照（不可变纯数据）。
     * @param scoutExperience 经验档位 0..5（0 新兵，5 老将），越界落 InsufficientData
     * @param distanceKm 距敌里程（公里），必须 ≥ 0
     * @param reportedAt 报回时间戳（毫秒，0 基），必须 ≥ 0 且 ≤ 请求参考时
     * @param strength 报回兵力，必须 > 0；[bearingDeg] 必须 ∈ [0,360)
     * @param selfCredibility 斥候自陈可信程度 ∈ [0,1]，越界为显式边界分支
     */
    data class ScoutIntel(
        val intelId: String,
        val scoutId: String,
        val scoutExperience: Int,
        val distanceKm: Double,
        val visibility: Visibility,
        val source: IntelSource,
        val reportedAt: Long,
        val strength: Double,
        val bearingDeg: Double,
        val movement: EnemyMovement,
        val selfCredibility: Double,
    )

    /**
     * 情报合成封闭结论：已定判断 / 多路矛盾 / 整体不可靠 / 数据不足，四态互斥，禁 null 兜底；
     * 上层按 sealed 分支逐态接战，不得把 InsufficientData 解释为「敌情无异常」。
     */
    sealed interface ScoutIntelOutcome {

        /** 已定判断：[intel] 合成快照；[confidence] 整体置信 ∈ [0,1]。 */
        data class Judged(
            val intel: SynthesizedIntel,
            val confidence: Double,
        ) : ScoutIntelOutcome

        /** 多路矛盾：[contradictions] 逐条标注矛盾字段；区间与候选仅供参考，不得偷成定值。 */
        data class Conflicted(
            val intel: SynthesizedIntel,
            val contradictions: List<String>,
            val reason: String,
        ) : ScoutIntelOutcome

        /** 整体不可靠：各路权重均低于下限；[reason] 写明不可靠依据，上层应补可靠斥候再探。 */
        data class Unreliable(
            val intel: SynthesizedIntel,
            val reason: String,
        ) : ScoutIntelOutcome

        /** 数据不足：非法 / 缺位输入；上层走待补数据分支，不得解释为「可按原计划行动」。 */
        data class InsufficientData(val reason: String) : ScoutIntelOutcome
    }

    /** 判定规则口径（纯函数，阈值常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 兵力合法下界（开区间）：≤ 本值即数据异常；零敌不报兵力。 */
        const val MIN_STRENGTH: Double = 0.0

        /** 方位合法下界（闭区间，度）：小于本值即方位越界。 */
        const val MIN_BEARING_DEG: Double = 0.0

        /** 方位合法上界（开区间，度）：≥ 本值即方位越界。 */
        const val MAX_BEARING_DEG: Double = 360.0

        /** 经验档位合法下界（闭区间）：新兵档。 */
        const val MIN_EXPERIENCE: Int = 0

        /** 经验档位合法上界（闭区间）：老将档。 */
        const val MAX_EXPERIENCE: Int = 5

        /** 自陈可信度合法下界（闭区间）。 */
        const val MIN_CREDIBILITY: Double = 0.0

        /** 自陈可信度合法上界（闭区间）。 */
        const val MAX_CREDIBILITY: Double = 1.0

        /** 时间戳合法下界（闭区间，毫秒）：负时间戳属日历数据异常。 */
        const val MIN_TIMESTAMP: Long = 0L

        /** 一日毫秒数：时间衰减按日折半，避免与单帧时间口径混用。 */
        const val DAY_MS: Long = 86_400_000L

        /** 经验因子基准：0 档新兵取本值；每档加 [EXPERIENCE_STEP]，上限夹回 1.00。推演 0.60，B 段复核。 */
        const val EXPERIENCE_BASE: Double = 0.60

        /** 经验因子档差：每档老兵经验加成本值，见 [EXPERIENCE_BASE]。 */
        const val EXPERIENCE_STEP: Double = 0.08

        /** 距离衰减里程（公里）：距离因子 = 1 − 里程 ÷ 本值，下限夹回 [MIN_DISTANCE_FACTOR]。推演 30 公里。 */
        const val MAX_SCOUT_DISTANCE_KM: Double = 30.0

        /** 距离因子下限：贴地极远仍留一成五残余权重，不归零抹掉情报。 */
        const val MIN_DISTANCE_FACTOR: Double = 0.15

        /** 时间衰减半衰期（日）：旧报按 2^(−age/半衰期) 折减，下限夹回 [TIME_FACTOR_FLOOR]。推演 2 日。 */
        const val TIME_DECAY_HALF_LIFE_DAYS: Double = 2.0

        /** 时间衰减因子下限：陈旧情报仍留残余权重，不按「过期即作废」静默丢弃。 */
        const val TIME_FACTOR_FLOOR: Double = 0.15

        /** 兵力一致容差（相对比例）：极差 ÷ 加权点估 ≤ 本值视为一致；超出落矛盾。推演 0.25。 */
        const val STRENGTH_TOLERANCE_RATIO: Double = 0.25

        /** 方位一致容差（度）：两路环形差 ≤ 本值视为一致；超出落矛盾。推演 30°。 */
        const val BEARING_TOLERANCE_DEG: Double = 30.0

        /** 不可靠权重下限：各路权重均 < 本值落 Unreliable；推演 0.20。 */
        const val UNRELIABLE_WEIGHT_FLOOR: Double = 0.20

        /** 再探置信下限：整体置信 < 本值即建议再探；推演 0.55。 */
        const val RECON_CONFIDENCE_THRESHOLD: Double = 0.55

        /** 诈兵嫌疑上限门槛：嫌疑 > 本值即触发再探建议；推演 0.60。 */
        const val FEINT_SUSPICION_THRESHOLD: Double = 0.60

        /** 诈兵相合口径：方位环形差 ≤ 本值视为方向相合（真逼粮道方向），超出按背离计嫌疑。推演 45°。 */
        const val FEINT_ALIGNED_DEG: Double = 45.0

        /**
         * 纯函数合成：请求快照 → 四态封闭结论。校验顺序：标识空白 → 各字段闸门 →
         * 权重逐条结算 → 整体不可靠 → 一致 / 矛盾分流。本函数纯：不读时钟 / 平台状态，不抛异常。
         */
        fun judge(request: ScoutIntelRequest): ScoutIntelOutcome {
            val dataIssue = validate(request)
            if (dataIssue != null) return ScoutIntelOutcome.InsufficientData(dataIssue)

            val weighted = request.intel.map { it to weight(it, request.now) }
            val totalWeight = weighted.sumOf { it.second }.coerceAtLeast(MIN_STRENGTH)

            // 整体不可靠：各路权重全低于下限，传闻叠加恶劣条件，不硬出定值判断。
            val maxWeight = weighted.maxOf { it.second }
            if (maxWeight < UNRELIABLE_WEIGHT_FLOOR) {
                val snapshot = synthesize(request, weighted, totalWeight)
                return ScoutIntelOutcome.Unreliable(
                    intel = snapshot,
                    reason = "各路情报权重最高仅 ${"%.2f".format(maxWeight)}（下限 " +
                        "${"%.2f".format(UNRELIABLE_WEIGHT_FLOOR)}），多为传闻 / 雾夜 / 老旧回报，" +
                        "整体不可靠，宜补可靠斥候再探",
                )
            }

            val snapshot = synthesize(request, weighted, totalWeight)
            val contradictions = detectContradictions(weighted)

            // 矛盾分流：字段分歧落 Conflicted，附区间与矛盾点，不偷定单值。
            if (contradictions.isNotEmpty()) {
                return ScoutIntelOutcome.Conflicted(
                    intel = snapshot,
                    contradictions = contradictions,
                    reason = "多路情报在 " + contradictions.joinToString("、") +
                        " 上互相分歧，结论仅以区间与候选呈现，需再探核实",
                )
            }

            return ScoutIntelOutcome.Judged(
                intel = snapshot,
                confidence = confidenceOf(totalWeight, weighted),
            )
        }

        /** 数据闸门：返回中文理由即 InsufficientData；null = 字段齐备可进合成。 */
        private fun validate(request: ScoutIntelRequest): String? {
            if (request.armyId.isBlank()) return "我方部队标识空白，情报记录无法归属"
            if (!isBearing(request.grainRouteDirectionDeg)) {
                return "粮道方位为 ${request.grainRouteDirectionDeg}（方位须 ∈ [0,360)），方向数据越界"
            }
            if (request.intel.isEmpty()) return "情报表为空：无斥候回报，不按「敌情平稳」兜底"
            for (intel in request.intel) {
                if (intel.intelId.isBlank()) return "存在情报标识空白的记录，情报无法归属"
                if (intel.scoutId.isBlank()) return "斥候标识空白，情报「${intel.intelId}」无法归属"
                if (intel.strength <= MIN_STRENGTH) return "情报「${intel.intelId}」兵力为 ${intel.strength}（≤ 0），兵力数据异常"
                if (!isBearing(intel.bearingDeg)) return "情报「${intel.intelId}」方位为 ${intel.bearingDeg}（须 ∈ [0,360)），方位越界"
                if (intel.scoutExperience < MIN_EXPERIENCE || intel.scoutExperience > MAX_EXPERIENCE) {
                    return "情报「${intel.intelId}」经验档位为 ${intel.scoutExperience}（须 ∈ [$MIN_EXPERIENCE,$MAX_EXPERIENCE]），斥候数据越界"
                }
                if (intel.distanceKm < 0.0) return "情报「${intel.intelId}」侦察距离为 ${intel.distanceKm}（< 0），位置数据异常"
                if (intel.selfCredibility < MIN_CREDIBILITY || intel.selfCredibility > MAX_CREDIBILITY) {
                    return "情报「${intel.intelId}」自陈可信度为 ${intel.selfCredibility}（须 ∈ [0,1]），可信度越界"
                }
                if (intel.reportedAt < MIN_TIMESTAMP) return "情报「${intel.intelId}」时间戳为 ${intel.reportedAt}（< 0），日历数据非法"
                if (intel.reportedAt > request.now) {
                    return "情报「${intel.intelId}」报回时间 ${intel.reportedAt} 晚于参考时 ${request.now}，时间戳倒序（未来回报）"
                }
            }
            return null
        }

        /** 方位合法判据：闭下界、开上界，360° 按 0° 接缝归上层地图侧处理。 */
        private fun isBearing(deg: Double): Boolean =
            deg >= MIN_BEARING_DEG && deg < MAX_BEARING_DEG

        /** 单路权重：经验 × 距离 × 能见度 × 来源 × 时间衰减 × 自陈可信度，连乘夹回 [0,1]。 */
        private fun weight(intel: ScoutIntel, now: Long): Double {
            val expFactor = (EXPERIENCE_BASE + EXPERIENCE_STEP * intel.scoutExperience).coerceAtMost(1.0)
            val distFactor = max(MIN_DISTANCE_FACTOR, 1.0 - intel.distanceKm / MAX_SCOUT_DISTANCE_KM)
            val ageDays = (now - intel.reportedAt).toDouble() / DAY_MS
            val timeFactor = max(TIME_FACTOR_FLOOR, 2.0.pow(-ageDays / TIME_DECAY_HALF_LIFE_DAYS))
            val raw = expFactor * distFactor *
                intel.visibility.visibilityFactor * intel.source.sourceFactor *
                timeFactor * intel.selfCredibility
            return raw.coerceIn(0.0, 1.0)
        }

        /** 合成快照：加权点估、区间、动向候选、诈兵嫌疑与再探建议，全部确定性派生。 */
        private fun synthesize(
            request: ScoutIntelRequest,
            weighted: List<Pair<ScoutIntel, Double>>,
            totalWeight: Double,
        ): SynthesizedIntel {
            val meanStrength = weighted.sumOf { it.first.strength * it.second } / totalWeight
            val meanBearing = weighted.sumOf { it.first.bearingDeg * it.second } / totalWeight
            val strengths = weighted.map { it.first.strength }
            val bearings = weighted.map { it.first.bearingDeg }

            val strengthSpread = strengths.max() - strengths.min()
            val strength = StrengthInterval(
                lower = max(MIN_STRENGTH, meanStrength - strengthSpread / 2.0),
                upper = meanStrength + strengthSpread / 2.0,
            )
            val bearing = BearingInterval(
                lowerDeg = bearings.min().coerceIn(MIN_BEARING_DEG, MAX_BEARING_DEG),
                upperDeg = bearings.max().coerceIn(MIN_BEARING_DEG, MAX_BEARING_DEG),
            )

            val candidates = movementCandidates(weighted, totalWeight)
            val suspicion = feintSuspicion(weighted, totalWeight, request.grainRouteDirectionDeg)
            val confidence = confidenceOf(totalWeight, weighted)
            val recommendRecon = confidence < RECON_CONFIDENCE_THRESHOLD ||
                suspicion > FEINT_SUSPICION_THRESHOLD

            val reasons = mutableListOf(
                "共 ${weighted.size} 路情报，加权兵力点估 ${"%.1f".format(meanStrength)}，" +
                    "加权方位点估 ${"%.1f".format(meanBearing)}°",
                "诈兵嫌疑 ${"%.2f".format(suspicion)}（粮道方位 " +
                    "${"%.1f".format(request.grainRouteDirectionDeg)}°）",
                "整体置信 ${"%.2f".format(confidence)}，" +
                    if (recommendRecon) "建议再探核实" else "置信可支撑取用",
            )
            return SynthesizedIntel(
                strength = strength,
                bearing = bearing,
                candidates = candidates,
                feintSuspicion = suspicion,
                weightedMeanStrength = meanStrength,
                weightedMeanBearing = meanBearing,
                recommendRecon = recommendRecon,
                reasons = reasons,
            )
        }

        /** 整体置信：平均权重为主，一致性与路数加成；夹回 [0,1]。 */
        private fun confidenceOf(
            totalWeight: Double,
            weighted: List<Pair<ScoutIntel, Double>>,
        ): Double {
            val avgWeight = totalWeight / weighted.size
            val reportBonus = min(1.0, weighted.size / 3.0)
            val agreement = if (detectContradictions(weighted).isEmpty()) 1.0 else 0.4
            val raw = avgWeight * 0.60 + agreement * 0.30 + reportBonus * 0.10
            return raw.coerceIn(0.0, 1.0)
        }

        /** 动向候选分组：加权票占比与组内置信，按置信降序、枚举名兜底确定性。 */
        private fun movementCandidates(
            weighted: List<Pair<ScoutIntel, Double>>,
            totalWeight: Double,
        ): List<MovementCandidate> {
            val byMovement = weighted.groupBy { it.first.movement }
            return byMovement.map { (movement, group) ->
                val groupWeight = group.sumOf { it.second }
                val share = groupWeight / totalWeight
                val groupAvg = groupWeight / group.size
                MovementCandidate(
                    movement = movement,
                    confidence = (share * groupAvg).coerceIn(0.0, 1.0),
                    weightedShare = share.coerceIn(0.0, 1.0),
                )
            }.sortedWith(compareByDescending<MovementCandidate> { it.confidence }.thenBy { it.movement.name })
        }

        /** 诈兵嫌疑：方位与粮道环形差越大嫌疑越高；后撤 / 扎营嫌疑折半；按权重加权平均。 */
        private fun feintSuspicion(
            weighted: List<Pair<ScoutIntel, Double>>,
            totalWeight: Double,
            grainDeg: Double,
        ): Double {
            val raw = weighted.sumOf { (intel, w) ->
                val diff = bearingDiff(intel.bearingDeg, grainDeg)
                val alignedBonus = if (diff <= FEINT_ALIGNED_DEG) 0.0 else
                    (diff - FEINT_ALIGNED_DEG) / (MAX_BEARING_DEG / 2.0 - FEINT_ALIGNED_DEG)
                val postureFactor = when (intel.movement) {
                    EnemyMovement.ADVANCE, EnemyMovement.FLANK -> 1.0
                    EnemyMovement.RETREAT, EnemyMovement.CAMPED -> 0.5
                }
                w * alignedBonus * postureFactor
            }
            return (raw / totalWeight).coerceIn(0.0, 1.0)
        }

        /** 矛盾点标注：兵力 / 方位 / 动向三类分歧逐条落中文条目，供 Conflicted 携带。 */
        private fun detectContradictions(
            weighted: List<Pair<ScoutIntel, Double>>,
        ): List<String> {
            val out = mutableListOf<String>()
            val strengths = weighted.map { it.first.strength }
            val bearings = weighted.map { it.first.bearingDeg }
            val movements = weighted.map { it.first.movement }

            val meanStrength = weighted.sumOf { it.first.strength * it.second } /
                weighted.sumOf { it.second }.coerceAtLeast(MIN_STRENGTH)
            val strengthSpread = strengths.max() - strengths.min()
            if (meanStrength > MIN_STRENGTH &&
                strengthSpread / meanStrength > STRENGTH_TOLERANCE_RATIO
            ) {
                out.add("兵力（${strengths.min()} ~ ${strengths.max()}，超容差 " +
                    "${"%.0f".format(STRENGTH_TOLERANCE_RATIO * 100)}%）")
            }

            val pairwise = bearings.flatMapIndexed { i, a ->
                bearings.drop(i + 1).map { b -> bearingDiff(a, b) }
            }
            if (pairwise.any { it > BEARING_TOLERANCE_DEG }) {
                out.add("方位（极差 ${"%.1f".format(bearings.max() - bearings.min())}°，超容差 " +
                    "${"%.1f".format(BEARING_TOLERANCE_DEG)}°）")
            }

            if (movements.distinct().size > 1) {
                out.add("动向（${movements.distinct().joinToString(" / ") { it.name }}）")
            }
            return out
        }

        /** 环形方位差（度）：≤ 180°，跨 0° 接缝取近程角。 */
        private fun bearingDiff(a: Double, b: Double): Double {
            val d = abs(a - b) % MAX_BEARING_DEG
            return if (d > MAX_BEARING_DEG / 2.0) MAX_BEARING_DEG - d else d
        }
    }
}

/**
 * 斥候情报纯函数顾问（归功能侧）：规则收口在 [ScoutIntelContract.Contract]，
 * 本对象只做门面转发。写法口径同 [SiegeReliefAdvisor]：全限定嵌套类型，不裸写、不 typealias 绕行。
 */
object ScoutIntelAdvisor : ScoutIntelContract {

    /** 情报合成门面：委托 [ScoutIntelContract.Contract.judge]，纯函数无附加状态。 */
    fun judge(request: ScoutIntelContract.ScoutIntelRequest): ScoutIntelContract.ScoutIntelOutcome =
        ScoutIntelContract.Contract.judge(request)
}
