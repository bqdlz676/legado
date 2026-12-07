package io.legado.app.core.host.shelfanthemion6

/**
 * 花带与花瓣只读状态。
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 * 适用条件：纯 JVM 内核，不持有画布 / 平台类型；本包与 core/host 其他子包互不 import。
 *
 * @property band 花带宽度，有效区间 [0, 320]
 * @property petal 花瓣枚数，有效区间 [0, 24]
 * @property denseBand 密带标记，仅由 band 决定：band >= 256
 * @property fullPetal 满瓣标记，仅由 petal 决定：petal >= 20
 */
data class AnthemionModel(
    val band: Int = 0,
    val petal: Int = 0,
    val denseBand: Boolean = false,
    val fullPetal: Boolean = false,
)

/**
 * 花带事件族。
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 AnthemionEvent.Reset，不带括号。
 */
sealed class AnthemionEvent {

    /** 直接设定花带宽度与花瓣枚数。 */
    data class Lay(val band: Int, val petal: Int) : AnthemionEvent()

    /** 花带增量；只增语义，delta < 0 拒绝。 */
    data class Extend(val delta: Int) : AnthemionEvent()

    /** 花瓣增量；只增语义，delta < 0 拒绝。 */
    data class Widen(val delta: Int) : AnthemionEvent()

    /** 回到全零初始态。 */
    object Reset : AnthemionEvent()
}
