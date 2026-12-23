package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.readprogress.ProgressEvent
import io.legado.app.core.host.readprogress.ProgressMark
import io.legado.app.core.host.readprogress.ProgressStage
import io.legado.app.core.host.readprogress.ProgressState
import io.legado.app.core.host.readprogress.ReadProgressHost
import io.legado.app.core.host.readprogress.ReadProgressStats
import io.legado.app.core.host.readprogress.VolumePlan

/**
 * 在读进度 app ↔ core 接线桥（纯 JVM，无容器 / Dispatcher / 时钟依赖）。
 *
 * 职责：把分卷计划与当前章页位置调用面翻译成 core [ReadProgressHost] 事件；总进度 /
 * 剩余页 / 分卷进度加权、越界钳制、缺卷占位、四态迁移规则全部收口在 core，本桥不抄第二份。
 *
 * 口径适配（桥层裁决，不改 core、不改 app 既有断言）：
 * - core 章 / 页下标为 0 基；app 侧 [Book.readProgress] 同样按 0 基章序取章进度，
 *   本桥 [update] 直传 0 基下标；[updateByChapterOrder] 接收 app 1 基章序（第 1 章 = 1），
 *   入 core 前减 1 折算为 0 基。
 * - core 末章末页进度只能到 (n-1)/n；app 既有展示口径「末章读完 = 1f」。
 *   章级展示进度由 [appChapterProgress] 在桥层按 app 公式收口（见下），core 侧百分比 /
 *   剩余页 / 钳制标记仍直回 core 快照，不做第二套钳制。
 *
 * 持有方式：本桥为无状态装配单元，每次计算经构造缝起新桥；Host 为桥内部私有字段，
 * 构造缝可在测试替换。事件单向流进 [host.dispatch]，快照经只读访问器回读。
 */
class ReadProgressBridge(
    private val host: ReadProgressHost = ReadProgressHost(),
) {

    /** 给出分卷阅读计划；空清单表示未设计划。 */
    fun setPlan(volumes: List<VolumePlan>): ProgressState =
        host.dispatch(ProgressEvent.SetPlan(volumes))

    /** 报告当前全局章下标（0 基）与章内页下标（0 基）；越界下标由 Host 钳到合法域。 */
    fun update(chapterIndex: Int, pageInChapter: Int): ProgressState =
        host.dispatch(ProgressEvent.Update(chapterIndex, pageInChapter))

    /**
     * app 1 基章序入口：第 [chapterOrder1] 章（1 基）折算为 core 0 基章下标再入事件。
     * 1 基序号 ≤ 0 视为未起读，core 侧按 0 基首章收；越界由 core 钳到末章。
     */
    fun updateByChapterOrder(chapterOrder1: Int, pageInChapter: Int): ProgressState =
        update((chapterOrder1 - 1).coerceAtLeast(0), pageInChapter)

    /** 数据源报缺 / 报错，携带原因。 */
    fun dataMissing(reason: String): ProgressState =
        host.dispatch(ProgressEvent.DataMissing(reason))

    /**
     * app 展示口径章进度（对齐 [io.legado.app.help.book.BookExtensions.readProgress]）：
     *  - 未起读（章序 0 且章内位置 0）→ null；
     *  - 总章数 ≤ 1：已起读 → 1f；
     *  - 其余：章序 / (总章数 - 1)，夹回 [0f, 1f]。
     * 本公式只在桥层 app 展示面收口；core 百分比 / 剩余页口径以 [snapshot] 为准。
     */
    fun appChapterProgress(
        chapterIndex0: Int,
        totalChapters: Int,
        pageInChapter: Int,
    ): Float? {
        if (totalChapters <= 0) return null
        if (chapterIndex0 == 0 && pageInChapter == 0) return null
        if (totalChapters <= 1) return 1f
        return (chapterIndex0.toFloat() / (totalChapters - 1)).coerceIn(0f, 1f)
    }

    /** 当前进度只读快照（core 口径：百分比 / 剩余页 / 分卷占位）。 */
    fun snapshot(): ProgressState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): ProgressStage = host.stage

    /** 最近一次事件处置标记。 */
    fun lastMark(): ProgressMark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): ReadProgressStats = host.stats
}
