package io.legado.app.core.campaign

import kotlin.math.min
import kotlin.math.pow

/**
 * 战役沙盘 · 单军行军日程与辎重消耗推演内核（纯 JVM，功能侧冻结项）。
 *
 * 〔本件定位〕给定单支部队的兵力、基础日行程、出发日、限期里程与沿途补给点，按地形与
 * 天候折损日行程，逐日推演：每日推进里程、粮草余量、途经补给点就地征发、断粮日与断粮后
 * 战力衰减 / 溃散风险日，并判定能否在限期内抵达。只出不可变快照与封闭结论，不持有运行时
 * 状态、不读时钟、不抛运行时异常。
 *
 * 〔与既有切片的分工·冻结〕
 * - W101 围点打援 [SiegeReliefContract]：算攻城节奏（先破城 vs 先打援、阙一留守）；
 *   本件不算围城耐久、不判打援取舍，只把单军从出发地到目标点的行程与粮道消耗算清，
 *   其到达日与余粮供围城节奏判断消费。
 * - W94 多方合兵 [CoalitionMarchContract]：编排多支部队向同一合兵点机动、择主帅与并进
 *   队列；本件不算合兵点、不排队列、不合并兵力，只推演单支部队一条路线，多军会合由 W94
 *   消费各方日程结果。
 * - W34 行军路线 [MarchRouteContract]：判逐路段可行进性、断粮折返与宿营点择取；本件不
 *   封死路段通行性、不选宿营地，只在给定可走路线上排日程与粮账。
 * - W11 补给线 [SupplyLineContract]：判后方运力、存量天数与断线后果；本件只记账沿途就地
 *   补给与随军粮草消耗，不评估后方补给线是否被切断。
 * - 沙盘动画、箭头推进、日程表 UI、兵力配色、镜头联动归上层视觉侧；core 零 `android.*` /
 *   `io.legado.app.ui.*` import（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔折损口径·推演待 B 段复核〕规格未给地形 / 天候逐日折损表与单兵日粮额，本件取
 * 「日行程 = 基础日行 × 地形系数 × 天候系数」「日粮耗 = 兵力 × 单兵日粮额 × 天候粮耗倍数」；
 * 系数与档位集中在 [Contract]，逐条在常量 KDoc 标口径与依据，core 内不散落魔法数。
 *
 * 〔结论优先级·写死〕数据闸门 → 逐日推进与就地补给 → 断粮硬条件 → 限期抵达判定；
 * 前置边界命中即返回对应封闭态，不改下游字段。
 *
 * 〔边界口径·冻结〕兵力 ≤ 0、日行程 ≤ 0、出发日非法、限期 ≤ 0、里程 ≤ 0、初始粮草为负、
 * 补给点容量 / 征发上限为负、标识空白重复 → [MarchScheduleOutcome.InsufficientData]；
 * 粮草见底未抵达 → [MarchScheduleOutcome.Starved]；能抵达但逾期 →
 * [MarchScheduleOutcome.Delayed]；按期抵达 → [MarchScheduleOutcome.Scheduled]。
 * 不抛异常、不补默认值、不猜抵达日、不出空白态。
 */
interface MarchScheduleContract {

    /**
     * 行军地形：五类沿途地面，各带日行程速度系数（基准 1.00 = 平原官道）。
     *
     * @param speedFactor 地形单因子（与天候系数相乘前）；系数表集中在 [Contract]，
     *        枚举条目本身不散落魔法数。
     */
    enum class MarchTerrain(val speedFactor: Double) {
        /** 平原：官道 / 旷野平坦易行，基准档，系数 1.00。依据：切片路况梯度「平地」档。 */
        PLAIN(1.00),

        /** 丘陵：起伏爬升拖累步幅，推演档 0.80，介于平原与山地之间。 */
        HILL(0.80),

        /** 山地：崎岖山路绕行攀登，对齐 W01 山径 0.70 再折一档，推演 0.60。 */
        MOUNTAIN(0.60),

        /** 沼泽：陷足拖拽、无路可循，陆地最慢档，推演 0.45。 */
        MARSH(0.45),

        /** 水路：舟行顺流较快但受渡口与水位限制，推演 0.75；不与 W01 涉水封死组合重复判定。 */
        WATERWAY(0.75),
    }

    /**
     * 行军天候：三类影响行程与粮耗的天气；速度因子基准 1.00 = 晴，粮耗倍数 1.00 = 晴。
     *
     * @param speedFactor 天候速度单因子（与地形系数相乘前）
     * @param rationMultiplier 天候粮耗倍数：雨天 / 雪天宿营取暖、湿损补换，粮耗上浮
     */
    enum class MarchWeather(val speedFactor: Double, val rationMultiplier: Double) {
        /** 晴：无降水、能见度与步幅正常，速度 1.00、粮耗倍数 1.00，双基准档。 */
        SUNNY(1.00, 1.00),

        /** 雨：路面湿滑步幅受限，速度推演 0.80；衣装湿损、宿营燃料增加，粮耗 ×1.25。 */
        RAIN(0.80, 1.25),

        /** 雪：积雪掩路抓地力下降，三类天气中最慢，速度推演 0.55；御寒耗粮，粮耗 ×1.15。 */
        SNOW(0.55, 1.15),
    }

    /**
     * 沿途补给点（不可变纯数据）：部队推进到 [atKm] 里程处可就地征发一次。
     *
     * @param pointId 补给点标识；空白串 / 重复登记落 InsufficientData
     * @param pointName 可读名（仅结论描述回源，不参与算账）
     * @param atKm 距出发地里程（公里）；必须 ≥ 0，负值落 InsufficientData
     * @param capacity 补给点可出粮草总量（补给单位）；必须 ≥ 0，负值落 InsufficientData
     * @param requisitionPerSoldier 单兵征发上限（补给单位 / 兵）；就地实发取
     *        `min(capacity, requisitionPerSoldier × 兵力)`；必须 ≥ 0，负值落 InsufficientData
     */
    data class SupplyPoint(
        val pointId: String,
        val pointName: String,
        val atKm: Double,
        val capacity: Double,
        val requisitionPerSoldier: Double,
    )

    /**
     * 逐日节点快照（不可变）：[day] 为出发后第几日（1 基），[cumulativeKm] 为当日收束后
     * 累计推进里程，[rationsAfter] 为当日耗粮与补给结算后的余粮，[resupplied] 为当日补给点
     * 实发粮草（未补给为 0），[pointId] 为当日途经补给点标识（未途经为 null）。
     */
    data class DailyNode(
        val day: Int,
        val cumulativeKm: Double,
        val rationsAfter: Double,
        val resupplied: Double,
        val pointId: String?,
    )

    /**
     * 日程粮草快照（不可变）：按期抵达或断粮收口时随附的逐日台账。
     * @param days 全程（或断粮前）行军日数
     * @param arrivalDay 抵达日（绝对日序 = 出发日 + 行军日数）；断粮态未抵达，取 0
     * @param finalRations 收口日余粮（断粮日 ≤ 0）
     * @param nodes 逐日节点表（按日升序，确定性排列）
     * @param collapseRiskDay 溃散风险日（绝对日序）；未断粮为 null
     */
    data class ScheduleSupply(
        val days: Int,
        val arrivalDay: Int,
        val finalRations: Double,
        val nodes: List<DailyNode>,
        val collapseRiskDay: Int?,
    )

    /**
     * 行军日程请求快照（不可变纯数据）；空白 / 越界标识落 InsufficientData，不补默认值。
     *
     * @param armyId 部队标识；空白串落 InsufficientData
     * @param armyName 可读名（仅结论描述回源，不参与算账）
     * @param strength 可战兵力（兵）；必须 > [Contract.MIN_STRENGTH]，≤ 0 为显式边界分支
     * @param baseDailyKm 基础日行（公里 / 日，未乘地形天候系数）；必须 > 0，≤ 0 为显式边界分支
     * @param startDay 出发日（绝对日序，0 基）；必须 ≥ [Contract.MIN_START_DAY]，负值为非法分支
     * @param deadlineDays 限期（自出发日起算的允许行军日数）；必须 ≥ 1，≤ 0 为显式边界分支
     * @param routeDistanceKm 目标里程（公里）；必须 > 0，≤ 0 为显式边界分支
     * @param initialRations 随军初始粮草（补给单位）；必须 ≥ 0，负值落 InsufficientData
     * @param terrain 沿途地形档
     * @param weather 全程天候档（逐日天候细分属上层调度，本件按单一天候推演）
     * @param supplyPoints 沿途补给点表；空表 = 无就地补给，不按「必有补给」兜底
     */
    data class MarchScheduleRequest(
        val armyId: String,
        val armyName: String,
        val strength: Double,
        val baseDailyKm: Double,
        val startDay: Int,
        val deadlineDays: Int,
        val routeDistanceKm: Double,
        val initialRations: Double,
        val terrain: MarchTerrain,
        val weather: MarchWeather,
        val supplyPoints: List<SupplyPoint>,
    )

    /**
     * 日程推演封闭结论：按期抵达 / 逾期延迟 / 断粮 / 数据不足，四态互斥，禁 null 兜底；
     * 上层按 sealed 分支逐态接战，不得把 InsufficientData 解释为「行军顺利」。
     */
    sealed interface MarchScheduleOutcome {

        /**
         * 按期抵达：[days] 为行军日数，[arrivalDay] 为绝对抵达日，[supply] 为逐日粮草台账
         * （含最终余粮与节点表）。
         */
        data class Scheduled(
            val days: Int,
            val arrivalDay: Int,
            val supply: ScheduleSupply,
        ) : MarchScheduleOutcome

        /**
         * 逾期延迟：部队可走完全程但抵达日晚于限期；[shortfall] 为逾期日数（抵达日 − 限期日），
         * [reason] 写明逾期依据；[supply] 附逐日台账供上层评估改道 / 增兵。
         */
        data class Delayed(
            val days: Int,
            val arrivalDay: Int,
            val shortfall: Int,
            val reason: String,
            val supply: ScheduleSupply,
        ) : MarchScheduleOutcome

        /**
         * 断粮：粮草在抵达前见底；[starveDay] 为断粮日（出发后第几日），
         * [collapseRiskDay] 为溃散风险日（断粮日 + 撑持窗口），[reason] 写明断粮依据。
         */
        data class Starved(
            val days: Int,
            val starveDay: Int,
            val collapseRiskDay: Int,
            val reason: String,
            val supply: ScheduleSupply,
        ) : MarchScheduleOutcome

        /** 数据不足：非法 / 缺位输入；上层走待补数据分支，不得解释为「行程可按原计划推进」。 */
        data class InsufficientData(val reason: String) : MarchScheduleOutcome
    }

    /** 判定规则口径（纯函数，阈值常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 兵力合法下界（开区间）：≤ 本值即数据异常；零兵不进日程推演。 */
        const val MIN_STRENGTH: Double = 0.0

        /** 日行程合法下界（开区间）：≤ 0 即数据异常，不按「当日抵达」兜底。 */
        const val MIN_DAILY_KM: Double = 0.0

        /** 出发日合法下界（闭区间）：绝对日序不得为负；负日序属日历数据异常。 */
        const val MIN_START_DAY: Int = 0

        /** 限期合法下界（闭区间）：≤ 0 即数据异常，不按「无限期」兜底。 */
        const val MIN_DEADLINE_DAYS: Int = 1

        /**
         * 单兵日粮额（补给单位 / 兵 / 日）：日粮耗 = 兵力 × 本值 × 天候粮耗倍数。
         * 规格未给随军口粮计量，推演取 1.0（一兵一日一份），B 段对照战例与 W11 存量口径复核。
         */
        const val RATION_PER_SOLDIER_DAY: Double = 1.0

        /**
         * 断粮后撑持窗口（日）：粮草见底后部队仍可勉强维持的日数，超此窗口溃散风险落地。
         * 依据：切片「补给 ≤ 0 持续 3 回合 → RETREAT」「补给断绝 > 3 回合 → 疲劳加速」
         * （落文-原文-06:175 / :91），窗口取 3 日，B 段复核。
         */
        const val STARVE_COLLAPSE_GRACE_DAYS: Int = 3

        /**
         * 断粮后每日战力衰减比例（占当前可战规模，0~1）：断粮日起每日可战兵力按本值折减，
         * 推演取 0.20（每日两成饥疲折损）；规格未给逐日衰减数值，B 段对照 W11 兵力折损档复核。
         */
        const val STARVE_STRENGTH_DECAY_PER_DAY: Double = 0.20

        /**
         * 纯函数推演：请求快照 → 四态封闭结论。
         * 校验顺序：标识空白 → 兵力 / 日行 / 出发日 / 限期 / 里程 / 粮草闸门 → 补给点闸门 →
         * 逐日推进与补给结算 → 断粮硬条件 → 限期抵达判定。本函数纯：不读时钟 / 平台状态，
         * 不抛异常。
         */
        fun schedule(request: MarchScheduleRequest): MarchScheduleOutcome {
            val dataIssue = validate(request)
            if (dataIssue != null) return MarchScheduleOutcome.InsufficientData(dataIssue)

            val speed = effectiveSpeed(request)
            val dailyRation = dailyRation(request)
            val points = sortedPoints(request.supplyPoints)

            var remainingKm = request.routeDistanceKm
            var rations = request.initialRations
            val nodes = mutableListOf<DailyNode>()
            val visited = mutableSetOf<String>()
            var day = 0
            var starveDay: Int? = null

            // 逐日推演：每日推进 ≤ 当日有效日行；抵达终点或断粮即收口，不抽签、不跳日。
            while (remainingKm > 0.0) {
                day += 1
                val marchKm = min(speed, remainingKm)
                remainingKm -= marchKm
                val cumulativeKm = request.routeDistanceKm - remainingKm

                rations -= dailyRation

                // 就地补给：途经补给点按「点容量 ∧ 单兵征发上限 × 兵力」取小，一点只征发一次。
                var resupplied = 0.0
                var hitPointId: String? = null
                for (point in points) {
                    if (point.pointId in visited) continue
                    if (point.atKm <= cumulativeKm) {
                        val cap = point.requisitionPerSoldier * request.strength
                        val amount = min(point.capacity, cap)
                        rations += amount
                        resupplied += amount
                        visited.add(point.pointId)
                        hitPointId = point.pointId
                    }
                }

                nodes.add(
                    DailyNode(
                        day = day,
                        cumulativeKm = cumulativeKm,
                        rationsAfter = rations,
                        resupplied = resupplied,
                        pointId = hitPointId,
                    ),
                )

                // 断粮硬条件：未抵达且余粮见底，先于限期判定收口（同 W11 断粮优先口径）。
                if (rations <= 0.0 && remainingKm > 0.0) {
                    starveDay = day
                    break
                }
            }

            val collapseRiskDay = starveDay?.let {
                request.startDay + it + STARVE_COLLAPSE_GRACE_DAYS
            }

            // 断粮分支：未抵达，附断粮日与溃散风险日，不偷算抵达日。
            if (starveDay != null) {
                val supply = ScheduleSupply(
                    days = day,
                    arrivalDay = 0,
                    finalRations = rations,
                    nodes = nodes.toList(),
                    collapseRiskDay = collapseRiskDay,
                )
                return MarchScheduleOutcome.Starved(
                    days = day,
                    starveDay = starveDay,
                    collapseRiskDay = request.startDay + starveDay + STARVE_COLLAPSE_GRACE_DAYS,
                    reason = "第 $starveDay 日粮草见底（余粮 ${"%.1f".format(rations)}），" +
                        "未抵目标里程；断粮后每日战力折损 " +
                        "${"%.0f".format(STARVE_STRENGTH_DECAY_PER_DAY * 100)}%，" +
                        "溃散风险日为第 ${collapseRiskDay} 日",
                    supply = supply,
                )
            }

            val arrivalDay = request.startDay + day
            val supply = ScheduleSupply(
                days = day,
                arrivalDay = arrivalDay,
                finalRations = rations,
                nodes = nodes.toList(),
                collapseRiskDay = null,
            )

            // 限期判定：行军日数超出限期落 Delayed，shortfall 为逾期日数；按期落 Scheduled。
            if (day > request.deadlineDays) {
                val shortfall = day - request.deadlineDays
                return MarchScheduleOutcome.Delayed(
                    days = day,
                    arrivalDay = arrivalDay,
                    shortfall = shortfall,
                    reason = "全程需 $day 日，限期 ${request.deadlineDays} 日，" +
                        "逾期 $shortfall 日抵达（第 $arrivalDay 日）",
                    supply = supply,
                )
            }
            return MarchScheduleOutcome.Scheduled(
                days = day,
                arrivalDay = arrivalDay,
                supply = supply,
            )
        }

        /** 数据闸门：返回中文理由即 InsufficientData；null = 字段齐备可进逐日推演。 */
        private fun validate(request: MarchScheduleRequest): String? {
            if (request.armyId.isBlank()) {
                return "部队标识空白，行军日程记录无法归属"
            }
            if (request.strength <= MIN_STRENGTH) {
                return "兵力为 ${request.strength}（≤ 0），行军数据异常"
            }
            if (request.baseDailyKm <= MIN_DAILY_KM) {
                return "基础日行程为 ${request.baseDailyKm}（≤ 0），行军数据异常"
            }
            if (request.startDay < MIN_START_DAY) {
                return "出发日为 ${request.startDay}（< 0），日历数据非法"
            }
            if (request.deadlineDays < MIN_DEADLINE_DAYS) {
                return "限期为 ${request.deadlineDays}（≤ 0），限期数据异常"
            }
            if (request.routeDistanceKm <= 0.0) {
                return "目标里程为 ${request.routeDistanceKm}（≤ 0），路线数据异常"
            }
            if (request.initialRations < 0.0) {
                return "初始粮草为 ${request.initialRations}（< 0），粮草数据异常"
            }

            val seenIds = mutableSetOf<String>()
            for (point in request.supplyPoints) {
                val pointId = point.pointId.trim()
                if (pointId.isEmpty()) return "存在补给点标识空白的记录，补给无法归属"
                if (!seenIds.add(pointId)) return "补给点标识「$pointId」重复登记，补给数据异常"
                if (point.atKm < 0.0) {
                    return "补给点「${point.pointName}」里程为 ${point.atKm}（< 0），位置数据异常"
                }
                if (point.capacity < 0.0) {
                    return "补给点「${point.pointName}」容量为 ${point.capacity}（< 0），补给数据异常"
                }
                if (point.requisitionPerSoldier < 0.0) {
                    return "补给点「${point.pointName}」征发上限为 ${point.requisitionPerSoldier}（< 0），补给数据异常"
                }
            }
            return null
        }

        /** 有效日行：基础日行 × 地形系数 × 天候系数；系数均 > 0，结果夹回正值。 */
        private fun effectiveSpeed(request: MarchScheduleRequest): Double =
            request.baseDailyKm * request.terrain.speedFactor * request.weather.speedFactor

        /** 日粮耗：兵力 × 单兵日粮额 × 天候粮耗倍数；雨天增耗在此收口。 */
        private fun dailyRation(request: MarchScheduleRequest): Double =
            request.strength * RATION_PER_SOLDIER_DAY * request.weather.rationMultiplier

        /** 补给点排序：里程升序 → 标识升序；末级标识兜底确定性，禁抽签。 */
        private fun sortedPoints(points: List<SupplyPoint>): List<SupplyPoint> =
            points.sortedWith(compareBy({ it.atKm }, { it.pointId }))

        /**
         * 断粮后第 [daysAfterStarve] 日的战力折减估算（供上层风险展示，不参与日程收口）：
         * 每日按 [STARVE_STRENGTH_DECAY_PER_DAY] 复利折减，下限夹回 0。
         */
        fun projectedStrength(initialStrength: Double, daysAfterStarve: Int): Double {
            if (daysAfterStarve <= 0) return initialStrength
            val ratio = (1.0 - STARVE_STRENGTH_DECAY_PER_DAY).pow(daysAfterStarve.toDouble())
            return (initialStrength * ratio).coerceAtLeast(0.0)
        }
    }
}

/**
 * 行军日程纯函数顾问（归功能侧）：规则收口在 [MarchScheduleContract.Contract]，
 * 本对象只做门面转发。写法口径同 [CoalitionMarchAdvisor]：全限定嵌套类型，不裸写、不 typealias 绕行。
 */
object MarchScheduleAdvisor : MarchScheduleContract {

    /** 日程推演门面：委托 [MarchScheduleContract.Contract.schedule]，纯函数无附加状态。 */
    fun schedule(
        request: MarchScheduleContract.MarchScheduleRequest,
    ): MarchScheduleContract.MarchScheduleOutcome =
        MarchScheduleContract.Contract.schedule(request)

    /** 断粮后战力估算门面：委托 [MarchScheduleContract.Contract.projectedStrength]。 */
    fun projectedStrength(initialStrength: Double, daysAfterStarve: Int): Double =
        MarchScheduleContract.Contract.projectedStrength(initialStrength, daysAfterStarve)
}
