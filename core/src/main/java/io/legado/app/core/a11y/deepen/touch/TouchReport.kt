package io.legado.app.core.a11y.deepen.touch

/**
 * 单项校验结论封闭集合：达标 / 过小需扩大 / 非法输入，三态互斥，禁 `null`。
 *
 * 为什么不用布尔标志拼一个结果：过小与非法是两种不同分支，上层 `when` 穷尽后
 * 才允许渲染提示，杜绝把非法目标当成「达标」放过。
 */
sealed class TouchVerdict {

    /** 达标：宽高换算 dp 均不小于最小触达。 */
    data class Pass(val dpWidth: Float, val dpHeight: Float) : TouchVerdict()

    /** 过小：至少一维不足；建议值只作回报，不修改原尺寸。 */
    data class TooSmall(
        val dpWidth: Float,
        val dpHeight: Float,
        val suggestDpWidth: Float,
        val suggestDpHeight: Float,
    ) : TouchVerdict()

    /** 非法输入：尺寸 NaN / 负；不猜默认值，交上层纠正入参。 */
    data class Invalid(val reason: String) : TouchVerdict()
}

/**
 * 单项回报（不可变）：原始 px 原样留存，换算 dp 与建议 dp 分列。
 *
 * @param targetId 回源目标标识。
 * @param label 可读名称。
 * @param originalWidthPx 原始宽度（px），未被本层改动。
 * @param originalHeightPx 原始高度（px），未被本层改动。
 * @param verdict 判定分支。
 */
data class TouchItemReport(
    val targetId: String,
    val label: String,
    val originalWidthPx: Float,
    val originalHeightPx: Float,
    val verdict: TouchVerdict,
)

/** 整批校验结果封闭集合：有目标 / 空表两态互斥。 */
sealed class TouchReport {

    /** 就绪：逐项回报 + 留痕；[densityUsed] 为本次实际采用的密度（px / dp）。 */
    data class Validated(
        val items: List<TouchItemReport>,
        val traces: List<Trace>,
        val densityUsed: Float,
        val densityFallback: Boolean,
    ) : TouchReport()

    /** 空表：无任何待校验目标；上层须先回传界面元素清单。 */
    data class NoTargets(val reason: String) : TouchReport()
}
