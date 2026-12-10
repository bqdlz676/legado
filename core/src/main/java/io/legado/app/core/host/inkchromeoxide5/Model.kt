package io.legado.app.core.host.inkchromeoxide5

/**
 * 铬绿釉料配比只读状态。
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 * 适用条件：纯 JVM 内核，不持有画布 / 平台类型；本包与 core/host 其他子包互不 import。
 *
 * @property chrome 铬料，有效区间 [0.0, 9.0]
 * @property body 胎料，有效区间 [0.0, 4.0]
 * @property vivid 浓翠标记，单体条件：chrome >= 6.75
 * @property lean 薄釉标记，单体条件：body >= 3.0
 * @property balanced 配比均衡组合标记：chrome <= 3.0 且 body <= 1.5（两字段共同决定）
 */
data class ChromeGlazeModel(
    val chrome: Double = 0.0,
    val body: Double = 0.0,
    val vivid: Boolean = false,
    val lean: Boolean = false,
    val balanced: Boolean = false,
)

/**
 * 铬绿釉事件族。
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 ChromeGlazeEvent.Reset，不带括号。
 */
sealed class ChromeGlazeEvent {

    /** 直接设定铬料与胎料。 */
    data class Mix(val chrome: Double, val body: Double) : ChromeGlazeEvent()

    /** 铬料增量：加到当前 chrome 后按区间钳制，负增量合法，不是拒绝。 */
    data class Add(val delta: Double) : ChromeGlazeEvent()

    /** 胎料增量：加到当前 body 后按区间钳制，负增量合法，不是拒绝。 */
    data class Pull(val delta: Double) : ChromeGlazeEvent()

    /** 回到全零初始态。 */
    object Reset : ChromeGlazeEvent()
}

/** 铬料有效区间上限。 */
const val CHROME_MAX: Double = 9.0

/** 胎料有效区间上限。 */
const val BODY_MAX: Double = 4.0

/** 浓翠阈值：chrome ≥ 此值判浓翠。 */
const val VIVID_CHROME_MIN: Double = 6.75

/** 薄釉阈值：body ≥ 此值判薄釉。 */
const val LEAN_BODY_MIN: Double = 3.0

/** 均衡阈值：chrome ≤ 此值且 body ≤ 此值判均衡。 */
const val BALANCED_CHROME_MAX: Double = 3.0
const val BALANCED_BODY_MAX: Double = 1.5

/** 综合分权重：chrome 占比。 */
const val CHROME_WEIGHT: Double = 0.6

/** 综合分权重：body 占比。 */
const val BODY_WEIGHT: Double = 0.4
