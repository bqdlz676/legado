package io.legado.app.core.host.shelfanthemion7

/**
 * 花带卷须只读状态。
 * 为什么全 val：Model 不可变，迁移一律产出新实例，外部拿不到可变内部。
 * 适用条件：纯 JVM 内核，不持有画布 / 平台类型；本包与 core/host 其他子包互不 import。
 *
 * @property band 花带展开角，有效区间 [0, 360]
 * @property scroll 卷须圈数，有效区间 [0, 28]
 * @property denseBand 密花带标记，仅由 band 决定：band >= 288
 * @property fullScroll 满卷须标记，仅由 scroll 决定：scroll >= 24
 */
data class VoluteModel(
    val band: Int = 0,
    val scroll: Int = 0,
    val denseBand: Boolean = false,
    val fullScroll: Boolean = false,
)

/**
 * 花带卷须事件族。
 * 为什么 sealed：事件类型编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 VoluteEvent.Reset，不带括号。
 */
sealed class VoluteEvent {

    /** 直接设定花带角与卷须圈数。 */
    data class Trace(val band: Int, val scroll: Int) : VoluteEvent()

    /** 花带角增量；delta 可为负（等价反向收拢）。 */
    data class Grow(val delta: Int) : VoluteEvent()

    /** 卷须圈数增量；delta 可为负（等价反向舒展）。 */
    data class Curl(val delta: Int) : VoluteEvent()

    /** 回到全零初始态。 */
    object Reset : VoluteEvent()
}
