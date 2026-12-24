package io.legado.app.ui.book.read.ink

import io.legado.app.model.isContentLoadFailurePlaceholder
import io.legado.app.ui.book.read.page.entities.TextChapter

/**
 * 离线兜底三输入 → [InkOfflinePolicy.OfflineOutcome] 的派生收口（长计划 N-022 接线层）。
 *
 * 为什么本件独立成件：策略件 [InkOfflinePolicy] 只吃布尔 / 整数纯输入，刻意不碰模型与网络；
 * 本件负责把 [io.legado.app.model.ReadBook] 既有状态源派生为这三个纯输入，Compose 壳与
 * 控制器都从这里取口径，不在各自面板里拼第二份失败判定，避免两处口径漂移。
 *
 * 三输入来源（真值不镜像，全部现读既有单源）：
 *  - online：网络在线态，由装配层读 `NetworkUtils.isAvailable()` 后传入（本件不查网络，
 *    保证纯函数可离线单测）；
 *  - cachedPageCount：当前章页表条数，派生自 [TextChapter.pageSize]；
 *  - failed：仓内没有独立 failed 布尔，由既有失败信号派生，见 [chapterFailed]。
 */
object InkOfflineFallback {

    /**
     * 本章已缓存可读页数：当前章页表条数（[TextChapter.pageSize] 即 pages.size）；
     * 章未就绪回落 0，由策略件再夹负。
     */
    fun cachedPageCount(chapter: TextChapter?): Int = chapter?.pageSize ?: 0

    /**
     * 本次载章是否失败。
     *
     * 为什么是这两条信号而不是「msg 非空」：[io.legado.app.model.ReadBook.msg] 同一字段
     * 混着「加载中 / 更新目录中 / 自动换源」等状态文案与真正错误，按非空判会把加载态误报成
     * 离线故障（策略件注释：离线但本章已在手不算故障）。本件只认两条既有失败信号：
     *  1. 当前章失败计数大于 0（`downloadFailChapters`，CacheBook.onError 累加、成功即清除）；
     *  2. 章内容是既有失败占位文案（[isContentLoadFailurePlaceholder]），或目录失败前缀。
     * 加载 / 换源等状态文案两条都不命中，failed 保持 false。
     *
     * @param msg ReadBook 当前提示文案；blank 视为无信号。
     * @param failCount 当前章在 `downloadFailChapters` 中的连续失败计数。
     */
    fun chapterFailed(msg: String?, failCount: Int): Boolean {
        if (failCount > 0) return true
        if (msg.isNullOrBlank()) return false
        // 既有占位判定复用模型层同一口径，不在本件另造前缀清单。
        if (msg.isContentLoadFailurePlaceholder()) return true
        // 目录载入失败前缀（ReadBookViewModel 回灌 "LoadTocError:..."）；其余状态文案不判失败。
        return msg.startsWith("LoadTocError:")
    }

    /**
     * 三输入汇总后交策略件裁决；纯函数，不读网络、不读模型字段，可离线单测。
     *
     * @param online 装配层从网络单源现读；@param chapter 当前章；@param failCount 本章失败计数；
     * @param msg ReadBook 当前提示文案。
     */
    fun evaluate(
        online: Boolean,
        chapter: TextChapter?,
        failCount: Int,
        msg: String?,
    ): InkOfflinePolicy.OfflineOutcome = InkOfflinePolicy.decide(
        online = online,
        cachedPageCount = cachedPageCount(chapter),
        failed = chapterFailed(msg, failCount),
    )
}
