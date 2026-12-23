package io.legado.app.core.chapcache.window

/**
 * 预取窗口锚点（不可变纯数据，纯 JVM，零平台依赖）。
 *
 * 为什么归 window：窗口展开只认四个数——当前章、全书总章数、向前 / 向后各取几章；锚点先把
 * 拓扑合法性收口，规划器不再重复判断章号是否越界。
 *
 * 〔合法口径〕
 * - 总章数必须为正；当前章落在闭区间 [0, totalChapters)。
 * - 前后计数可分别为 0（合法的「不向该侧展开」），但不可为负。
 * - 本件不读时钟、不记日志、不取随机数；不 import `android.*`、`androidx.*`、`java.io.*`、
 *   `java.time.*`、`kotlinx.coroutines.*`。
 */
data class WindowAnchor(
    val currentChapter: Int,
    val totalChapters: Int,
    val beforeCount: Int,
    val afterCount: Int,
) {

    /** 合法判定：拓扑为正、当前章在目录内、两侧计数非负；非法锚点规划器直接拒绝留痕。 */
    val valid: Boolean
        get() = totalChapters > 0 &&
            currentChapter >= 0 &&
            currentChapter < totalChapters &&
            beforeCount >= 0 &&
            afterCount >= 0
}
