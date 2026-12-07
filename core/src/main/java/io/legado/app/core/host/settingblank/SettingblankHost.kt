package io.legado.app.core.host.settingblank

import io.legado.app.core.host.settingblank.BlankAdvice
import io.legado.app.core.host.settingblank.BlankEvent
import io.legado.app.core.host.settingblank.BlankKind
import io.legado.app.core.host.settingblank.BlankMark
import io.legado.app.core.host.settingblank.BlankPanel
import io.legado.app.core.host.settingblank.BlankStage
import io.legado.app.core.host.settingblank.BlankState
import io.legado.app.core.host.settingblank.SettingblankStats
import io.legado.app.core.host.settingblank.SettingblankStatsRecorder

/**
 * 空态显式四态：Ready / Degraded / Empty / Failed。
 *
 * 为什么不用 null 或空列表代替状态：未判定、装配成功但建议池为空回退内置建议、
 * 数据缺失是三种交互分流（空架位 vs 正常上屏 + 弱兜底 vs 错误回填），视觉层必须按态区分。
 */
sealed interface BlankHostState {

    /** 面板按建议池装配完成，建议全部来自供给方。 */
    data class Ready(
        val snapshot: BlankState,
    ) : BlankHostState

    /** 建议池为空，回退内置建议；[fallbackKeys] 给出内置建议动作标识序列。 */
    data class Degraded(
        val snapshot: BlankState,
        val fallbackKeys: List<String>,
    ) : BlankHostState

    /** 尚未判定场景；面板为内置基线，链路正常。 */
    data class Empty(
        val snapshot: BlankState,
    ) : BlankHostState

    /** 数据缺失：携带可读原因码，等待下一次判定回执恢复。 */
    data class Failed(
        val reasonCode: String,
        val snapshot: BlankState,
    ) : BlankHostState
}

/** 事件回执标记：OK 正常通过；INVALID 被规则拦截，状态不动。 */
enum class BlankMark {

    OK,
    INVALID,
}

/**
 * 状态机回执：下一态 + 标记 + 可读原因码；被拒时状态保持原样。
 *
 * @param state 迁移后的空态
 * @param mark 判定标记；INVALID 时 [reasonCode] 非空
 * @param reasonCode 拦截原因码；正常通过为空串
 */
data class BlankResult(
    val state: BlankHostState,
    val mark: BlankMark,
    val reasonCode: String,
)

/**
 * 空态装配状态机（纯 JVM，无网络、无渲染、不读系统时钟）。
 *
 * 迁移口径：
 * - 无匹配：标题 / 正文取 noMatch 文案键，不可重试；建议池为空时回退「试试书源」。
 * - 加载失败：标题 / 正文取 loadFailed 文案键，可重试；建议池为空时回退「重试」。
 * - 建议池非空直接挂载；为空记一帧降级面板并保留内置建议动作标识。
 * - [BlankEvent.Failure] 进入 Failed，携带原因码，后续正常判定可恢复。
 */
class SettingblankHost {

    private var panel: BlankPanel = baselinePanel()
    private var degraded: Boolean = false
    private var failed: Boolean = false
    private var failureCode: String = ""
    private var state: BlankHostState = BlankHostState.Empty(
        BlankState(baselinePanel(), 0),
    )
    private val recorder = SettingblankStatsRecorder()

    /** 投递一个空态事件，返回迁移回执。 */
    fun accept(event: BlankEvent): BlankResult {
        recorder.recordEvent()
        return when (event) {
            is BlankEvent.Assess -> onAssess(event.kind, event.advicePool, event.nowMs)
            is BlankEvent.Retry -> onRetry()
            is BlankEvent.Dismiss -> onDismiss()
            is BlankEvent.Failure -> onFailure(event.reasonCode)
            is BlankEvent.Reset -> onReset()
        }
    }

    /** 当前状态只读副本。 */
    fun state(): BlankHostState = state

    /** 当前宿主显式状态。 */
    fun stage(): BlankStage = when (state) {
        is BlankHostState.Ready -> BlankStage.Ready
        is BlankHostState.Degraded -> BlankStage.Degraded
        is BlankHostState.Empty -> BlankStage.Empty
        is BlankHostState.Failed -> BlankStage.Failed
    }

    /** 当前累计统计只读快照。 */
    fun stats(): SettingblankStats = recorder.snapshot()

    private fun onAssess(kind: BlankKind, pool: List<BlankAdvice>, nowMs: Long): BlankResult {
        if (nowMs < 0) {
            recorder.recordRejected()
            return BlankResult(state, BlankMark.INVALID, "negativeNow")
        }
        failed = false
        failureCode = ""
        val advice = if (pool.isEmpty()) fallbackAdvice(kind) else pool
        degraded = pool.isEmpty()
        panel = assemble(kind, advice)
        recorder.recordPanelAssembled()
        if (degraded) {
            recorder.recordDegraded()
        }
        for (item in advice) {
            recorder.recordAdvice()
        }
        if (panel.retryable) {
            recorder.recordRetryOffered()
        }
        rebuild()
        return BlankResult(state, BlankMark.OK, "")
    }

    private fun onRetry(): BlankResult {
        if (!panel.retryable) {
            recorder.recordRejected()
            return BlankResult(state, BlankMark.INVALID, "notRetryable")
        }
        recorder.recordRetry()
        return BlankResult(state, BlankMark.OK, "")
    }

    private fun onDismiss(): BlankResult {
        panel = baselinePanel()
        degraded = false
        failed = false
        failureCode = ""
        rebuild()
        return BlankResult(state, BlankMark.OK, "")
    }

    private fun onFailure(reasonCode: String): BlankResult {
        failed = true
        failureCode = reasonCode.trim()
        rebuild()
        return BlankResult(state, BlankMark.OK, "")
    }

    private fun onReset(): BlankResult {
        panel = baselinePanel()
        degraded = false
        failed = false
        failureCode = ""
        rebuild()
        return BlankResult(state, BlankMark.OK, "")
    }

    private fun assemble(kind: BlankKind, advice: List<BlankAdvice>): BlankPanel = when (kind) {
        BlankKind.NO_MATCH -> BlankPanel(
            kind = kind,
            titleKey = "blank.noMatch.title",
            bodyKey = "blank.noMatch.body",
            advice = advice,
            retryable = false,
        )
        BlankKind.LOAD_FAILED -> BlankPanel(
            kind = kind,
            titleKey = "blank.loadFailed.title",
            bodyKey = "blank.loadFailed.body",
            advice = advice,
            retryable = true,
        )
    }

    private fun fallbackAdvice(kind: BlankKind): List<BlankAdvice> = when (kind) {
        BlankKind.NO_MATCH -> listOf(BlankAdvice("openBookSource", "试试书源"))
        BlankKind.LOAD_FAILED -> listOf(BlankAdvice("retry", "重试"))
    }

    private fun baselinePanel(): BlankPanel = BlankPanel(
        kind = BlankKind.NO_MATCH,
        titleKey = "",
        bodyKey = "",
        advice = emptyList(),
        retryable = false,
    )

    private fun rebuild() {
        val snapshot = BlankState(panel, panel.advice.size)
        val next = when {
            failed -> BlankHostState.Failed(failureCode, snapshot)
            panel.titleKey.isEmpty() -> BlankHostState.Empty(snapshot)
            degraded -> BlankHostState.Degraded(
                snapshot,
                panel.advice.map { it.actionKey },
            )
            else -> BlankHostState.Ready(snapshot)
        }
        state = next
    }
}
