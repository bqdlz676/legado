package io.legado.app.ui.config.preview

import io.legado.app.core.host.ttsqueue.QueueEvent
import io.legado.app.core.host.ttsqueue.QueueItem
import io.legado.app.core.host.ttsqueue.QueueMark
import io.legado.app.core.host.ttsqueue.QueueStage
import io.legado.app.core.host.ttsqueue.TtsqueueHost
import io.legado.app.core.host.ttsqueue.TtsqueueStats

/**
 * 朗读队列查看器桥（纯 JVM，无 Android / Compose 依赖）。
 *
 * 职责边界：
 *  - 只把面板的载入 / 取下一条 / 打断 / 恢复动作翻译成 core `ttsqueue` 事件；
 *    队内排序、出队首条、打断挂起、跨章出队与恢复口径全部收口在 [TtsqueueHost]，本桥不复制规则。
 *  - 对照口径：app 既有朗读链路（help/TTS.kt）按段落顺序播报，没有「章下标 + 偏移」排序、
 *    打断挂起与跨章出队这一层；本面板只展示 core 队列状态与处置标记，不改写既有播放链路。
 */
class TtsqueuePreviewBridge(
    private val host: TtsqueueHost = TtsqueueHost(),
) {

    /** 载入面板样例条目（app 侧演示数据，不回写 core、不替代系统引擎枚举）。 */
    fun loadSample() {
        SampleItems.forEach { host.dispatch(QueueEvent.Enqueue(it)) }
    }

    /** 录入一条朗读条目；非法条目由 core 落 Failed，本桥不兜底。 */
    fun enqueue(item: QueueItem) {
        host.dispatch(QueueEvent.Enqueue(item))
    }

    /** 取下一条朗读条目；[nowMs] 由面板传入，core 不读系统钟。 */
    fun next(nowMs: Long) {
        host.dispatch(QueueEvent.Next(nowMs))
    }

    /** 打断当前朗读，条目挂起等待恢复。 */
    fun interrupt(nowMs: Long) {
        host.dispatch(QueueEvent.Interrupt(nowMs))
    }

    /** 从挂起条目恢复朗读。 */
    fun resume(nowMs: Long) {
        host.dispatch(QueueEvent.Resume(nowMs))
    }

    /** 复位到初始快照（累计统计不清零）。 */
    fun reset() {
        host.dispatch(QueueEvent.Reset)
    }

    /** 当前队列快照只读视图。 */
    fun snapshot(): TtsqueuePreviewView {
        val state = host.state
        return TtsqueuePreviewView(
            items = state.items,
            current = state.current,
            held = state.held,
            interrupted = state.interrupted,
            loaded = state.loaded,
            stage = host.stage,
            reason = host.reason,
            lastMark = host.lastMark,
            lastHint = host.lastHint,
            stats = host.stats,
        )
    }

    companion object {

        /** 面板样例条目：同章两段 + 跨章一段，覆盖排序与跨章出队口径。 */
        val SampleItems: List<QueueItem> = listOf(
            QueueItem(itemId = "q1", chapterIndex = 0, offset = 0, text = "序章开场第一段"),
            QueueItem(itemId = "q2", chapterIndex = 0, offset = 240, text = "序章中段第二段"),
            QueueItem(itemId = "q3", chapterIndex = 1, offset = 0, text = "第一章开场第三段"),
        )
    }
}

/**
 * 一帧朗读队列对照视图（app 上屏模型，纯数据）。
 *
 * @property items 队列剩余条目（按章下标、章内偏移升序）。
 * @property current 当前朗读条目；无则 null。
 * @property held 打断时挂起的条目；无则 null。
 * @property interrupted 是否处于打断挂起状态。
 * @property loaded 是否已载入过条目。
 * @property stage core 显式四态。
 * @property reason Failed 携带原因；常规态为 null。
 * @property lastMark 最近一次事件处置标记。
 * @property lastHint 最近一次可读提示码；无则 null。
 * @property stats core 累计统计只读快照。
 */
data class TtsqueuePreviewView(
    val items: List<QueueItem>,
    val current: QueueItem?,
    val held: QueueItem?,
    val interrupted: Boolean,
    val loaded: Boolean,
    val stage: QueueStage,
    val reason: String?,
    val lastMark: QueueMark,
    val lastHint: String?,
    val stats: TtsqueueStats,
)
