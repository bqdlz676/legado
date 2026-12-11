package io.legado.app.ui.book.read.ink

import io.legado.app.service.BaseReadAloudService

/**
 * 朗读高亮投影纯 JVM 件（对账 A-1、A-2、A-3、E-7）。
 *
 * 口径回源旧面：
 *  - 页级高亮 `TextPage.upPageAloudSpan(aloudSpanStart)` 按章内偏移逐行 / 列点亮；
 *  - 段落高亮 `BaseReadAloudService.currentParagraphHighlight()` 仅播放中且段落仍属当前播放才返回；
 *  - 空闲 / 暂停 / 跨章清空高亮；语速 / 音色状态仍读既有 `AppConfig` / 书籍配置。
 *
 * 本件只把音频服务状态快照投影为高亮区间，**只订阅既有音频服务状态流，不新造播放器、
 * 不另起 TTS 会话**；运行态改写仍走既有 `ReadAloud` 通道。
 */

/** 朗读服务状态快照（章 / 段 / 偏移均为既有服务真值，本件不存第二份进度镜像）。 */
data class AloudSnapshot(
    val isRun: Boolean,
    val paused: Boolean,
    val chapterIndex: Int,
    val chapterUrl: String,
    val itemId: String,
    val chapterStart: Int,
) {
    /** 是否处于可高亮的播放态：服务在跑、未暂停、章内偏移有效。 */
    val active: Boolean get() = isRun && !paused && chapterStart >= 0
}

/** 单行高亮区间（段落文本 UTF-16 偏移，半开区间）。 */
data class AloudSpan(
    val lineIndex: Int,
    val startOffset: Int,
    val endOffset: Int,
)

object InkAloudHighlightCore {

    /** 播放态裁决：服务在跑且未暂停且偏移有效。 */
    fun isActive(snapshot: AloudSnapshot): Boolean = snapshot.active

    /**
     * 行内高亮区间。
     *
     * 口径对齐旧 `upPageAloudSpan`：
     *  - 朗读偏移落在本行内：点亮偏移之后的列；
     *  - 朗读偏移早于本行起点：整行点亮（上段延续到本行）；
     *  - 朗读偏移晚于本行终点：本行不点亮。
     *
     * @param lineChapterStart 本行首字在章内的偏移。
     */
    fun spanForLine(
        snapshot: AloudSnapshot,
        lineIndex: Int,
        lineText: String,
        lineChapterStart: Int,
    ): AloudSpan? {
        if (!snapshot.active) return null
        val lineLength = lineText.length
        if (lineLength == 0) return null
        val start = snapshot.chapterStart
        when {
            start < lineChapterStart ->
                return AloudSpan(lineIndex, 0, lineLength)
            start < lineChapterStart + lineLength ->
                return AloudSpan(
                    lineIndex,
                    (start - lineChapterStart).coerceIn(0, lineLength),
                    lineLength,
                )
            else -> return null
        }
    }

    /**
     * 段落高亮是否应回灌：播放态且章序号 / 章 url / 段 itemId 与当前阅读上下文一致。
     * 对齐旧 `currentParagraphHighlight()` 的一致性校验口径。
     */
    fun shouldHighlight(
        snapshot: AloudSnapshot,
        chapterIndex: Int,
        chapterUrl: String,
        itemId: String,
    ): Boolean {
        if (!snapshot.active) return false
        return snapshot.chapterIndex == chapterIndex &&
            snapshot.chapterUrl == chapterUrl &&
            snapshot.itemId == itemId
    }
}

/**
 * 既有音频服务状态快照适配器：从 `BaseReadAloudService` 既有静态状态读入 [AloudSnapshot]。
 * 不启动 / 停止服务，不改写运行态；服务未就绪时返回空闲快照。
 */
object InkAloudSnapshotAdapter {

    /** 读取当前服务快照；无活动段落高亮时回退章游标快照。 */
    fun current(): AloudSnapshot {
        val highlight = BaseReadAloudService.currentParagraphHighlight()
        return AloudSnapshot(
            isRun = BaseReadAloudService.isRun,
            paused = BaseReadAloudService.pause,
            chapterIndex = BaseReadAloudService.readAloudChapterIndex,
            chapterUrl = highlight?.chapterUrl.orEmpty(),
            itemId = highlight?.itemId.orEmpty(),
            chapterStart = BaseReadAloudService.readAloudChapterStart,
        )
    }
}
