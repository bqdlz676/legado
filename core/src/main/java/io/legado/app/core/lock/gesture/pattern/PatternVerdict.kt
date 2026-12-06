package io.legado.app.core.lock.gesture.pattern

/**
 * 点序校验封闭结论（W625）。
 *
 * 〔本件定位〕合法与非法两类互斥，禁 null 兜底；合法结论再分强 / 弱两档，弱档必须
 * 带原因（点数不足），非法结论必须带定位原因与回显序列。
 */
sealed interface PatternVerdict {

    /** 判定依据（回源描述，不参与下游算账）。 */
    val reason: String

    /** 手势强度：强 / 弱；弱档不拒绝录入，但须提示用户补长。 */
    enum class Strength { STRONG, WEAK }

    /**
     * 合法点序。
     *
     * @param dots 归一化后的点号序列
     * @param strength 强度档位
     * @param weakReason 弱档原因；强档为 null
     * @param clampedCount 越界钳制留痕
     * @param collapsedCount 相邻重复折叠留痕
     */
    data class Valid(
        override val reason: String,
        val dots: List<Int>,
        val strength: Strength,
        val weakReason: String?,
        val clampedCount: Int,
        val collapsedCount: Int,
    ) : PatternVerdict

    /**
     * 非法点序：空序列 / 重复点 / 跨点未经过中间点；状态不改判、不静默补默认。
     */
    data class Invalid(
        override val reason: String,
        val dots: List<Int>,
    ) : PatternVerdict
}
