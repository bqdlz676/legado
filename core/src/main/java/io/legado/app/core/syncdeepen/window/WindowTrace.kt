package io.legado.app.core.syncdeepen.window

/**
 * 同步窗口裁决留痕种类。
 * 为什么外露枚举：调度层回放「这次窗口是怎么算出来的」要按种类穷举展示；自由字符串
 * 拼错会静默漏判留痕口径，编译期兜底更稳。
 */
enum class WindowTraceKind {
    /** 正常按上次成功时刻起算，未触发任何兜底。 */
    Normal,

    /** 窗口跨度超过上限，已被钳制到上限宽度。 */
    Clamped,

    /** 时钟回拨：当前时刻早于上次成功时刻，已改用安全窗口。 */
    Backtrack,

    /** 与既有窗口重叠或首尾相接，已被合并去重。 */
    Merged,
}

/**
 * 一条窗口留痕：种类 + 人读说明；不可变。
 * @param kind 留痕种类，见 [WindowTraceKind]。
 * @param note 说明文本，只供日志 / 界面回放，不参与计算。
 */
data class WindowTrace(
    val kind: WindowTraceKind,
    val note: String,
)
