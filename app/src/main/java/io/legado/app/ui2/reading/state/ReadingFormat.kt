package io.legado.app.ui2.reading.state

import java.util.Locale
import kotlin.math.roundToLong

/**
 * 阅读页展示文案格式化：进度百分比、章节标签、空态引导。
 * 纯函数、无平台依赖，可直接单测；输出文案一律中文，空态三档各说各的下一步。
 */

/**
 * 进度 0f..1f → 百分比字符串，精度 0.1%，四舍五入到一位小数；
 * 越界值先夹到 [0,1]，不抛异常。
 */
fun formatProgress(p: Float): String {
    val percent = p.coerceIn(0f, 1f) * 100f
    val tenths = (percent * 10f).roundToLong()
    val value = tenths / 10.0
    return String.format(Locale.US, "%.1f%%", value)
}

/**
 * 章节标签：[index] 1 基展示，[total] 总章数；越界章序夹到 1..total。
 * [total] ≤0 时返回占位符 "-"，不拼出「第 0 章 / 共 0 章」这类矛盾文案。
 */
fun formatChapterLabel(index: Int, total: Int): String {
    if (total <= 0) return "-"
    val safeIndex = index.coerceIn(1, total)
    return "第 $safeIndex 章 · 共 $total 章"
}

/** 空态引导文案：按空因给出可执行的下一步，三档互不相同且非空。 */
fun emptyHint(reason: EmptyReason): String = when (reason) {
    EmptyReason.NoBook -> "还没有选书。先回书架挑一本想读的书，再回到这里翻开它。"
    EmptyReason.NoContent -> "这一章暂时没有正文。可以换一章看看，或下拉刷新目录重新载入。"
    EmptyReason.FilteredOut -> "当前筛选条件下没有可显示的段落。放宽筛选范围后再试。"
}
