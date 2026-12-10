package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.pagefooter.FooterEvent
import io.legado.app.core.host.pagefooter.FooterMark
import io.legado.app.core.host.pagefooter.FooterStage
import io.legado.app.core.host.pagefooter.FooterState
import io.legado.app.core.host.pagefooter.PagefooterHost
import io.legado.app.core.host.pagefooter.FooterStats
import kotlin.math.roundToInt

/**
 * 页脚装配 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把阅读页页脚输入（当前页 / 总页 / 章内进度 / 剩余分钟 / 屏宽 / 字号）翻译成
 * core [PagefooterHost] 装配事件；页码 / 进度 / 剩余分钟的优先级取舍、锚点段截断、
 * 四态迁移规则收口在 core，本桥不抄第二份。
 *
 * 口径适配（桥层裁决，不改 core、不改 app 既有断言）：
 * - 进度单位：app 章内进度为 0f..1f 浮点；core [chapterProgress] 为千分比整数 0..1000。
 *   桥层 [progressPerMille] 做换算：`(progressFloat * 1000).roundToInt().coerceIn(0, 1000)`，
 *   入 core 前夹到合法域；core 展示百分比 = 千分比 * 100 / 1000 整数算术。
 * - 页码 / 剩余分钟直传整数；屏宽 / 字号单位同页眉桥：px 直传，sp↔px 换算在壳层密度处。
 * - app 模板占位（`{页码}` / `{总页数}` / `{阅读进度}`）仍由既有 `ReaderInfoTemplate`
 *   做字面替换；core 只负责窄槽取舍与截断位。
 */
class PageFooterBridge(
    private val host: PagefooterHost = PagefooterHost(),
) {

    /** 浮点进度 → core 千分比整数（0..1000）。 */
    fun progressPerMille(progressFloat: Float): Int =
        (progressFloat.coerceIn(0f, 1f) * 1000f).roundToInt().coerceIn(0, 1000)

    /**
     * 装配页脚。
     *
     * @param currentPage 当前页（core 标签 `p{current}/{total}`）。
     * @param totalPages 总页数；0 由 core 落 Empty。
     * @param chapterProgressFloat 章内进度 0f..1f；桥层折千分比。
     * @param remainMinutes 剩余阅读分钟；< 0 由 core 判 Invalid。
     * @param screenWidthPx 屏宽 px。
     * @param fontSizePx 字号 px；≤ 0 由 core 判 Invalid。
     * @param nowMs 事件时间戳。
     */
    fun assemble(
        currentPage: Int,
        totalPages: Int,
        chapterProgressFloat: Float,
        remainMinutes: Int,
        screenWidthPx: Int,
        fontSizePx: Int,
        nowMs: Long = 0L,
    ): FooterState = host.dispatch(
        FooterEvent.Assemble(
            currentPage = currentPage,
            totalPages = totalPages,
            chapterProgress = progressPerMille(chapterProgressFloat),
            remainMinutes = remainMinutes,
            screenWidth = screenWidthPx,
            fontSize = fontSizePx,
            nowMs = nowMs,
        ),
    )

    /** 装配途中报错；已有进度保留不回滚。 */
    fun fail(reason: String): FooterState = host.dispatch(FooterEvent.Fail(reason))

    /** 复位到初始快照；累计统计不清零。 */
    fun reset(): FooterState = host.dispatch(FooterEvent.Reset)

    /** 已装配文本（core 取舍 / 截断后的结果）。 */
    fun composed(): String = host.state.composed

    /** 保留段（角色 / 原文 / 保留字符数 / 截断位 / 是否截断）。 */
    fun segments(): List<io.legado.app.core.host.pagefooter.FooterSegment> = host.state.segments

    /** 被裁掉的段角色清单。 */
    fun droppedRoles(): List<String> = host.state.droppedRoles

    /** 宿主显式状态枚举。 */
    fun stage(): FooterStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): FooterMark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): FooterStats = host.stats
}
