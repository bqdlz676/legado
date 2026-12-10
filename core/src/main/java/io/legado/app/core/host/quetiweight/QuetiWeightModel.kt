package io.legado.app.core.host.quetiweight

/**
 * 雀替承托排序的构件模型。
 *
 * 一件雀替类构件记两个量：件数（同式构件多少件）与跨度（单件净跨）。
 * 双权重排序在宿主层完成，本模型只做录入合法性判定。
 */
data class QuetiComponent(
    /** 构件名分，回显用；空白名视为非法录入。 */
    val name: String,
    /** 同式件数，非负整数。 */
    val count: Int,
    /** 单件跨度（尺），非负实数。 */
    val span: Double
) {

    // 件数是否非负；负件数属于录入讹误，回错误码而不是取绝对值硬算。
    val countValid: Boolean
        get() = count >= 0

    // 跨度是否合法：拦 NaN、无穷与负值；跨度 0 本身合法（贴梁短雀替），不判错。
    val spanValid: Boolean
        get() = !span.isNaN() && !span.isInfinite() && span >= 0.0

    // 名分非空；空白名无法回显，按非法处理。
    val nameValid: Boolean
        get() = name.isNotBlank()

    // 三项同时成立才算合法构件。
    val valid: Boolean
        get() = countValid && spanValid && nameValid

    companion object {
        // 件数下限：0 件表示列名占位，不参与权重。
        const val MIN_COUNT = 0

        // 分量闭合容差：占比合计与 1 的差小于此值视为闭合。
        const val SHARE_TOLERANCE = 1e-9

        // 单件录入原因回显：名分空白、件数为负、跨度非法各给固定文案。
        // 为什么逐件给原因：批量录入时前台要指出是哪一件、哪一项出了问题。
        fun reasonOf(component: QuetiComponent): String = when {
            component.name.isBlank() -> "名分空白"
            component.count < MIN_COUNT -> "件数为负"
            component.span.isNaN() -> "跨度非数值"
            component.span.isInfinite() -> "跨度无穷"
            component.span < 0.0 -> "跨度为负"
            else -> "合制"
        }
    }
}

/**
 * 双权重方案。
 *
 * 两套权重可切：件数优先看重同式复用，跨度优先看重单件挑出，均衡各取一半。
 * 权重和恒为 1，比分量直接相加即可，不再二次归一。
 */
enum class WeightScheme(
    /** 件数分量权重。 */
    val countWeight: Double,
    /** 跨度分量权重。 */
    val spanWeight: Double,
    /** 方案名分回显。 */
    val label: String
) {
    // 件数优先：同式多件者承托面广，权重七成落在件数。
    COUNT_FIRST(0.7, 0.3, "件数优先"),

    // 跨度优先：单件挑出远者受力大，权重七成落在跨度。
    SPAN_FIRST(0.3, 0.7, "跨度优先"),

    // 均衡：件数与跨度各半，用于对照两套偏向的中间结果。
    BALANCED(0.5, 0.5, "均衡");

    companion object {
        // 按名分查方案；查无回均衡，保证入口永远落到确定方案。
        fun fromLabel(label: String): WeightScheme =
            entries.firstOrNull { it.label == label } ?: BALANCED

        // 全部方案名分导出，供方案切换控件列举。
        fun labels(): List<String> = entries.map { it.label }

        // 权重和是否归一：两套权重相加应等于 1；容差内视为闭合。
        // 为什么查权重和：权重不归一时得分不可跨方案比较，装配方案时先自查。
        fun weightClosed(scheme: WeightScheme, tolerance: Double = 1e-9): Boolean {
            val sum = scheme.countWeight + scheme.spanWeight
            return kotlin.math.abs(sum - 1.0) <= tolerance
        }

        // 按名分回方案对象；查无回均衡，入口永远落到确定方案。
        fun schemeOf(label: String): WeightScheme = fromLabel(label)
    }
}
