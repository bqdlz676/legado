package io.legado.app.core.emptystate.fallback

/**
 * 某一边界态下交给上层的兜底动作组。
 *
 * 为什么动作组强制非空：空组会让兜底块只画一句提示、没有可点出路，退化成空白屏；构造期
 * [require] 拦空，规划器与上层都不得产出空计划。动作有序，[primary] 为首选动作，落主操作键。
 *
 * @param actions 有序动作组，不可为空；首个为首选。
 * @param canRecoverInPlace true 表示凭本机数据或就地调整即可恢复，false 表示需用户出页 / 出应用。
 */
data class FallbackPlan(
    val actions: List<FallbackAction>,
    val canRecoverInPlace: Boolean,
) {

    init {
        require(actions.isNotEmpty()) { "兜底动作组不能为空" }
    }

    /** 首选动作：动作组非空不变量由构造期保证，此处直接取首项。 */
    val primary: FallbackAction get() = actions.first()

    /** 动作组是否含指定动作，供预算抑制与呈现层分支判断。 */
    operator fun contains(action: FallbackAction): Boolean = action in actions
}
