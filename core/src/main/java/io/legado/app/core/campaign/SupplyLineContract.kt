package io.legado.app.core.campaign

/**
 * 战役沙盘 · 补给线 / 断粮判定内核（W11，功能侧冻结项，纯规则收口在 core）。
 *
 * 边界口径同 [DefendHoldContract]：本契约只声明不可变补给快照 [SupplySnapshot]、封闭补给结论
 * [SupplyOutcome] 与判定纯函数 [SupplyLineContract.Contract]；事件日志、断粮回合累计、撤退意图
 * 切换归上层与决策链，core 零 `android.*` / `io.legado.app.ui.*` import（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔规格依据〕切片口径：「补给 ≤ 0 持续 3 回合 → RETREAT（朝最近补给点）」
 * （`docs/落文-原文/落文-原文-06-四渡赤水引擎.md:175`）；「补给断绝 > 3 回合 → 疲劳加速」
 * （同件 :91 / :156）；断粮属硬性生存条件，优先级高于战术意图（同件 :163）；长平之战「切断粮道、
 * 包围圈合拢」（同件 :119），秦奇兵绝后后赵括被围歼、余部士气 broken（`docs/落文-设计规格.md:577`）。
 * 切片只给 3 回合决策窗口与断粮后果方向，未给逐日衰减 / 折损数值；下列速率档为按上述口径推演，
 * 逐条写在 [Contract] 常量 KDoc 里，供 B 段对照战例复核。
 *
 * 〔边界口径·冻结〕快照缺字段、字段为负、地形系数越界 → [SupplyOutcome.InsufficientData]；
 * 补给线被切 → [SupplyOutcome.Cut]；不抛异常、不猜最近数值、不用默认「充足」兜底。断粮后果必须是
 * 可推演数据（剩余天数、每日士气衰减量、每日兵力折损比例、投降倾向度），不允许只给布尔结论。
 */
interface SupplyLineContract {

    /**
     * 补给快照：不可变纯数据；判定函数只持引用读取，不就地改任何字段。
     *
     * @param armyId 军队标识；空白串不进判定，落 InsufficientData
     * @param armyName 军队可读名（仅用于结论描述回源，不参与裁决）
     * @param routeLength 补给线折线长度（里 / 公里计）；null = 折线长度缺失；必须 ≥ 0
     * @param dailyCapacity 后方日运力（补给单位 / 日，地形折减前）；null = 运力数据缺失；必须 ≥ 0
     * @param currentStock 当前存量（补给单位）；null = 存量缺失；必须 ≥ 0
     * @param dailyConsumption 日均消耗（补给单位 / 日）；null = 消耗数据缺失；必须 ≥ 0
     * @param terrainFactor 途经地形系数（与运力相乘的单因子，基准 1.00 = 平坦官道）；null = 缺失；
     *        合法区间 (0.0, 1.0]，与 [WeatherRoadwaySpeedContract] 路况系数口径一致
     * @param cutOff 补给线是否已被切断（粮道断绝硬标志）；true 时结论优先落 [SupplyOutcome.Cut]
     */
    data class SupplySnapshot(
        val armyId: String,
        val armyName: String,
        val routeLength: Double?,
        val dailyCapacity: Double?,
        val currentStock: Double?,
        val dailyConsumption: Double?,
        val terrainFactor: Double?,
        val cutOff: Boolean,
    )

    /** 补给封闭结论：充足 / 临界 / 断粮 / 断线 / 数据不足，五态互斥，禁 null 兜底。 */
    sealed interface SupplyOutcome {

        /**
         * 补给充足：日运力覆盖日消耗，或存量可支撑天数高于临界门槛。
         *
         * @param armyId 军队标识（回源核对用）
         * @param remainingDays 存量可支撑日数；null = 日运力自给、不消耗存量（不计算耗尽日）
         * @param dailySurplus 当日结余（补给单位 / 日），≥ 0
         * @param reason 判定理由（中文短句，可直接展示）
         */
        data class Sufficient(
            val armyId: String,
            val remainingDays: Double?,
            val dailySurplus: Double,
            val reason: String,
        ) : SupplyOutcome

        /**
         * 补给临界：存量按当前日亏空可支撑天数落在临界门槛内，尚未断粮但已贴近撤退决策窗口。
         *
         * @param armyId 军队标识
         * @param remainingDays 存量可支撑日数（= 当前存量 / 日亏空），≥ 0
         * @param dailyDeficit 当日亏空（补给单位 / 日），> 0
         * @param reason 判定理由（中文短句，可直接展示）
         */
        data class Tight(
            val armyId: String,
            val remainingDays: Double,
            val dailyDeficit: Double,
            val reason: String,
        ) : SupplyOutcome

        /**
         * 断粮：存量已触底（≤ 存量下限）。后果为可推演数据，不是布尔值。
         *
         * @param armyId 军队标识
         * @param remainingDays 断粮当日剩余天数（触底口径为 0.0）
         * @param moraleDecayPerDay 每日士气衰减量（0~1 档折算）；上层按回合累加减档
         * @param strengthLossRatioPerDay 每日兵力折损比例（占当前可战规模，0~1）
         * @param surrenderTendency 投降倾向度（0~1）；断粮当日取基值，每日递增率见
         *        [Contract.SURRENDER_TENDENCY_PER_DAY]，由上层按断粮天数累加
         * @param reason 判定理由（中文短句，可直接展示）
         */
        data class Starving(
            val armyId: String,
            val remainingDays: Double,
            val moraleDecayPerDay: Double,
            val strengthLossRatioPerDay: Double,
            val surrenderTendency: Double,
            val reason: String,
        ) : SupplyOutcome

        /**
         * 补给线被切断：粮道硬断绝，后方运力中断；优先级高于存量丰歉判断。
         *
         * @param armyId 军队标识
         * @param routeLength 被切断折线长度（快照原值，回源核对用）
         * @param reason 断线理由（中文短句，可直接展示）
         */
        data class Cut(
            val armyId: String,
            val routeLength: Double,
            val reason: String,
        ) : SupplyOutcome

        /**
         * 数据不足：快照缺字段 / 字段为负 / 地形系数越界；上层必须走待补数据 / 重判分支，
         * 不得把本态解释为「补给充足」。
         */
        data class InsufficientData(val reason: String) : SupplyOutcome
    }

    /** 判定规则口径（纯函数，阈值常量单一来源，供单测逐例核对）。 */
    object Contract {

        /**
         * 临界剩余天数门槛（日）：可支撑天数 ≤ 本值即落 [SupplyOutcome.Tight]。
         *
         * 依据：切片「补给 ≤ 0 持续 3 回合 → RETREAT」「补给断绝 > 3 回合 → 疲劳加速」
         * （落文-原文-06:175 / :91），3 回合是撤退决策窗口；窗口内即按临界预警记账。
         */
        const val TIGHT_DAYS_THRESHOLD: Int = 3

        /**
         * 存量下限（补给单位）：当前存量 ≤ 本值即断粮。
         *
         * 依据：切片以「补给 ≤ 0」为断粮起点（落文-原文-06:175），下限取 0；规格未给安全储备
         * 折减，本内核不另设储备比例，避免与上层储备政策重复扣减。
         */
        const val MIN_SURVIVABLE_STOCK: Double = 0.0

        /** 地形系数合法下界（开区间）：≤ 0 意味着路不通 / 补给不可达，应走断线口径而非补正。 */
        const val TERRAIN_FACTOR_MIN: Double = 0.0

        /** 地形系数合法上界（闭区间）：> 1.0 等于运力加成，不在本内核口径内，判越界。 */
        const val TERRAIN_FACTOR_MAX: Double = 1.0

        /**
         * 断粮每日士气衰减量（0~1 档折算）。
         *
         * 推演依据：切片「败方后撤 1 格 + 士气下降」「疲劳 > 4 → 士气降一级」（落文-原文-06:86 /
         * :89），未给断粮分项速率；按断粮比战败更持续的饥疲档推演 0.15 / 日，B 段对照战例复核。
         */
        const val MORALE_DECAY_PER_DAY: Double = 0.15

        /**
         * 断粮每日兵力折损比例（占当前可战规模，0~1）。
         *
         * 推演依据：断粮减员属饥疲非战斗减员，低于接战损耗；按 0.04 / 日 推演，规格未给数值，
         * B 段结合规模单位口径复核。
         */
        const val STRENGTH_LOSS_RATIO_PER_DAY: Double = 0.04

        /** 投降倾向基值（0~1）：断粮当日落位的倾向度。 */
        const val SURRENDER_TENDENCY_BASE: Double = 0.25

        /**
         * 投降倾向每日递增率（0~1）：断粮每多持续一日，倾向度在基值上累加本速率，封顶 1.0；
         * 本内核不持有断粮天数，累加由上层按回合接续。
         */
        const val SURRENDER_TENDENCY_PER_DAY: Double = 0.10

        /** 倾向度下界（钳制用，集中常量不散落）。 */
        const val TENDENCY_MIN: Double = 0.0

        /** 倾向度上界（钳制用，集中常量不散落）。 */
        const val TENDENCY_MAX: Double = 1.0

        /**
         * 纯函数判定：补给快照 → 封闭结论。
         *
         * 校验顺序：缺字段闸门 → 负值 / 越界闸门 → 断线硬标志 → 日消耗为零 → 日运力是否覆盖日消耗 →
         * 存量触底 → 临界门槛 → 充足。任一前置边界命中即返回对应封闭态，不继续改下游字段。
         * 本函数纯：不读时钟、不读平台状态、不抛运行时异常。
         */
        fun evaluate(snapshot: SupplySnapshot): SupplyOutcome {
            val routeLength = snapshot.routeLength
                ?: return SupplyOutcome.InsufficientData("缺补给线折线长度，无法判定补给线状态")
            val dailyCapacity = snapshot.dailyCapacity
                ?: return SupplyOutcome.InsufficientData("缺后方日运力，无法判定补给线状态")
            val currentStock = snapshot.currentStock
                ?: return SupplyOutcome.InsufficientData("缺当前存量，无法判定补给线状态")
            val dailyConsumption = snapshot.dailyConsumption
                ?: return SupplyOutcome.InsufficientData("缺日均消耗，无法判定补给线状态")
            val terrainFactor = snapshot.terrainFactor
                ?: return SupplyOutcome.InsufficientData("缺途经地形系数，无法判定补给线状态")

            if (snapshot.armyId.isBlank()) {
                return SupplyOutcome.InsufficientData("军队标识为空，补给记录无法归属")
            }
            if (routeLength < 0.0) {
                return SupplyOutcome.InsufficientData("补给线折线长度为负（$routeLength），数据异常")
            }
            if (dailyCapacity < 0.0) {
                return SupplyOutcome.InsufficientData("日运力为负（$dailyCapacity），数据异常")
            }
            if (currentStock < 0.0) {
                return SupplyOutcome.InsufficientData("当前存量为负（$currentStock），数据异常")
            }
            if (dailyConsumption < 0.0) {
                return SupplyOutcome.InsufficientData("日均消耗为负（$dailyConsumption），数据异常")
            }
            if (terrainFactor <= TERRAIN_FACTOR_MIN || terrainFactor > TERRAIN_FACTOR_MAX) {
                return SupplyOutcome.InsufficientData(
                    "地形系数越出 (0,1]（$terrainFactor），数据异常",
                )
            }

            // 优先级①：粮道被切断。断线属硬生存条件，先于存量丰歉记账；
            // 此时存量多寡是断线前残留快照，不重复按临界 / 断粮口径折算。
            if (snapshot.cutOff) {
                return SupplyOutcome.Cut(
                    armyId = snapshot.armyId,
                    routeLength = routeLength,
                    reason = "补给线被切断：折线长 $routeLength，后方运力中断",
                )
            }

            val supplyPerDay = dailyCapacity * terrainFactor
            val deficitPerDay = dailyConsumption - supplyPerDay

            // 消耗为零：不耗存量，不计算耗尽日；结余按折减后日运力记。
            if (dailyConsumption <= 0.0) {
                return SupplyOutcome.Sufficient(
                    armyId = snapshot.armyId,
                    remainingDays = null,
                    dailySurplus = supplyPerDay,
                    reason = "当日无消耗，存量不被消耗",
                )
            }

            // 日运力覆盖日消耗：存量自给有余，不存在耗尽日。
            if (deficitPerDay <= 0.0) {
                return SupplyOutcome.Sufficient(
                    armyId = snapshot.armyId,
                    remainingDays = null,
                    dailySurplus = -deficitPerDay,
                    reason = "日运力覆盖日消耗，存量自给有余",
                )
            }

            val remainingDays = currentStock / deficitPerDay

            // 优先级②：存量触底，落断粮；后果字段按推演常量逐项给出，不留布尔空壳。
            if (currentStock <= MIN_SURVIVABLE_STOCK) {
                val tendency = SURRENDER_TENDENCY_BASE.coerceIn(TENDENCY_MIN, TENDENCY_MAX)
                return SupplyOutcome.Starving(
                    armyId = snapshot.armyId,
                    remainingDays = 0.0,
                    moraleDecayPerDay = MORALE_DECAY_PER_DAY,
                    strengthLossRatioPerDay = STRENGTH_LOSS_RATIO_PER_DAY,
                    surrenderTendency = tendency,
                    reason = "存量已触底，断粮：每日士气衰减 $MORALE_DECAY_PER_DAY、" +
                        "兵力折损 $STRENGTH_LOSS_RATIO_PER_DAY、投降倾向 $tendency",
                )
            }

            // 优先级③：可支撑天数落在临界窗口内。
            if (remainingDays <= TIGHT_DAYS_THRESHOLD) {
                return SupplyOutcome.Tight(
                    armyId = snapshot.armyId,
                    remainingDays = remainingDays,
                    dailyDeficit = deficitPerDay,
                    reason = "存量仅可支撑 $remainingDays 日，处于断粮临界窗口",
                )
            }

            return SupplyOutcome.Sufficient(
                armyId = snapshot.armyId,
                remainingDays = remainingDays,
                dailySurplus = 0.0,
                reason = "存量可支撑 $remainingDays 日，补给尚足",
            )
        }
    }
}

/**
 * 补给线判定纯函数顾问（归功能侧）：规则全部收口在 [SupplyLineContract.Contract]，
 * 本对象只做门面转发，供壳层按同一口径调用。
 *
 * 〔写法口径·勿回退〕同 [DefendHoldContract]：实现体内一律用全限定嵌套类型，
 * 不裸写嵌套类型、不用 typealias 绕行。
 */
object SupplyLineAdvisor : SupplyLineContract {

    /** 判定门面：委托 [SupplyLineContract.Contract.evaluate]，纯函数无附加状态。 */
    fun evaluate(snapshot: SupplyLineContract.SupplySnapshot): SupplyLineContract.SupplyOutcome =
        SupplyLineContract.Contract.evaluate(snapshot)
}
