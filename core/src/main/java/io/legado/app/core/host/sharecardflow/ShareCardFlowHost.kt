package io.legado.app.core.host.sharecardflow

import io.legado.app.core.host.sharecardflow.ExportStage
import io.legado.app.core.host.sharecardflow.ShareEvent
import io.legado.app.core.host.sharecardflow.ShareState
import io.legado.app.core.host.sharecardflow.ShareTemplate
import io.legado.app.core.host.sharecardflow.ShareCardFlowStats
import io.legado.app.core.host.sharecardflow.ShareCardFlowStatsRecorder

/**
 * 分享卡流程宿主三态：Ready / Empty（无摘录）/ Failed（携带 reason，可重试）。
 *
 * 为什么不用阶段枚举代替宿主态：阶段机描述「导出走到哪一步」，宿主态描述「界面该
 * 展示什么兜底」；零摘录与渲染失败是两种交互，必须分流。
 */
sealed interface ShareHostState {

    /** 可导出状态（含 IDLE 待开始）。 */
    data class Ready(
        val snapshot: ShareState,
    ) : ShareHostState

    /** 无摘录：Start 被拒，携带原因码，补摘录后可继续。 */
    data class Empty(
        val snapshot: ShareState,
        val reason: String,
    ) : ShareHostState

    /** 导出失败：携带可读原因，Retry 回上一阶段。 */
    data class Failed(
        val snapshot: ShareState,
        val reason: String,
    ) : ShareHostState
}

/** 事件处置标记：PLAIN 常规；CONSUMED 合法迁移；REJECTED 规则拦截；ILLEGAL 阶段跳步；RETRIED 成功重试。 */
enum class ShareMark {

    PLAIN,
    CONSUMED,
    REJECTED,
    ILLEGAL,
    RETRIED,
}

/**
 * 状态机回执：下一态 + 标记 + 是否被消费 + 可读原因；被拒 / 跳步时阶段保持原样。
 *
 * @property consumed true = 事件被流程合法消费；false = 未消费（拦截 / 非法跳步）。
 */
data class ShareResult(
    val state: ShareHostState,
    val mark: ShareMark,
    val consumed: Boolean,
    val reason: String?,
)

/**
 * 分享卡导出阶段机（纯 JVM，无渲染、无持久化）。
 *
 * 迁移口径（对应派单 §3 判据）：
 * - 阶段只允许 IDLE→RENDERING→SAVING→DONE；跳步 consumed=false 且 stage 不变。
 * - Fail 只能从 RENDERING / SAVING 进 FAILED；Retry 只能从 FAILED 回上一阶段。
 * - 切模板不清空摘录条数；摘录负值钳 0；导出中重复 Start 驳回。
 * - Reset 回 IDLE，保留模板与摘录条数。
 */
class ShareCardFlowHost {

    private var template: ShareTemplate = ShareTemplate.PAPER
    private var stage: ExportStage = ExportStage.IDLE
    private var excerptCount: Int = 0
    private var failedFrom: ExportStage? = null
    private var empty: Boolean = false
    private var reason: String? = null
    private val recorder = ShareCardFlowStatsRecorder()

    /** 投递一个流程事件，返回迁移回执。 */
    fun accept(event: ShareEvent): ShareResult {
        recorder.recordEvent()
        return when (event) {
            is ShareEvent.PickTemplate -> onPickTemplate(event.template)
            is ShareEvent.SetExcerptCount -> onSetExcerptCount(event.n)
            ShareEvent.Start -> onStart()
            ShareEvent.Rendered -> onRendered()
            ShareEvent.Saved -> onSaved()
            is ShareEvent.Fail -> onFail(event.reason)
            ShareEvent.Retry -> onRetry()
            ShareEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): ShareCardFlowStats = recorder.snapshot()

    private fun onPickTemplate(template: ShareTemplate): ShareResult {
        this.template = template
        return result(ShareMark.PLAIN, true, null)
    }

    private fun onSetExcerptCount(n: Int): ShareResult {
        if (n < 0) {
            excerptCount = 0
            recorder.recordClamped()
        } else {
            excerptCount = n
        }
        if (excerptCount > 0) empty = false
        return result(ShareMark.PLAIN, true, null)
    }

    private fun onStart(): ShareResult {
        if (stage == ExportStage.RENDERING || stage == ExportStage.SAVING) {
            recorder.recordRejected()
            return result(ShareMark.REJECTED, false, "导出进行中，重复 Start 被驳回")
        }
        if (stage == ExportStage.FAILED || stage == ExportStage.DONE) {
            recorder.recordIllegal()
            return result(ShareMark.ILLEGAL, false, "当前阶段 $stage 不允许 Start")
        }
        if (excerptCount == 0) {
            empty = true
            reason = "NO_EXCERPT"
            recorder.recordRejected()
            return result(ShareMark.REJECTED, false, "NO_EXCERPT")
        }
        empty = false
        reason = null
        stage = ExportStage.RENDERING
        return result(ShareMark.CONSUMED, true, null)
    }

    private fun onRendered(): ShareResult {
        if (stage != ExportStage.RENDERING) {
            recorder.recordIllegal()
            return result(ShareMark.ILLEGAL, false, "阶段 $stage 不接收 Rendered")
        }
        stage = ExportStage.SAVING
        return result(ShareMark.CONSUMED, true, null)
    }

    private fun onSaved(): ShareResult {
        if (stage != ExportStage.SAVING) {
            recorder.recordIllegal()
            return result(ShareMark.ILLEGAL, false, "阶段 $stage 不接收 Saved")
        }
        stage = ExportStage.DONE
        return result(ShareMark.CONSUMED, true, null)
    }

    private fun onFail(failReason: String): ShareResult {
        if (stage != ExportStage.RENDERING && stage != ExportStage.SAVING) {
            recorder.recordIllegal()
            return result(ShareMark.ILLEGAL, false, "阶段 $stage 不接收 Fail")
        }
        failedFrom = stage
        stage = ExportStage.FAILED
        reason = failReason
        return result(ShareMark.CONSUMED, true, failReason)
    }

    private fun onRetry(): ShareResult {
        if (stage != ExportStage.FAILED) {
            recorder.recordIllegal()
            return result(ShareMark.ILLEGAL, false, "非 FAILED 态不允许 Retry")
        }
        stage = failedFrom ?: ExportStage.RENDERING
        failedFrom = null
        reason = null
        recorder.recordRetried()
        return result(ShareMark.RETRIED, true, null)
    }

    private fun onReset(): ShareResult {
        stage = ExportStage.IDLE
        failedFrom = null
        empty = false
        reason = null
        return result(ShareMark.PLAIN, true, null)
    }

    private fun snapshot(): ShareState = ShareState(template, stage, excerptCount)

    private fun result(mark: ShareMark, consumed: Boolean, failReason: String?): ShareResult {
        val state: ShareHostState = when {
            stage == ExportStage.FAILED -> ShareHostState.Failed(snapshot(), reason ?: failReason.orEmpty())
            empty -> ShareHostState.Empty(snapshot(), reason ?: failReason.orEmpty())
            else -> ShareHostState.Ready(snapshot())
        }
        return ShareResult(state, mark, consumed, failReason)
    }
}
