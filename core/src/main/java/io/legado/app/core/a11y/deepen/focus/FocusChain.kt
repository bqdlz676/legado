package io.legado.app.core.a11y.deepen.focus

/**
 * 链上一项（不可变）：规划后已按阅读序档位 + 视觉坐标排定，`seq` 自 0 递增。
 *
 * 为什么出参只读：焦点链供读屏逐项跳转，外部改不到已排定的顺序与坐标，
 * 避免渲染层中途插项导致锚点回源错位。
 */
data class FocusChainEntry(
    /** 链内序号：0 起连续递增。 */
    val seq: Int,
    /** 回源节点标识。 */
    val nodeId: String,
    /** 阅读序档位。 */
    val layer: Int,
    /** 归一化后的视觉横坐标。 */
    val x: Float,
    /** 归一化后的视觉纵坐标。 */
    val y: Float,
    /** 朗读标签（空白已补默认短名）。 */
    val label: String,
)

/** 规划结果封闭集合：就绪 / 空链两态互斥，禁 `null` 与静默降级。 */
sealed class FocusChainResult {

    /** 就绪：有序链 + 成环锚点留痕。 */
    data class Ready(
        val entries: List<FocusChainEntry>,
        val anchor: Trace,
    ) : FocusChainResult()

    /** 空链：无可聚焦节点；上层须先回传页面内容或开放节点焦点。 */
    data class EmptyChain(val reason: String) : FocusChainResult()
}
