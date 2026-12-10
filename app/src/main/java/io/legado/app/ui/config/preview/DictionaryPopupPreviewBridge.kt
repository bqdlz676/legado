package io.legado.app.ui.config.preview

import io.legado.app.core.host.dictionarypopup.DictMark
import io.legado.app.core.host.dictionarypopup.DictResult
import io.legado.app.core.host.dictionarypopup.DictStage
import io.legado.app.core.host.dictionarypopup.DictionaryEvent
import io.legado.app.core.host.dictionarypopup.DictionaryPopupHost
import io.legado.app.core.host.dictionarypopup.DictionaryPopupStats
import io.legado.app.core.host.dictionarypopup.PopupPhase

/**
 * 词典弹窗状态对照桥（纯 JVM，无 Android / Compose 依赖）。
 *
 * 职责边界：
 *  - 只把面板上的手动操作翻译成 core `dictionarypopup` 事件；加载 / 去重 / STALE 丢弃 /
 *    本地缓存复用等迁移规则全部收口在 [DictionaryPopupHost]，本桥不复制状态机。
 *  - 对照口径：app 既有查词流（DictDialog / DictViewModel）是「规则库加载 + 按规则异步检索」，
 *    没有加载中去重、STALE 结果丢弃与本地缓存复用；本面板只可视化 core 状态机，
 *    不接入、不改写既有查词链路。
 */
class DictionaryPopupPreviewBridge(
    private val host: DictionaryPopupHost = DictionaryPopupHost(),
) {

    /** 提交一次查询（空词由 core 拒绝）。 */
    fun query(word: String) {
        host.dispatch(DictionaryEvent.Query(word))
    }

    /** 数据源回送一条释义结果；释义列表为空由 core 按未查到处理。 */
    fun deliverResult(word: String, phonetic: String?, definitions: List<String>, source: String) {
        host.dispatch(
            DictionaryEvent.Result(DictResult(word = word, phonetic = phonetic, definitions = definitions, source = source)),
        )
    }

    /** 本次查询超时（仅 LOADING 相位有效）。 */
    fun timeout() {
        host.dispatch(DictionaryEvent.Timeout)
    }

    /** 失败后重试当前词（仅 FAILED 相位有效）。 */
    fun retry() {
        host.dispatch(DictionaryEvent.Retry)
    }

    /** 收起弹窗；本地缓存保留不清（core 口径）。 */
    fun dismiss() {
        host.dispatch(DictionaryEvent.Dismiss)
    }

    /** 当前状态只读快照。 */
    fun snapshot(): DictionaryPopupView = DictionaryPopupView(
        phase = host.phase,
        stage = host.stage,
        currentQuery = host.currentQuery,
        result = host.result,
        lastMark = host.lastMark,
        reason = reasonOf(host.lastMark),
        stats = host.stats,
    )

    private fun reasonOf(mark: DictMark): String? = when (mark) {
        DictMark.REJECTED -> "空词查询被拒绝，相位与负载不变"
        DictMark.INVALID -> "当前相位下该事件非法，状态不变"
        DictMark.PLAIN, DictMark.DEDUP, DictMark.STALE, DictMark.CACHED -> null
    }
}

/**
 * 一帧弹窗状态对照视图（app 上屏模型，纯数据）。
 *
 * @property phase 弹窗五相位：IDLE / LOADING / READY / NOT_FOUND / FAILED。
 * @property stage core 显式四态。
 * @property currentQuery 当前查询词；超时 / 重试路径保留不清。
 * @property result 当前结果快照；无结果为 null。
 * @property lastMark 最近一次事件的处置标记。
 * @property reason 被拒 / 非法落点的人读原因；常规态为 null。
 * @property stats core 累计统计只读快照。
 */
data class DictionaryPopupView(
    val phase: PopupPhase,
    val stage: DictStage,
    val currentQuery: String?,
    val result: DictResult?,
    val lastMark: DictMark,
    val reason: String?,
    val stats: DictionaryPopupStats,
)
