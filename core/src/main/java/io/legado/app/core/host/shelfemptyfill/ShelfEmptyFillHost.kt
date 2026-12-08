package io.legado.app.core.host.shelfemptyfill

import io.legado.app.core.host.shelfemptyfill.EmptyHint
import io.legado.app.core.host.shelfemptyfill.EmptyReason
import io.legado.app.core.host.shelfemptyfill.EmptyState
import io.legado.app.core.host.shelfemptyfill.ShelfEmptyFillEvent
import io.legado.app.core.host.shelfemptyfill.ShelfEmptyFillMark
import io.legado.app.core.host.shelfemptyfill.ShelfEmptyFillStage
import io.legado.app.core.host.shelfemptyfill.ShelfEmptyFillStats
import io.legado.app.core.host.shelfemptyfill.ShelfEmptyFillStatsRecorder

/**
 * 状态机回执：下一态 + 标记 + 可读原因；被拒时状态保持原样。
 *
 * @param state 迁移后的空态快照
 * @param mark 判定标记；INVALID / REJECTED 时 [reason] 非空
 * @param reason 拦截原因；正常通过为 null
 */
data class ShelfEmptyFillResult(
    val state: EmptyState,
    val mark: ShelfEmptyFillMark,
    val reason: String?,
)

/** 内置兜底文案条目：标题 + 正文 + 按钮标签；全部写死，不读外部资源。 */
private data class BuiltIn(
    val title: String,
    val body: String,
    val actionLabel: String?,
)

/** 重试达到该次数后，正文追加升级提示。 */
private const val ESCALATE_AT = 3

/**
 * 书架空态状态机（纯 JVM，无渲染、无系统时钟）。
 * 为什么这样做：五种原因文案与可操作判定收口在本类统一迁移，视觉层只发事件不就地拼提示，
 * 避免同一原因在不同页面出现两套说法；不依赖系统时钟，重试次数由事件累计。
 *
 * 迁移口径：
 * - 五种原因各配一套内置文案；按钮标签仅断网 / 扫描失败为「重试」，其余为 null。
 * - Retry 只在可操作态（hint 带按钮标签）有效；不可操作态一律驳回不动。
 * - retryCount 每次有效重试累加；达到 [ESCALATE_AT] 后正文追加升级提示，只计一次。
 * - Clear 清空原因与文案，但保留 retryCount；Reset 回到初始空态，累计统计不清零。
 * - Failed 态为终端语义：除 Clear / Reset 外的事件一律驳回不动。
 */
class ShelfEmptyFillHost {

    private var reason: EmptyReason? = null
    private var hint: EmptyHint? = null
    private var retryCount: Int = 0
    private var hasInvalid: Boolean = false
    private var failed: Boolean = false
    private val recorder = ShelfEmptyFillStatsRecorder()

    /** 投递一个空态事件，返回迁移回执。 */
    fun accept(event: ShelfEmptyFillEvent): ShelfEmptyFillResult {
        recorder.recordEvent()
        return when (event) {
            is ShelfEmptyFillEvent.SetReason -> onSetReason(event.reason)
            is ShelfEmptyFillEvent.Clear -> onClear()
            is ShelfEmptyFillEvent.Retry -> onRetry()
            is ShelfEmptyFillEvent.Fail -> onFail(event.reason)
            is ShelfEmptyFillEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): ShelfEmptyFillStats = recorder.snapshot()

    /** 当前空态只读快照。 */
    fun state(): EmptyState = EmptyState(reason, hint, retryCount)

    /** 当前宿主显式状态。 */
    fun stage(): ShelfEmptyFillStage = refreshStage()

    /** 当前空态是否可操作（带按钮标签）。 */
    fun actionable(): Boolean = hint?.actionLabel != null

    private fun onSetReason(reason: EmptyReason): ShelfEmptyFillResult {
        failedGuard()?.let { return it }
        this.reason = reason
        this.hint = rebuildHint(reason)
        return ShelfEmptyFillResult(state(), ShelfEmptyFillMark.OK, null)
    }

    private fun onRetry(): ShelfEmptyFillResult {
        failedGuard()?.let { return it }
        val current = hint
        if (current == null || current.actionLabel == null) {
            recorder.recordRejected()
            return ShelfEmptyFillResult(state(), ShelfEmptyFillMark.REJECTED, "当前空态不可操作，重试被驳回")
        }
        retryCount += 1
        if (retryCount == ESCALATE_AT) {
            recorder.recordEscalated()
        }
        this.hint = rebuildHint(reason ?: current.reason)
        return ShelfEmptyFillResult(state(), ShelfEmptyFillMark.OK, null)
    }

    private fun onFail(raw: EmptyReason?): ShelfEmptyFillResult {
        if (raw == null) {
            recorder.recordInvalid()
            hasInvalid = true
            reason = EmptyReason.NO_BOOKS
            hint = rebuildHint(EmptyReason.NO_BOOKS)
            return ShelfEmptyFillResult(state(), ShelfEmptyFillMark.INVALID, "失败原因缺失，兜底为无书")
        }
        failed = true
        reason = raw
        hint = rebuildHint(raw)
        return ShelfEmptyFillResult(state(), ShelfEmptyFillMark.OK, null)
    }

    private fun onClear(): ShelfEmptyFillResult {
        reason = null
        hint = null
        failed = false
        return ShelfEmptyFillResult(state(), ShelfEmptyFillMark.OK, null)
    }

    private fun onReset(): ShelfEmptyFillResult {
        reason = null
        hint = null
        retryCount = 0
        hasInvalid = false
        failed = false
        return ShelfEmptyFillResult(state(), ShelfEmptyFillMark.OK, null)
    }

    /** Failed 态拦截：除 Clear / Reset 外一律驳回；返回 null 表示不在 Failed 态。 */
    private fun failedGuard(): ShelfEmptyFillResult? {
        if (!failed) return null
        recorder.recordRejected()
        return ShelfEmptyFillResult(state(), ShelfEmptyFillMark.REJECTED, "失败态，事件被驳回")
    }

    private fun refreshStage(): ShelfEmptyFillStage = when {
        failed -> ShelfEmptyFillStage.Failed
        reason == null -> ShelfEmptyFillStage.Empty
        hasInvalid -> ShelfEmptyFillStage.Degraded
        else -> ShelfEmptyFillStage.Ready
    }

    private fun rebuildHint(reason: EmptyReason): EmptyHint {
        val builtIn = builtIn(reason)
        val body = if (retryCount >= ESCALATE_AT) {
            builtIn.body + "；多次失败，请检查网络"
        } else {
            builtIn.body
        }
        return EmptyHint(reason, builtIn.title, body, builtIn.actionLabel)
    }

    private fun builtIn(reason: EmptyReason): BuiltIn = when (reason) {
        EmptyReason.NO_BOOKS -> BuiltIn("书架还是空的", "去书城找几本喜欢的书吧", null)
        EmptyReason.LOADING -> BuiltIn("正在加载书架", "书目整理中，稍候片刻", null)
        EmptyReason.NETWORK_DOWN -> BuiltIn(
            "网络连接不可用",
            "当前离线，书架数据可能未更新",
            "重试",
        )
        EmptyReason.SCAN_FAILED -> BuiltIn(
            "书架扫描失败",
            "本地书籍索引未能建立",
            "重试",
        )
        EmptyReason.FILTER_EMPTY -> BuiltIn("没有匹配的书", "调整筛选条件后再看看", null)
    }
}
