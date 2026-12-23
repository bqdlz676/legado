package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.pageheader.HeaderEvent
import io.legado.app.core.host.pageheader.HeaderMark
import io.legado.app.core.host.pageheader.HeaderStage
import io.legado.app.core.host.pageheader.HeaderState
import io.legado.app.core.host.pageheader.PageheaderHost
import io.legado.app.core.host.pageheader.HeaderStats

/**
 * 页眉装配 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把阅读页页眉输入（书名 / 章节名 / 章序 / 屏宽 / 字号）翻译成 core [PageheaderHost]
 * 装配事件；槽位取舍、锚点段截断、四态迁移规则收口在 core，本桥不抄第二份。
 *
 * 口径适配（桥层裁决，不改 core、不改 app 既有断言）：
 * - app 模板占位（`{书名}` / `{章节}`）由既有 `ReaderInfoTemplate` 做字面占位替换；
 *   core 负责窄槽下的段取舍与截断位计算。桥层只把两段文本与章序喂给 core，不重写模板语法。
 * - 章序口径：app 章序为 0 基，core `chapterOrder ≥ 1` 才渲染「第 N 章」。桥层 [assemble]
 *   接收 app 0 基章序，入 core 前 +1；章序 < 0 按无章序（0）收。
 * - 屏宽 / 字号单位：core 按「字符槽 = 屏宽 px / 字号 px」整数算术；桥层直传 px，不在
 *   桥内做 sp↔px 换算（换算在壳层密度处完成）。
 */
class PageHeaderBridge(
    private val host: PageheaderHost = PageheaderHost(),
) {

    /**
     * 装配页眉。
     *
     * @param bookName 书名原文；空白由 core 忽略。
     * @param chapterName 章节名原文；空白由 core 忽略。
     * @param chapterIndex0 app 0 基章序；< 0 视为无章序。
     * @param screenWidthPx 屏宽 px（core 据此算可用字符槽）。
     * @param fontSizePx 字号 px；≤ 0 由 core 判 Invalid。
     * @param nowMs 事件时间戳（core 口径入参，只用整数）。
     */
    fun assemble(
        bookName: String,
        chapterName: String,
        chapterIndex0: Int,
        screenWidthPx: Int,
        fontSizePx: Int,
        nowMs: Long = 0L,
    ): HeaderState {
        val order = if (chapterIndex0 >= 0) chapterIndex0 + 1 else 0
        return host.dispatch(
            HeaderEvent.Assemble(
                bookName = bookName,
                chapterName = chapterName,
                chapterOrder = order,
                screenWidth = screenWidthPx,
                fontSize = fontSizePx,
                nowMs = nowMs,
            ),
        )
    }

    /** 装配途中报错；已有段保留不回滚。 */
    fun fail(reason: String): HeaderState = host.dispatch(HeaderEvent.Fail(reason))

    /** 复位到初始快照；累计统计不清零。 */
    fun reset(): HeaderState = host.dispatch(HeaderEvent.Reset)

    /** 已装配文本（core 取舍 / 截断后的结果）。 */
    fun composed(): String = host.state.composed

    /** 保留段（角色 / 原文 / 保留字符数 / 截断位 / 是否截断）。 */
    fun segments(): List<io.legado.app.core.host.pageheader.HeaderSegment> = host.state.segments

    /** 被裁掉的段角色清单。 */
    fun droppedRoles(): List<String> = host.state.droppedRoles

    /** 宿主显式状态枚举。 */
    fun stage(): HeaderStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): HeaderMark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): HeaderStats = host.stats
}
