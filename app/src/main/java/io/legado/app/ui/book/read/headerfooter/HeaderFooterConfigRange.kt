package io.legado.app.ui.book.read.headerfooter

import io.legado.app.help.config.ReadTipConfig

/**
 * 页眉 / 页脚面板 · 数值区间 / 候选槽位纯规则层。
 *
 * 为什么单独成件：候选类型编号、槽位回填顺序、边距量程不读 Context / View / 配置单例，
 * 便于在 JVM 层逐值对账；面板 Composable 只负责初值读取、草稿态、回写配置与显示文案。
 *
 * 字段回源（基线 `help/config/ReadTipConfig.kt`）：
 *  - 槽位类型编号：[ReadTipConfig.none]（0 空槽）、[ReadTipConfig.chapterTitle]（1 章节名）、
 *    [ReadTipConfig.time]（2 时间）、[ReadTipConfig.battery]（3 电量）、[ReadTipConfig.page]（4 页码）、
 *    [ReadTipConfig.totalProgress]（5 进度）、[ReadTipConfig.bookName]（7 书名）。
 *  - 六槽：页眉左 / 中 / 右 → 页脚左 / 中 / 右，各槽取一个类型编号；未选槽落 [ReadTipConfig.none]。
 *  - 模式：页眉 `headerMode`（1 始终显示 / 2 始终隐藏，0 随状态栏）；页脚 `footerMode`（0 显示 / 1 隐藏）。
 *
 * 边距量程沿用排版面板既有 legacy 口径（`typography/TypographyRange`）：
 * 正文左右 [0,100] dp、上下 [0,400] dp，步进 1；越界两端夹紧，不在规则层猜测坏值。
 */
internal object HeaderFooterConfigRange {

    /** 单槽候选条目：面板文案 + 回写的 `ReadTipConfig` 类型编号。 */
    internal data class Candidate(val label: String, val tip: Int)

    /** 页眉候选：章节名 / 书名 / 时间 / 电量。 */
    val headerCandidates: List<Candidate> = listOf(
        Candidate("章节名", ReadTipConfig.chapterTitle),
        Candidate("书名", ReadTipConfig.bookName),
        Candidate("时间", ReadTipConfig.time),
        Candidate("电量", ReadTipConfig.battery),
    )

    /** 页脚候选：页码 / 进度 / 时间。 */
    val footerCandidates: List<Candidate> = listOf(
        Candidate("页码", ReadTipConfig.page),
        Candidate("进度", ReadTipConfig.totalProgress),
        Candidate("时间", ReadTipConfig.time),
    )

    /** 页眉三槽 / 页脚三槽，槽位数固定 3；勾选超出的条目不回填。 */
    const val MAX_SLOTS = 3

    /** 页眉模式：始终显示（`ReadTipConfig.headerMode = 1`）。 */
    const val HEADER_MODE_SHOW = 1

    /** 页眉模式：始终隐藏（`ReadTipConfig.headerMode = 2`）。 */
    const val HEADER_MODE_HIDE = 2

    /** 页脚模式：显示（`ReadTipConfig.footerMode = 0`）。 */
    const val FOOTER_MODE_SHOW = 0

    /** 页脚模式：隐藏（`ReadTipConfig.footerMode = 1`）。 */
    const val FOOTER_MODE_HIDE = 1

    // ── 正文边距（dp，沿用排版面板 legacy 量程）──
    const val PADDING_LR_MIN = 0
    const val PADDING_LR_MAX = 100
    const val PADDING_TB_MIN = 0
    const val PADDING_TB_MAX = 400
    const val PADDING_STEP = 1

    /**
     * 勾选项按候选顺序回填三槽；未选槽落 [ReadTipConfig.none]。
     * 超出 [MAX_SLOTS] 的勾选项被舍弃（页眉四候选 / 三槽位的容量边界）。
     */
    fun slotsFor(selected: List<Int>): List<Int> =
        List(MAX_SLOTS) { selected.getOrElse(it) { ReadTipConfig.none } }

    /** 步进 +1 档；越界夹紧到 [min, max]，不抛异常。 */
    fun stepUp(value: Int, min: Int, max: Int, step: Int): Int =
        (value + step).coerceIn(min, max)

    /** 步进 -1 档；越界夹紧到 [min, max]，不抛异常。 */
    fun stepDown(value: Int, min: Int, max: Int, step: Int): Int =
        (value - step).coerceIn(min, max)
}
