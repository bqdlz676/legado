package io.legado.app.core.a2.prefetch2

import kotlin.math.max
import kotlin.math.min

/**
 * 窗口内一章：章序号与相对当前章的带符号偏移（正 = 顺翻方向，负 = 回翻方向）。
 *
 * 为什么带符号偏移而不是只存序号：上层排优先级时要区分前后两侧，回翻方向与顺翻
 * 方向的预取权重不同；只存序号就得再减一次当前章，口径散到各调用方容易漂移。
 */
data class WindowChapter(
    val index: Int,
    val offset: Int,
)

/**
 * 预取窗口回执：候选章清单与三个闸标。
 *
 * 为什么三个闸标各自独立而不是合并成一个状态枚举：一次窗口计算可能同时越界被钳、
 * 又恰好剩空清单（比如全书只剩当前一章且贴边）；合并枚举只能记一种结局，统计层
 * 就分不出「是配置非法」还是「钳完之后没章可取」。
 *
 * @param chapters 窗口内候选章；当前章本身不进窗口（正在读，无需预取）
 * @param invalid 配置或坐标非法（半径 ≤0、全书章数 ≤0、当前章越界）时为 true
 * @param clamped 有候选章原下标越出首末章、被钳回边界时为 true
 * @param emptyWindow 钳完之后候选清单为空时为 true
 */
data class WindowResult(
    val chapters: List<WindowChapter>,
    val invalid: Boolean,
    val clamped: Boolean,
    val emptyWindow: Boolean,
)

/**
 * 预取窗口：以当前章为中轴，前后各取 radius 章。
 *
 * 为什么前后对称取章：读者顺翻与回翻都可能发生，只取前侧会在快速回翻时无缓存可
 * 用；对称窗口把两侧都覆盖到，远近来去由 [io.legado.app.core.a2.prefetch2.Prize]
 * 再排次序，本层只负责圈定候选范围。
 */
object Window {

    /** 默认半径：前后各一章是阅读场景下命中率与内存占用的平衡点。 */
    const val DEFAULT_RADIUS: Int = 1

    /**
     * 圈定窗口候选。
     *
     * @param currentIndex 当前章下标，闭区间 [0, totalChapters)
     * @param totalChapters 全书章数；≤0 判 invalid
     * @param radius 前后各取章数；≤0 判 invalid（没有半径构不成窗口）
     */
    fun build(currentIndex: Int, totalChapters: Int, radius: Int): WindowResult {
        val invalid = radius <= 0 || totalChapters <= 0 ||
            currentIndex < 0 || currentIndex >= totalChapters

        if (invalid) {
            return WindowResult(
                chapters = emptyList(),
                invalid = true,
                clamped = false,
                emptyWindow = true,
            )
        }

        val forward = mutableListOf<WindowChapter>()
        val backward = mutableListOf<WindowChapter>()
        var clamped = false
        val lastIndex = totalChapters - 1

        // 顺翻侧：当前章之后 1..radius 章；越界下标钳到末章并标 clamped，
        // 钳回的边界章可能已在近侧出现，末尾按下标去重。
        for (offset in 1..radius) {
            val raw = currentIndex + offset
            val clampedIndex = clampIndex(raw, lastIndex)
            if (clampedIndex != raw) {
                clamped = true
            }
            forward.add(WindowChapter(index = clampedIndex, offset = offset))
        }

        // 回翻侧：当前章之前 -1..-radius 章；越界下标钳到首章并标 clamped。
        for (offset in 1..radius) {
            val raw = currentIndex - offset
            val clampedIndex = clampIndex(raw, lastIndex)
            if (clampedIndex != raw) {
                clamped = true
            }
            backward.add(WindowChapter(index = clampedIndex, offset = -offset))
        }

        // 钳边时两侧可能落回当前章本身（贴边短书）：当前章不进窗口；
        // 两侧也可能互相落到同一章，按下标去重，避免重复排队。
        val seen = HashSet<Int>()
        val chapters = mutableListOf<WindowChapter>()
        (forward + backward).forEach { chapter ->
            if (chapter.index != currentIndex && seen.add(chapter.index)) {
                chapters.add(chapter)
            }
        }

        return WindowResult(
            chapters = chapters,
            invalid = false,
            clamped = clamped,
            emptyWindow = chapters.isEmpty(),
        )
    }

    /** 把越界下标钳到 [0, lastIndex]；越出边界即说明发生过钳制。 */
    internal fun clampIndex(raw: Int, lastIndex: Int): Int =
        min(max(raw, 0), lastIndex)
}
