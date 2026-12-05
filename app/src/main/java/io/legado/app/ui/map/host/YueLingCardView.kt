package io.legado.app.ui.map.host

import io.legado.app.core.sky.MonthLingCompute2
import io.legado.app.core.sky.MonthLingContract2

/**
 * FU-239 历法牌与月令卡（视觉侧宿主，乙-3 天球与历法盘，挂载 D17；规格 §FU-239）。
 *
 * 数据来源：消费甲-3 纯算门面 [MonthLingCompute2.resolve]（规格旧名 `YueLing.of(...)`，
 * 实现映射见报告 §契约）。解得回写月令名 / 节气段 / 卦 / 中气 / 误差说明。
 *
 * 硬门槛：误差说明必须在卡面可见（[YueLingCardState.errorNoteVisible] = true 且
 * [YueLingCardState.errorNote] 非空），不许只进日志；日期非法落失败态，原因同样卡面可见。
 * 契约文件 [MonthLingContract2] 只读引用，不改。
 */

/** 视图阶段：空 / 加载 / 就绪 / 失败。 */
enum class YueLingCardPhase { EMPTY, LOADING, READY, FAILED }

/**
 * 月令卡不可变帧快照。
 *
 * @param lingLabel 月令名目（孟春 / 仲春 …… 季冬）。
 * @param season 所属季：春 / 夏 / 秋 / 冬。
 * @param termName 当日所属节气段节气名。
 * @param nextTermName 下一节气名（环序）。
 * @param guaName 当月消息卦名；查表未命中为空串。
 * @param zhongQi 当月中气名。
 * @param errorToleranceDays 交节日标称误差带（天）。
 * @param errorNote 误差说明文案；就绪态必须卡面可见。
 * @param errorNoteVisible 误差说明是否卡面可见（硬门槛断言位）。
 * @param phase 三态 + 就绪态封闭枚举。
 * @param message 空态提示或失败原因；就绪态为 null。
 */
data class YueLingCardState(
    val lingLabel: String,
    val season: String,
    val termName: String,
    val nextTermName: String,
    val guaName: String,
    val zhongQi: String,
    val errorToleranceDays: Double,
    val errorNote: String,
    val errorNoteVisible: Boolean,
    val phase: YueLingCardPhase,
    val message: String?,
) {
    companion object {
        /** 无数据态：卡面骨架 + 提示。 */
        fun empty(): YueLingCardState = YueLingCardState(
            lingLabel = "",
            season = "",
            termName = "",
            nextTermName = "",
            guaName = "",
            zhongQi = "",
            errorToleranceDays = 0.0,
            errorNote = "",
            errorNoteVisible = false,
            phase = YueLingCardPhase.EMPTY,
            message = "月令数据未就绪：先画卡面骨架",
        )

        /** 加载态：骨架保持。 */
        fun loading(previous: YueLingCardState): YueLingCardState = previous.copy(
            phase = YueLingCardPhase.LOADING,
            message = "月令装载中：骨架保持",
        )

        /** 失败态：原因卡面可见。 */
        fun failed(reason: String): YueLingCardState = YueLingCardState(
            lingLabel = "",
            season = "",
            termName = "",
            nextTermName = "",
            guaName = "",
            zhongQi = "",
            errorToleranceDays = 0.0,
            errorNote = "",
            errorNoteVisible = false,
            phase = YueLingCardPhase.FAILED,
            message = reason,
        )
    }
}

/** 月令卡动作密封面。 */
sealed interface YueLingCardAction {
    /** 按公历年月日解得月令卡。 */
    data class Resolve(val year: Int, val month: Int, val day: Int) : YueLingCardAction

    /** 失败后重试：回到加载态。 */
    data object Retry : YueLingCardAction
}

/**
 * 月令卡状态持有与副作用登记。
 *
 * - 默认接线真实甲-3 门面 [MonthLingCompute2]；不持 View / Context，不 startActivity。
 * - 解得 / 拒绝两态互斥收口；拒绝态原因进卡面消息，不静默兜底。
 */
class YueLingCardStore(
    private val compute: MonthLingCompute2 = MonthLingCompute2,
) {
    private var state: YueLingCardState = YueLingCardState.empty()
    private val observers: MutableList<(YueLingCardState) -> Unit> = mutableListOf()
    private val sideEffects: MutableList<String> = mutableListOf()

    /** 当前帧快照。 */
    fun currentState(): YueLingCardState = state

    fun registerObserver(observer: (YueLingCardState) -> Unit) {
        observers.add(observer)
    }

    /** 已登记副作用台账（只读副本）。 */
    fun recordedSideEffects(): List<String> = sideEffects.toList()

    /** 动作收口入口。 */
    fun dispatch(action: YueLingCardAction) {
        state = when (action) {
            is YueLingCardAction.Resolve -> resolve(action.year, action.month, action.day)
            YueLingCardAction.Retry -> YueLingCardState.loading(state)
        }
        observers.forEach { it(state) }
    }

    /** 调甲-3 解得；拒绝态落失败态，原因卡面可见。 */
    private fun resolve(year: Int, month: Int, day: Int): YueLingCardState {
        return when (val outcome = compute.resolve(year, month, day)) {
            is MonthLingContract2.Outcome.Resolved -> {
                val ling = outcome.ling
                YueLingCardState(
                    lingLabel = ling.lingLabel,
                    season = ling.season,
                    termName = ling.termName,
                    nextTermName = ling.nextTermName,
                    guaName = ling.guaName,
                    zhongQi = ling.zhongQi,
                    errorToleranceDays = ling.errorToleranceDays,
                    errorNote = buildErrorNote(ling.errorToleranceDays),
                    errorNoteVisible = true,
                    phase = YueLingCardPhase.READY,
                    message = null,
                )
            }
            is MonthLingContract2.Outcome.Rejected -> YueLingCardState.failed(outcome.reason)
        }
    }

    /** 误差说明文案：平气近似锚点，日级容差，不做钟点精度。 */
    private fun buildErrorNote(toleranceDays: Double): String =
        "平气近似锚点：交节日误差 ±${toleranceDays} 天（日级，不做钟点精度）"

    /** 三态落点：无数据。 */
    fun isEmpty(): Boolean = state.phase == YueLingCardPhase.EMPTY

    /** 三态落点：加载。 */
    fun isLoading(): Boolean = state.phase == YueLingCardPhase.LOADING

    /** 三态落点：失败。 */
    fun isFailed(): Boolean = state.phase == YueLingCardPhase.FAILED
}
