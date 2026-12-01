package io.legado.app.core.campaign

/**
 * 战役沙盘 · 行军路线多段可行进性与宿营决策内核（本单纯规则，功能侧冻结项）。
 *
 * 边界口径同 [SupplyLineContract]：本契约只声明不可变行军请求快照 [MarchRequest]、
 * 路段 [RouteSegment]、宿营点 [CampSite] 与封闭决策结论 [MarchOutcome]；行军动画、
 * 箭头推进、路线层渲染、回合调度归上层与视觉侧，core 零 `android.*` /
 * `io.legado.app.ui.*` import（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔规格依据〕落文切片口径：「行军速度 = 基础速度 × 路况系数 × 疲劳惩罚」
 * （`docs/落文-原文/落文-原文-06-四渡赤水引擎.md:80`）；「疲劳 = 当天行军距离 /
 * 日行上限 + 已有疲劳」（同件 :88）；「补给 ≤ 0 持续 3 回合 → RETREAT（朝最近补给点）」
 * （同件 :175）；「补给断绝 > 3 回合 → 疲劳加速」（同件 :91）。切片未给逐日扎营规则、
 * 宿营点等级权重与路段折算明细；下列折算口径与档位按上述口径推演，逐条写在 [Contract]
 * 常量 KDoc 里，供 B 段对照战例复核。
 *
 * 〔只读复用既有契约·冻结〕路段可通行性只消费既有 W01 查表结果
 * [WeatherRoadwaySpeedContract.SpeedOutcome]（Passable / Impassable / Undetermined），
 * 本内核不重复建天候路况系数表；粮草天数口径对齐 W11 [SupplyLineContract] 的剩余天数，
 * 不在此另立存量 / 消耗第二套账本。既有契约文件本单不改一字。
 *
 * 〔决策优先级·写死〕数据闸门 → 断粮硬生存条件 → 路段不可通行 → 全程粮草可行性 →
 * 当日日行上限模拟；先命中先返回，不随机抽签、不按路段顺序投票。断粮属硬生存条件，
 * 先于路况丰歉记账（同 W11 断线口径）。
 *
 * 〔边界口径·冻结〕空路线、日行上限 0、粮草为负、路段长度为负、速度结果未定、
 * 系数越界 → [MarchOutcome.InsufficientData]；断粮 / 路况不可通 / 无宿营点 →
 * [MarchOutcome.Blocked]；不抛异常、不猜最近宿营点、不用默认「顺利行军」兜底。
 */
interface MarchRouteContract {

    /**
     * 宿营点等级：驿站 / 城池为可靠据点，野地为无固定据点的就地扎营兜底档。
     *
     * @param rank 据点优先级名次（越小越优先被选为宿营地）；等级表集中在
     *        [Contract.pickCamp]，枚举条目本身不散落排序魔法数。
     */
    enum class CampKind(val rank: Int) {
        /** 驿站：官道旁补给歇脚点，休整条件最好，优先级 0。 */
        STATION(0),

        /** 城池：可入城宿营，粮草与修整条件次之，优先级 1。 */
        CITY(1),

        /** 野地：无固定据点就地扎营，条件最差，仅作兜底，优先级 2。 */
        OPEN_FIELD(2),
    }

    /**
     * 单段路线：不可变纯数据；决策函数只持引用读取，不就地改字段。
     *
     * @param segmentId 路段标识；空白串不进判定，落 InsufficientData
     * @param segmentName 路段可读名（仅用于结论描述回源，不参与裁决）
     * @param lengthKm 路段里程（公里计）；必须 ≥ 0，0 长度为显式空段分支，不按异常处理
     * @param outcome 该路段天候 + 路况查表结果；直接复用 W01 [WeatherRoadwaySpeedContract.SpeedOutcome]，
     *        本内核不二次查表
     */
    data class RouteSegment(
        val segmentId: String,
        val segmentName: String,
        val lengthKm: Double,
        val outcome: WeatherRoadwaySpeedContract.SpeedOutcome,
    )

    /**
     * 宿营候选点：不可变纯数据。
     *
     * @param siteId 宿营点标识；空白串不进判定，落 InsufficientData
     * @param siteName 宿营点可读名（可直接展示）
     * @param kind 宿营等级（驿站 / 城池 / 野地）
     * @param afterSegmentId 该据点落在哪条路段之后；null = 出发地营，宿营边界匹配不到时兜底取用
     */
    data class CampSite(
        val siteId: String,
        val siteName: String,
        val kind: CampKind,
        val afterSegmentId: String?,
    )

    /**
     * 行军请求快照：不可变。
     *
     * @param armyId 军队标识；空白串不进判定，落 InsufficientData
     * @param baseDailyKm 基础日行上限（公里 / 日，未乘路段系数）；必须 > 0，0 为显式边界分支
     * @param provisionsDays 粮草可支撑天数；必须 ≥ 0，负值落 InsufficientData，0 落断粮折返
     * @param segments 行进路段表（按行军顺序排列）；空表落 InsufficientData
     * @param camps 宿营候选表；当日行上限耗尽需中途宿营时在其中取点，空表且需宿营落 Blocked
     */
    data class MarchRequest(
        val armyId: String,
        val baseDailyKm: Double,
        val provisionsDays: Double,
        val segments: List<RouteSegment>,
        val camps: List<CampSite>,
    )

    /** 阻断原因封闭枚举：断粮折返 / 路况不可通 / 无宿营点；与 [MarchOutcome.Blocked] 配对，禁布尔空壳。 */
    enum class BlockReason {
        /** 断粮：粮草见底或不足以走完全程，需朝最近补给点折返补给。 */
        STARVING,

        /** 路况不可通：该天候 + 路况组合被 W01 查表封死，当日不推进。 */
        ROADWAY_IMPASSABLE,

        /** 无宿营点：日行上限耗尽需就地宿营，但候选表为空，上层必须补据点或改迂回路线。 */
        NO_CAMP_SITE,
    }

    /** 行军决策封闭结论：推进 / 宿营 / 阻断 / 数据不足，四态互斥，禁 null 兜底。 */
    sealed interface MarchOutcome {

        /**
         * 推进：本回合沿给定路段走完全程（或走到日行上限内的最后一段）；[remainingDays] 为扣减
         * 预计行军日数后的余粮天数。
         *
         * @param segments 本回合实际走完的路段（按行军顺序）
         * @param arrival 到达点宿营 / 终点据点；无登记据点时为 null，不补默认站名
         * @param remainingDays 余粮天数（= 粮草可支撑天数 - 预计行军日数），≥ 0
         * @param reason 判定理由（中文短句，可直接展示）
         */
        data class Marched(
            val segments: List<RouteSegment>,
            val arrival: CampSite?,
            val remainingDays: Double,
            val reason: String,
        ) : MarchOutcome

        /**
         * 宿营：当日日行上限耗尽，在 [atNode] 就地宿营，下一回合接续行军。
         *
         * @param atNode 宿营据点（驿站 / 城池 / 野地兜底档）
         * @param reason 宿营理由（中文短句，可直接展示）
         */
        data class Encamped(
            val atNode: CampSite,
            val reason: String,
        ) : MarchOutcome

        /**
         * 阻断：断粮 / 路况不可通 / 无宿营点；[reasonCode] 封闭归类，[atSegment] 为命中路段
         * （断粮 / 无宿营点时可为 null），[reason] 记录中文理由。
         *
         * @param reasonCode 阻断原因枚举
         * @param atSegment 命中阻断的路段；无具体路段时为 null
         * @param reason 阻断理由（中文短句，可直接展示）
         */
        data class Blocked(
            val reasonCode: BlockReason,
            val atSegment: RouteSegment?,
            val reason: String,
        ) : MarchOutcome

        /**
         * 数据不足：快照缺字段 / 字段越界 / 速度结果未定；上层必须走待补数据 / 重判分支，
         * 不得把本态解释为「顺利行军」或「就地宿营」。
         */
        data class InsufficientData(val reason: String) : MarchOutcome
    }

    /** 决策规则口径（纯函数，阈值常量单一来源，供单测逐例核对）。 */
    object Contract {

        /**
         * 断粮余粮下限（日）：可支撑天数 ≤ 本值即落断粮折返。
         *
         * 依据：切片以「补给 ≤ 0」为断粮起点（落文-原文-06:175），下限取 0.0；与 W11
         * [SupplyLineContract.Contract.MIN_SURVIVABLE_STOCK] 同口径，本内核不另设安全储备折减。
         */
        const val STARVING_DAYS_FLOOR: Double = 0.0

        /** 速度系数合法下界（开区间）：≤ 0 意味着路段不通，应走阻断 / 数据异常口径而非补正。 */
        const val COEFFICIENT_MIN: Double = 0.0

        /** 速度系数合法上界（闭区间）：> 1.0 等于速度加成，不在本内核口径内，判越界。 */
        const val COEFFICIENT_MAX: Double = 1.0

        /**
         * 纯函数决策：行军请求快照 → 封闭结论。
         *
         * 校验顺序：数据闸门（标识 / 空表 / 日行上限 / 粮草 / 路段字段 / 系数）→ 断粮硬条件 →
         * 路段不可通行扫描 → 全程粮草可行性 → 当日日行上限模拟；任一前置边界命中即返回对应封闭态，
         * 不继续改下游字段。本函数纯：不读时钟、不读平台状态、不抛运行时异常。
         */
        fun decide(request: MarchRequest): MarchOutcome {
            val dataIssue = validate(request)
            if (dataIssue != null) return MarchOutcome.InsufficientData(dataIssue)

            // 优先级①：断粮硬生存条件。粮草见底先于路况丰歉与日行上限记账；
            // 此时路线多寡是断粮前残留快照，不重复按可行口径折算。
            if (request.provisionsDays <= STARVING_DAYS_FLOOR) {
                return MarchOutcome.Blocked(
                    reasonCode = BlockReason.STARVING,
                    atSegment = null,
                    reason = "粮草已见底（余粮 ${request.provisionsDays} 日），需折返补给",
                )
            }

            val passable = mutableListOf<RouteSegment>()
            for (segment in request.segments) {
                when (segment.outcome) {
                    is WeatherRoadwaySpeedContract.SpeedOutcome.Impassable ->
                        return MarchOutcome.Blocked(
                            reasonCode = BlockReason.ROADWAY_IMPASSABLE,
                            atSegment = segment,
                            reason = "路段「${segment.segmentName}」不可通行：${segment.outcome.reason}",
                        )

                    is WeatherRoadwaySpeedContract.SpeedOutcome.Undetermined ->
                        return MarchOutcome.InsufficientData(
                            "路段「${segment.segmentName}」速度结果未定：${segment.outcome.reason}",
                        )

                    is WeatherRoadwaySpeedContract.SpeedOutcome.Passable ->
                        passable.add(segment)
                }
            }

            // 全程粮草可行性：预计行军日数 = Σ 路段折算里程 / 基础日行上限；超出余粮即断粮折返。
            val projectedDays = passable.sumOf { segment ->
                val coefficient = passableCoefficient(segment)
                segment.lengthKm / (request.baseDailyKm * coefficient)
            }
            if (projectedDays > request.provisionsDays) {
                return MarchOutcome.Blocked(
                    reasonCode = BlockReason.STARVING,
                    atSegment = null,
                    reason = "全程预计行军 $projectedDays 日，超出余粮 ${request.provisionsDays} 日，需折返补给",
                )
            }

            // 当日日行上限模拟：折算里程 = 路段里程 / 系数（速度越低，吃掉的当日预算越多）。
            var remainingToday = request.baseDailyKm
            val traveled = mutableListOf<RouteSegment>()
            for (segment in passable) {
                val coefficient = passableCoefficient(segment)
                val cost = segment.lengthKm / coefficient
                if (cost <= remainingToday) {
                    traveled.add(segment)
                    remainingToday -= cost
                } else {
                    // 当日走不完本段：在已走完段的边界取宿营点；边界匹配不到再兜底出发地营 / 表内首点。
                    val boundaryId = traveled.lastOrNull()?.segmentId
                    val camp = pickCamp(request.camps, boundaryId)
                        ?: return MarchOutcome.Blocked(
                            reasonCode = BlockReason.NO_CAMP_SITE,
                            atSegment = segment,
                            reason = "日行上限耗尽需就地宿营，但宿营候选表为空",
                        )
                    return MarchOutcome.Encamped(
                        atNode = camp,
                        reason = "当日日行上限耗尽，于 ${camp.siteName}（${camp.kind.name}）宿营",
                    )
                }
            }

            val arrival = request.camps.lastOrNull {
                it.afterSegmentId == passable.lastOrNull()?.segmentId
            } ?: request.camps.lastOrNull()
            return MarchOutcome.Marched(
                segments = traveled.toList(),
                arrival = arrival,
                remainingDays = request.provisionsDays - projectedDays,
                reason = "本回合沿路线走完 ${traveled.size} 段，余粮 ${"%.2f".format(request.provisionsDays - projectedDays)} 日",
            )
        }

        /**
         * 快照合法性闸门：返回中文理由字符串即数据不足；返回 null 表示字段齐备可进决策比对。
         * 校验只认快照原值，不补默认值、不猜缺失据点。
         */
        private fun validate(request: MarchRequest): String? {
            if (request.armyId.isBlank()) {
                return "军队标识为空，行军记录无法归属"
            }
            if (request.segments.isEmpty()) {
                return "行进路段表为空，无法判定行军路线"
            }
            if (request.baseDailyKm < 0.0) {
                return "基础日行上限为负（${request.baseDailyKm}），数据异常"
            }
            if (request.baseDailyKm == 0.0) {
                return "基础日行上限为 0，当日无法机动，数据异常"
            }
            if (request.provisionsDays < 0.0) {
                return "粮草可支撑天数为负（${request.provisionsDays}），数据异常"
            }

            val seenIds = mutableSetOf<String>()
            for (segment in request.segments) {
                val segmentId = segment.segmentId.trim()
                if (segmentId.isEmpty()) {
                    return "路段标识为空，路线记录无法归属"
                }
                if (!seenIds.add(segmentId)) {
                    return "路段标识「$segmentId」重复登记，路线数据异常"
                }
                if (segment.lengthKm < 0.0) {
                    return "路段「${segment.segmentName}」里程为负（${segment.lengthKm}），数据异常"
                }
                if (segment.outcome is WeatherRoadwaySpeedContract.SpeedOutcome.Passable) {
                    val coefficient = segment.outcome.coefficient
                    if (coefficient <= COEFFICIENT_MIN || coefficient > COEFFICIENT_MAX) {
                        return "路段「${segment.segmentName}」速度系数越出 (0,1]（$coefficient），数据异常"
                    }
                }
            }

            for (camp in request.camps) {
                if (camp.siteId.isBlank()) {
                    return "宿营点标识为空，据点记录无法归属"
                }
            }
            return null
        }

        /** 取可通行路段的速度系数；仅在 [SpeedOutcome.Passable] 分支内调用，调用前已分类。 */
        private fun passableCoefficient(segment: RouteSegment): Double =
            (segment.outcome as WeatherRoadwaySpeedContract.SpeedOutcome.Passable).coefficient

        /**
         * 宿营点选取：优先边界同路段据点，其次出发地营（afterSegmentId = null），最后按等级名次取表内首点；
         * 同边界内驿站先于城池、城池先于野地。候选表为空返回 null，交调用方落 NO_CAMP_SITE 阻断。
         */
        private fun pickCamp(camps: List<CampSite>, boundaryId: String?): CampSite? {
            val atBoundary = camps.filter { it.afterSegmentId == boundaryId }
            if (atBoundary.isNotEmpty()) {
                return atBoundary.minByOrNull { it.kind.rank }
            }
            val origin = camps.filter { it.afterSegmentId == null }
            if (origin.isNotEmpty()) {
                return origin.minByOrNull { it.kind.rank }
            }
            return camps.minByOrNull { it.kind.rank }
        }
    }
}

/**
 * 行军路线决策纯函数顾问（归功能侧）：规则全部收口在 [MarchRouteContract.Contract]，
 * 本对象只做门面转发，供壳层按同一口径调用。
 *
 * 〔写法口径·勿回退〕同 [SupplyLineContract]：实现体内一律用全限定嵌套类型，
 * 不裸写嵌套类型、不用 typealias 绕行。
 */
object MarchRouteAdvisor : MarchRouteContract {

    /** 决策门面：委托 [MarchRouteContract.Contract.decide]，纯函数无附加状态。 */
    fun decide(request: MarchRouteContract.MarchRequest): MarchRouteContract.MarchOutcome =
        MarchRouteContract.Contract.decide(request)
}
