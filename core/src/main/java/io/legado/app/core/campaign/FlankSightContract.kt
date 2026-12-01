package io.legado.app.core.campaign

import io.legado.app.core.port.VisionOutcome

/**
 * 战役沙盘 · 侧翼包抄「能否通视敌方位置」判定契约（功能侧冻结项，纯规则收口在 core）。
 *
 * 边界口径同 [io.legado.app.core.campaign.WeatherRoadwaySpeedContract]：本契约只声明警戒态枚举
 * [EnemyAlertState]、判定快照 [FlankSightContext]、包抄决策封闭结果 [FlankSightOutcome] 与判定
 * 纯函数 [FlankSightContract.Contract]；包抄弧线动画、绕路寻径、兵力推演归上层与视觉侧，core 零
 * `android.*` / `io.legado.app.ui.*` import（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔规格依据〕落文切片口径：「包抄（目标点，侧翼）——不是直接走向目标，而是绕到侧面，避开敌方
 * 视野」（`docs/落文-原文/落文-原文-02-启动动画.md:1117`，同口径见
 * `docs/落文-原文/落文-原文-历史附件.md:275`）；故包抄成立的前置是：敌位在我军视线内、侧翼通路
 * 不被地形封死、敌方尚未警戒。三条任一不成立即落对应不可包抄分型，不静默按「可包抄」兜底。
 *
 * 〔只读消费既有契约〕观察点 / 敌方实体只读复用 [MapFocusContract.FocusEntity] 的公开字段
 * （id / name / lat / lng / tier）；通视结论只读 [VisionOutcome]，地形采样的不可纯部分由
 * [io.legado.app.core.port.VisionPort] 注入，策略层不直接接地形查询栈，便于 B 段换实现。
 *
 * 〔边界口径·冻结〕快照字段缺项（敌方实体 / 通路状态 / 警戒态为 null）、距离异常（负值）或端口
 * 返回 [VisionOutcome.Unknown] 时，一律返回 [FlankSightOutcome.InsufficientData]，不抛异常、
 * 不猜最近条目、不用默认值凑成可包抄态。
 */
interface FlankSightContract {

    /**
     * 敌方警戒态枚举：三档由低到高；只有 [ALERT] 与「闯入警戒半径」按已警戒处置。
     *
     * 为什么分三档而不是布尔：警惕（[WARY]）是尚未拉哨的心理状态，不构成包抄暴露；布尔口径会把
     * 警惕误判成已警戒，白白封死侧翼机会。
     */
    enum class EnemyAlertState {
        /** 未察觉：敌方对我军动向无感知，包抄突然性成立。 */
        UNAWARE,

        /** 警惕：敌方有所留意但哨位未展开；不按已警戒封死，供上层挂「留意」标识。 */
        WARY,

        /** 已警戒：哨位展开 / 发出示警，包抄失去突然性。 */
        ALERT,
    }

    /**
     * 侧翼判定快照：不可变纯数据；判定函数只持引用读取，不就地改任何字段。
     *
     * @param observer 侧翼我军分队位置实体
     * @param enemy 敌方位置实体；`null` = 缺敌方数据，走 InsufficientData
     * @param vision 端口返回的通视结论；Unknown 按数据不足降级，不猜可见 / 遮蔽
     * @param flankRouteBlocked 侧翼通路是否被地形阻断；`null` = 缺通路数据，走 InsufficientData
     * @param enemyAlert 敌方警戒快照；`null` = 缺警戒数据，走 InsufficientData
     * @param picketDistanceKm 我军分队到敌方警戒哨的距离（公里）；`null` = 距离未知，警戒半径
     *   规则不参与比对（不猜距离）；负值属数据异常
     */
    data class FlankSightContext(
        val observer: MapFocusContract.FocusEntity,
        val enemy: MapFocusContract.FocusEntity?,
        val vision: VisionOutcome,
        val flankRouteBlocked: Boolean?,
        val enemyAlert: EnemyAlertState?,
        val picketDistanceKm: Double?,
    )

    /** 包抄决策封闭结果：可包抄 / 不可包抄三态 / 数据不足，禁 `null` 兜底。 */
    sealed interface FlankSightOutcome {

        /**
         * 可包抄：敌位可见、侧翼通路可通行、敌方未警戒且未闯入警戒半径。
         *
         * @param observerId 侧翼分队标识（回源核对用）
         * @param enemyId 敌方位置实体标识（回源核对用）
         * @param reason 判定理由（中文短句，可直接展示）
         */
        data class CanFlank(
            val observerId: String,
            val enemyId: String,
            val reason: String,
        ) : FlankSightOutcome

        /** 不可包抄封闭父类：三条不可行路径互斥，按 [Contract] 固定优先级取首条命中。 */
        sealed interface NotFlankable : FlankSightOutcome {

            /**
             * 敌位不可见：通视结果为遮蔽，侧翼分队无法确认目标位置。
             *
             * @param reason 不可行理由（中文短句，可直接展示）
             */
            data class EnemyNotVisible(val reason: String) : NotFlankable

            /**
             * 侧翼被地形阻断：视线虽通，但侧翼通路被山脊 / 河流 / 筑垒等封死，绕不到侧后。
             *
             * @param reason 不可行理由（中文短句，可直接展示）
             */
            data class TerrainBlocked(val reason: String) : NotFlankable

            /**
             * 敌方已有警戒：敌方拉哨示警，或我军已进入敌方警戒半径，包抄失去突然性。
             *
             * @param reason 不可行理由（中文短句，可直接展示）
             * @param alertState 命中的警戒档；因「闯入半径」命中时快照可能仍是 [EnemyAlertState.UNAWARE]，
             *   故此处可为 `null` 由上层回源
             */
            data class EnemyAlerted(
                val reason: String,
                val alertState: EnemyAlertState?,
            ) : NotFlankable
        }

        /**
         * 数据不足：快照缺项、距离异常或端口通视结论未知；上层必须走待补数据 / 重判分支，
         * 不得把本态解释为「可包抄」。
         */
        data class InsufficientData(val reason: String) : FlankSightOutcome
    }

    /** 判定规则口径（纯函数，阈值常量单一来源，供单测逐例核对）。 */
    object Contract {

        /**
         * 警戒半径（公里）：我军分队与敌方警戒哨距离不超过该值，视同已暴露。
         *
         * 依据：步兵哨位目视观察与警号传递在 1–2 公里内最可靠，山地视距折减后取保守上沿
         * 1.5 公里。规格原文（启动动画 :1117）只要求包抄「避开敌方视野」，未给半径数值；
         * 本档为沙盘推演参数，集中此处定义，不在分支里散落魔法数，B 段回源复核。
         */
        const val ALERT_SENTRY_RADIUS_KM: Double = 1.5

        /**
         * 遮蔽高度差（米）：沿线山脊 / 高地高出两点视线基线该差值以上，才遮断单兵通视；
         * 小于该差的小起伏视为互见。
         *
         * 依据：单兵目视通视常识档；本常量供端口生产实现做视线剖面比对时对齐口径，契约层
         * 本身不做几何运算。规格未给具体高差，数值为推演档，B 段回源复核。
         */
        const val OCCLUSION_HEIGHT_DIFF_M: Double = 30.0

        /**
         * 由侧翼判定快照给出包抄决策。
         *
         * 校验顺序：快照字段齐备性 → 端口未知态降级 → 按固定优先级逐条比对不可行路径
         * （敌位不可见 → 通路地形阻断 → 敌方警戒）；任一前置边界命中即返回对应封闭态。
         * 本函数纯：不读时钟、不读平台状态、不抛运行时异常。
         */
        fun evaluate(context: FlankSightContext): FlankSightOutcome {
            if (context.enemy == null) {
                return FlankSightOutcome.InsufficientData("缺敌方位置实体，无法判定侧翼包抄")
            }
            if (context.flankRouteBlocked == null) {
                return FlankSightOutcome.InsufficientData("缺侧翼通路地形状态，无法判定是否被阻断")
            }
            if (context.enemyAlert == null) {
                return FlankSightOutcome.InsufficientData("缺敌方警戒快照，无法判定暴露风险")
            }
            if (context.picketDistanceKm != null && context.picketDistanceKm < 0.0) {
                return FlankSightOutcome.InsufficientData(
                    "我军到警戒哨距离为负（${context.picketDistanceKm}），数据异常",
                )
            }
            // 端口未知态：显式降级为数据不足，不猜可见、也不猜遮蔽。
            if (context.vision is VisionOutcome.Unknown) {
                return FlankSightOutcome.InsufficientData(context.vision.reason)
            }

            // 优先级①：敌位不可见。看不见目标即无从包抄。
            if (context.vision is VisionOutcome.Occluded) {
                return FlankSightOutcome.NotFlankable.EnemyNotVisible(
                    reason = "敌位被地形遮蔽，侧翼分队无法确认目标位置：${context.vision.reason}",
                )
            }

            // 优先级②：侧翼通路被地形阻断。视线通但绕不过去，同样不可行。
            if (context.flankRouteBlocked == true) {
                return FlankSightOutcome.NotFlankable.TerrainBlocked(
                    reason = "侧翼通路被地形阻断，无法绕至敌方侧后",
                )
            }

            // 优先级③：敌方已警戒。快照拉哨，或距离硬证据闯入警戒半径，均按暴露处置。
            val withinRadius = context.picketDistanceKm != null &&
                context.picketDistanceKm <= ALERT_SENTRY_RADIUS_KM
            if (context.enemyAlert == EnemyAlertState.ALERT || withinRadius) {
                val reason = if (withinRadius) {
                    "我军已进入敌方警戒半径 ${ALERT_SENTRY_RADIUS_KM} 公里内，包抄意图易暴露"
                } else {
                    "敌方已进入警戒状态，包抄失去突然性"
                }
                return FlankSightOutcome.NotFlankable.EnemyAlerted(
                    reason = reason,
                    alertState = context.enemyAlert,
                )
            }

            return FlankSightOutcome.CanFlank(
                observerId = context.observer.id,
                enemyId = context.enemy.id,
                reason = "敌位可见、侧翼通路可通行、敌方未警戒，可组织侧翼包抄",
            )
        }
    }
}

/**
 * 侧翼通视判定纯函数顾问（归功能侧）：规则全部收口在 [FlankSightContract.Contract]，
 * 本对象只做门面转发，供壳层按同一口径调用。
 *
 * 〔写法口径·勿回退〕同 [io.legado.app.core.campaign.MapLayerReducer]：实现体内一律用
 * 全限定名 [FlankSightContract.FlankSightContext] / [FlankSightContract.FlankSightOutcome.X]，
 * 不裸写嵌套类型、不用 typealias 绕行。
 */
object FlankSightAdvisor : FlankSightContract {

    /** 判定门面：委托 [FlankSightContract.Contract.evaluate]，纯函数无附加状态。 */
    fun evaluate(
        context: FlankSightContract.FlankSightContext,
    ): FlankSightContract.FlankSightOutcome =
        FlankSightContract.Contract.evaluate(context)
}
