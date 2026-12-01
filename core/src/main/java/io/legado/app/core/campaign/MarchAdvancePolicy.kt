package io.legado.app.core.campaign

/**
 * 战役沙盘 · 按日推进行军距离修正政策（功能侧纯规则，视觉接缝）。
 *
 * 边界口径同 [io.legado.app.core.campaign.WeatherRoadwaySpeedContract]：本政策只把
 * [WeatherRoadwaySpeedContract.SpeedOutcome] 的速度系数折算成当日可行军里程；疲劳累积、
 * 回合调度、箭头推进动画归上层与视觉侧，core 零 `android.*` / `io.legado.app.ui.*` import。
 *
 * 〔只读消费既有契约〕目的地实体只读 [MapFocusContract.FocusEntity] 的公开字段；可见图层
 * 只读 [MapLayerContract.LayerState] 派生的路线层开关口径。两份既有契约文件本单不改一字。
 *
 * 〔修正口径·冻结〕`当日里程 = 基础日行里程 × 速度系数`；基础里程为负、缺目的地、速度结果
 * 未定 → [MarchAdvance.Unspecified]；不可通行 → [MarchAdvance.Blocked]。路线层被关只是
 * 渲染闸门（见 [MapLayerContract] 关闭语义），不构成行军阻断，政策只记录开关状态不据此封路。
 */
interface MarchAdvancePolicy {

    /**
     * 按日推进输入快照：不可变。
     *
     * @param baseDailyKm 无修正条件下的基础日行里程（公里）；必须 ≥ 0
     * @param destination 当日推进目标实体；null = 缺目的地数据，走 Unspecified
     * @param visibleLayers 当前可见图层快照；只读其中路线层是否渲染，不改图层状态
     */
    data class MarchContext(
        val baseDailyKm: Double,
        val destination: MapFocusContract.FocusEntity?,
        val visibleLayers: MapLayerContract.LayerState,
    )

    /** 当日推进修正封闭结果：已修正 / 阻断 / 数据未定三态，禁 null 兜底。 */
    sealed interface MarchAdvance {

        /**
         * 已修正：[adjustedKm] 为基础里程乘速度系数后的当日可行军里程。
         *
         * @param baseDailyKm 输入的基础日行里程（回源核对用）
         * @param coefficient 查表得到的综合速度系数
         * @param adjustedKm 修正后当日可行军里程（公里）
         * @param routeLayerVisible 路线层当前是否渲染可见；仅作视觉对账，不参与里程计算
         */
        data class Corrected(
            val baseDailyKm: Double,
            val coefficient: Double,
            val adjustedKm: Double,
            val routeLayerVisible: Boolean,
        ) : MarchAdvance

        /**
         * 阻断：天候 + 路况不可通行，当日不推进；[reason] 记录封死理由。
         *
         * @param weather 命中的天候条目
         * @param roadway 命中的路况条目
         * @param reason 不可通行理由（来自速度查表结果）
         */
        data class Blocked(
            val weather: WeatherRoadwaySpeedContract.WeatherKind,
            val roadway: WeatherRoadwaySpeedContract.RoadwayKind,
            val reason: String,
        ) : MarchAdvance

        /** 数据未定：缺目的地 / 基础里程异常 / 速度结果未定；上层必须走待补数据或绕路分支。 */
        data class Unspecified(val reason: String) : MarchAdvance
    }

    /** 政策规则口径（纯函数，常量单一来源，供单测逐例核对）。 */
    object Policy {

        /**
         * 由上下文 + 速度查表结果折算当日推进里程。
         *
         * 校验顺序：基础里程合法性 → 目的地是否齐备 → 速度结果三态分发；任一前置边界命中即
         * 返回对应封闭态，不静默按 1.0 系数兜底。
         */
        fun advance(
            context: MarchContext,
            outcome: WeatherRoadwaySpeedContract.SpeedOutcome,
        ): MarchAdvance {
            if (context.baseDailyKm < 0.0) {
                return MarchAdvance.Unspecified("基础日行里程为负（${context.baseDailyKm}），数据异常")
            }
            if (context.destination == null) {
                return MarchAdvance.Unspecified("缺目的地实体，无法按日推进")
            }
            return when (outcome) {
                is WeatherRoadwaySpeedContract.SpeedOutcome.Undetermined ->
                    MarchAdvance.Unspecified(outcome.reason)

                is WeatherRoadwaySpeedContract.SpeedOutcome.Impassable ->
                    MarchAdvance.Blocked(
                        weather = outcome.weather,
                        roadway = outcome.roadway,
                        reason = outcome.reason,
                    )

                is WeatherRoadwaySpeedContract.SpeedOutcome.Passable -> {
                    val adjustedKm = context.baseDailyKm * outcome.coefficient
                    MarchAdvance.Corrected(
                        baseDailyKm = context.baseDailyKm,
                        coefficient = outcome.coefficient,
                        adjustedKm = adjustedKm,
                        routeLayerVisible = MapLayerContract.CampaignLayer.ROUTE in
                            context.visibleLayers.visible,
                    )
                }
            }
        }
    }
}

/**
 * 按日推进政策执行器（归功能侧）：规则收口在 [MarchAdvancePolicy.Policy]，本对象只做门面转发。
 *
 * 〔写法口径·勿回退〕同 [io.legado.app.core.campaign.MapLayerReducer]：实现体内一律用
 * 全限定名 [MarchAdvancePolicy.MarchContext] / [MarchAdvancePolicy.MarchAdvance.X]，
 * 不裸写嵌套类型、不用 typealias 绕行。
 */
object MarchAdvancePlanner : MarchAdvancePolicy {

    /** 推进门面：委托 [MarchAdvancePolicy.Policy.advance]，纯函数无附加状态。 */
    fun advance(
        context: MarchAdvancePolicy.MarchContext,
        outcome: WeatherRoadwaySpeedContract.SpeedOutcome,
    ): MarchAdvancePolicy.MarchAdvance =
        MarchAdvancePolicy.Policy.advance(context, outcome)
}
