package io.legado.app.core.host.herbplotform

// 圃畦形制测算：输入畦长、畦宽、株距（单位米），推算可植株数、单株占地与畦面利用率。
// 本包只服务种植层的规划测算，不作任何医学建议；所有非法入参一律回落为确定结果，不抛异常。

/** 误差码集中定义：0 表示成功，其余码值一一对应一类可判定的输入问题，便于上层按码兜底。 */
object PlotErr {
    const val OK = 0
    const val ERR_NAN = 1
    const val ERR_NEGATIVE = 2
    const val ERR_ZERO = 3
    const val ERR_OVER_LIMIT = 4
    const val ERR_UNDER_LIMIT = 5
}

/** 畦面单边长度上限（米）：超过即视为录入错误，不按真实巨畦参与测算。 */
const val PLOT_MAX_DIM = 100000.0

/** 畦面单边长度下限（米）：低于此值视为参数尚未落地，不产生植株数。 */
const val PLOT_MIN_DIM = 1e-6

/** 字段名常量：校验问题里标明出错尺寸，避免上层靠字符串猜字段。 */
object PlotField {
    const val LENGTH = "length"
    const val WIDTH = "width"
    const val SPACING = "spacing"
}

/** 测算规格：上下限与排布规则可注入，默认值与包内常量一致，便于复用到不同畦型。 */
data class PlotSpec(
    val maxDim: Double = PLOT_MAX_DIM,
    val minDim: Double = PLOT_MIN_DIM,
    val rowRule: String = "首尾定植位",
)

/** 原始入参：畦长 length、畦宽 width、株距 spacing，三者单位均为米。 */
data class PlotFormInput(
    val length: Double,
    val width: Double,
    val spacing: Double,
)

/** 校验问题逐条记录：code 对齐 PlotErr，field 标明出错尺寸字段，detail 为人读说明。 */
data class PlotIssue(
    val code: Int,
    val field: String,
    val detail: String,
)

/**
 * 排布分解：行列数、栽植跨度与边缘余量，供利用率复核。
 * 适用条件：仅在测算成功后由宿主从成功态派生；失败态各分量回落零值。
 */
data class PlotBreakdown(
    val rows: Long,
    val cols: Long,
    val plantedRowLength: Double,
    val plantedColWidth: Double,
    val edgeMarginX: Double,
    val edgeMarginY: Double,
    val fillRatio: Double,
) {
    companion object {
        /** 空分解：失败态使用，所有分量为确定零值。 */
        val Empty = PlotBreakdown(0L, 0L, 0.0, 0.0, 0.0, 0.0, 0.0)
    }
}

/**
 * 测算状态：ok 为 false 时，各数值字段回落为确定的 0 或 0.0。
 * 设计理由：上层遍历批量畦块时不必再判空，兜底态与成功态走同一套渲染分支。
 */
data class PlotFormState(
    val ok: Boolean,
    val errorCode: Int,
    val message: String,
    val length: Double,
    val width: Double,
    val spacing: Double,
    val bedArea: Double,
    val rows: Long,
    val cols: Long,
    val plantCount: Long,
    val areaPerPlant: Double,
    val utilizationRate: Double,
) {
    companion object {
        /** 空态工厂：数值字段回落为确定零值，原始尺寸尽量保留以便上层展示问题入参。 */
        fun empty(input: PlotFormInput?): PlotFormState = PlotFormState(
            ok = false,
            errorCode = PlotErr.ERR_NAN,
            message = "尚未测算",
            length = input?.length ?: 0.0,
            width = input?.width ?: 0.0,
            spacing = input?.spacing ?: 0.0,
            bedArea = 0.0,
            rows = 0L,
            cols = 0L,
            plantCount = 0L,
            areaPerPlant = 0.0,
            utilizationRate = 0.0,
        )
    }
}

/** 宿主动作 sealed：上层把意图封装成动作，宿主只消费动作并回状态，不在宿主内收集 UI 事件。 */
sealed class PlotAction {
    /** 测算单块畦面。 */
    data class Evaluate(val input: PlotFormInput) : PlotAction()

    /** 批量测算畦面列表。 */
    data class EvaluateAll(val inputs: List<PlotFormInput>) : PlotAction()

    /** 重置到空态：无参 data object，不带括号。 */
    data object Reset : PlotAction()
}
