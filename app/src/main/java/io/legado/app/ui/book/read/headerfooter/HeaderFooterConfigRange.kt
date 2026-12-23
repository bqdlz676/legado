package io.legado.app.ui.book.read.headerfooter

import io.legado.app.help.config.ReadTipConfig
import io.legado.app.help.config.ReaderInfoTemplate

/**
 * 页眉 / 页脚面板 · 数值区间 / 候选槽位纯规则层。
 *
 * 为什么单独成件：候选类型编号、槽位回填顺序、边距量程、占位符校验不读 Context / View /
 * 配置单例，便于在 JVM 层逐值对账；面板 Composable 只负责初值读取、草稿态、回写配置与显示文案。
 *
 * 字段回源（基线 `help/config/ReadTipConfig.kt`）：
 *  - 槽位类型编号：[ReadTipConfig.none]（0 空槽）、[ReadTipConfig.chapterTitle]（1 章节名）、
 *    [ReadTipConfig.time]（2 时间）、[ReadTipConfig.battery]（3 电量）、[ReadTipConfig.page]（4 页码）、
 *    [ReadTipConfig.totalProgress]（5 进度）、[ReadTipConfig.pageAndTotal]（6 页码·进度组合）、
 *    [ReadTipConfig.bookName]（7 书名）、[ReadTipConfig.timeBattery]（8 时间·电量组合）、
 *    [ReadTipConfig.timeBatteryPercentage]（9 时间·电量百分比组合）、[ReadTipConfig.batteryPercentage]
 *    （10 电量百分比）、[ReadTipConfig.totalProgress1]（11 章节序号/总数组合）。
 *  - 六槽：页眉左 / 中 / 右 → 页脚左 / 中 / 右，各槽取一个类型编号；未选槽落 [ReadTipConfig.none]。
 *  - 模式：页眉 `headerMode`（0 随状态栏 / 1 始终显示 / 2 始终隐藏）；页脚 `footerMode`（0 显示 / 1 隐藏）。
 *
 * 边距量程沿用排版面板既有 legacy 口径（`typography/TypographyRange`）：
 * 正文 / 条带左右 [0,100] dp、上下 [0,400] dp，步进 1；越界两端夹紧，不在规则层猜测坏值。
 */
internal object HeaderFooterConfigRange {

    /** 单槽候选条目：面板文案 + 回写的 `ReadTipConfig` 类型编号。 */
    internal data class Candidate(val label: String, val tip: Int)

    /**
     * 页眉候选：章节名 / 书名 / 时间 / 电量 / 电量百分比 / 时间·电量 / 时间·电量百分比 /
     * 页码·进度 / 章节序号。旧类型编号（电量百分比、组合槽、pageAndTotal、章节序号组合）一并入列，
     * 保证基线已存的旧槽位在面板可回显、可再选。
     */
    val headerCandidates: List<Candidate> = listOf(
        Candidate("章节名", ReadTipConfig.chapterTitle),
        Candidate("书名", ReadTipConfig.bookName),
        Candidate("时间", ReadTipConfig.time),
        Candidate("电量", ReadTipConfig.battery),
        Candidate("电量百分比", ReadTipConfig.batteryPercentage),
        Candidate("时间·电量", ReadTipConfig.timeBattery),
        Candidate("时间·电量百分比", ReadTipConfig.timeBatteryPercentage),
        Candidate("页码·进度", ReadTipConfig.pageAndTotal),
        Candidate("章节序号", ReadTipConfig.totalProgress1),
    )

    /** 页脚候选：页码 / 进度 / 时间 / 页码·进度 / 章节序号 / 电量百分比 / 时间·电量 / 时间·电量百分比。 */
    val footerCandidates: List<Candidate> = listOf(
        Candidate("页码", ReadTipConfig.page),
        Candidate("进度", ReadTipConfig.totalProgress),
        Candidate("时间", ReadTipConfig.time),
        Candidate("页码·进度", ReadTipConfig.pageAndTotal),
        Candidate("章节序号", ReadTipConfig.totalProgress1),
        Candidate("电量百分比", ReadTipConfig.batteryPercentage),
        Candidate("时间·电量", ReadTipConfig.timeBattery),
        Candidate("时间·电量百分比", ReadTipConfig.timeBatteryPercentage),
    )

    /** 页眉三槽 / 页脚三槽，槽位数固定 3；勾选超出的条目不回填。 */
    const val MAX_SLOTS = 3

    /** 页眉模式：随状态栏（`ReadTipConfig.headerMode = 0`，状态栏可见时收页眉）。 */
    const val HEADER_MODE_FOLLOW = 0

    /** 页眉模式：始终显示（`ReadTipConfig.headerMode = 1`）。 */
    const val HEADER_MODE_SHOW = 1

    /** 页眉模式：始终隐藏（`ReadTipConfig.headerMode = 2`）。 */
    const val HEADER_MODE_HIDE = 2

    /** 页脚模式：显示（`ReadTipConfig.footerMode = 0`）。 */
    const val FOOTER_MODE_SHOW = 0

    /** 页脚模式：隐藏（`ReadTipConfig.footerMode = 1`）。 */
    const val FOOTER_MODE_HIDE = 1

    // ── 边距（dp，沿用排版面板 legacy 量程；正文与头尾条带共用同一量程）──
    const val PADDING_LR_MIN = 0
    const val PADDING_LR_MAX = 100
    const val PADDING_TB_MIN = 0
    const val PADDING_TB_MAX = 400
    const val PADDING_STEP = 1

    /** 在册占位符全集（回源 `ReaderInfoTemplate.placeholders`）；模板校验只认这一份。 */
    val validPlaceholders: List<String> = ReaderInfoTemplate.placeholders

    /** 已知类型编号 → 面板文案；未知编号回落空串（面板按空槽渲染）。 */
    fun labelOf(tip: Int): String = headerCandidates.firstOrNull { it.tip == tip }?.label
        ?: footerCandidates.firstOrNull { it.tip == tip }?.label
        ?: ""

    /**
     * 模板串里未在册的 `{占位符}` 清单（纯扫描，不改写模板）。
     *
     * 口径：花括号配对扫描（与 `ReaderInfoTemplate.collectTokens` 同套配对规则）；在册占位符
     * 由 [ReaderInfoTemplate.placeholders] 收口；未命中即视为非法占位符，返回原文片段（不含改写）。
     * 渲染层（`InkChromeSix.resolveTemplate`）对含非法占位符的自定义模板回落旧类型原始模板，
     * 未知 `{xxx}` 不上屏；本函数只做识别，供面板标记 / 提示复用。
     *
     * @param template 槽位自定义模板；null / 空白返回空表。
     */
    fun unknownPlaceholders(template: String?): List<String> {
        if (template.isNullOrBlank()) return emptyList()
        val known = validPlaceholders.toSet()
        val unknown = mutableListOf<String>()
        var index = 0
        while (index < template.length) {
            if (template[index] != '{') {
                index++
                continue
            }
            var depth = 0
            var close = -1
            var cursor = index
            while (cursor < template.length) {
                when (template[cursor]) {
                    '{' -> depth++
                    '}' -> {
                        depth--
                        if (depth == 0) {
                            close = cursor
                            break
                        }
                    }
                }
                cursor++
            }
            if (close < 0) break
            val token = template.substring(index, close + 1)
            if (token !in known) unknown.add(token)
            index = close + 1
        }
        return unknown
    }

    /**
     * 勾选项按候选顺序回填三槽；未选槽落 [ReadTipConfig.none]。
     * 超出 [MAX_SLOTS] 的勾选项被舍弃（页眉 / 页脚三槽位的容量边界）。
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
