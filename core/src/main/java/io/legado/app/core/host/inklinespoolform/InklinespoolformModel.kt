package io.legado.app.core.host.inklinespoolform

/**
 * 斗身形制输入：斗身长、斗身宽、线轮径、墨槽深，量纲统一为毫米（mm）。
 * 为什么落成不可变数据类：Host 测算与 Stats 汇总都只读这份值对象，
 * 外部拿到后无法回写污染本轮结果，符合木作放线注记“一料一记”的口径。
 * 适用条件：四项参数均应是有限实数；非法值由 Host 判错并返回错误码，Model 本身不抛异常。
 */
data class InklinespoolformSpec(
    val bodyLength: Double,
    val bodyWidth: Double,
    val reelDiameter: Double,
    val inkGrooveDepth: Double
)

/**
 * 形制测算结果：单轮储线量、需墨量、可弹线长，附错误码与中文注记。
 * 为什么字段全部为非空基础类型：兜底口径要求越界也返回确定对象，
 * 禁止 null 逃逸到上层调用方，也禁止用异常打断弹线流程。
 */
data class InklinespoolformResult(
    val storedLineLength: Double,
    val inkNeeded: Double,
    val paintableLineLength: Double,
    val errorCode: Int,
    val note: String
) {
    /** 便捷判位：错误码为 0 即本轮形制可用于放线，否则注记里写明卡在哪一道。 */
    val ok: Boolean
        get() = errorCode == InklinespoolformCode.OK
}

/**
 * 错误码表集中安放，避免 Host 里散落魔法数字。
 * 口径：0 正常；1 斗身长非法；2 斗身宽非法；3 线轮径非法；4 墨槽深非法；
 * 5 含 NaN 或无穷；6 超过上限；7 低于下限。新增档位只在这里扩常量。
 */
object InklinespoolformCode {
    const val OK = 0
    const val BAD_LENGTH = 1
    const val BAD_WIDTH = 2
    const val BAD_REEL = 3
    const val BAD_GROOVE = 4
    const val NON_FINITE = 5
    const val OVER_LIMIT = 6
    const val UNDER_LIMIT = 7
}

/**
 * 斗身底面轮廓注记：底面积、长宽比、可排圈数。
 * 为什么单独成记录：长宽比与圈数属于形制复核项，和储线、需墨两道测算并列展示，
 * 调用方取轮廓时不必再从结果里反推长宽。
 */
data class InklinespoolformFootprint(
    val area: Double,
    val aspectRatio: Double,
    val windingCount: Double
)

/**
 * 形制档位常量：上下限与工艺系数。
 * 为什么把系数提出来写死：木作墨斗的容线、容墨是几何推算，系数应可追溯；
 * 换一批斗具时只改这里，不必翻 Host 的算式。
 */
object InklinespoolformConst {
    /** 任一维度低于此值视为料件过微，无法成斗。 */
    const val MIN_DIM = 1e-6
    /** 任一维度高于此值视为料件超巨，超出本批斗具的加工口径。 */
    const val MAX_DIM = 10000.0
    /** 墨槽容墨密度系数：每立方毫米槽深折算的需墨量比例。 */
    const val INK_DENSITY = 0.85
    /** 每毫米弹线耗墨量：可弹线长受墨量约束时按此折算。 */
    const val INK_PER_MM = 0.02
    /** 线上墨利用率：储线不能全部带墨上线，留出起收线头与风干损耗。 */
    const val UTILIZATION = 0.9
}
