package io.legado.app.core.host.inkchromeoxide4

/**
 * 铬绿釉只读状态。
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 * 适用条件：纯 JVM 内核；本包与 core/host 其他子包互不 import。
 *
 * @property chrome 铬量，有效区间 [0.0, 8.0]
 * @property body 釉底量，有效区间 [0.0, 5.0]
 * @property vivid 浓艳标记，仅由 chrome 决定：chrome >= 6.5
 * @property lean 薄釉标记，仅由 body 决定：body >= 3.5
 */
data class ChromeModel(
    val chrome: Double = 0.0,
    val body: Double = 0.0,
    val vivid: Boolean = false,
    val lean: Boolean = false,
)

/**
 * 铬绿釉事件族。
 * 为什么 sealed：事件类型编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 ChromeEvent.Reset，不带括号。
 */
sealed class ChromeEvent {

    /** 直接设定铬量与釉底量。 */
    data class Mix(val chrome: Double, val body: Double) : ChromeEvent()

    /** 铬量增量：加到当前 chrome 后按区间钳制，负增量合法。 */
    data class Add(val delta: Double) : ChromeEvent()

    /** 釉底量增量：加到当前 body 后按区间钳制，负增量合法。 */
    data class Pull(val delta: Double) : ChromeEvent()

    /** 回到全零初始态。 */
    object Reset : ChromeEvent()
}
