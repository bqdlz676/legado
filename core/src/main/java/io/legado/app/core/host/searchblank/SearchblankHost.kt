package io.legado.app.core.host.searchblank

import io.legado.app.core.host.searchblank.BlankCopy
import io.legado.app.core.host.searchblank.BlankEvent
import io.legado.app.core.host.searchblank.BlankScenario
import io.legado.app.core.host.searchblank.BlankStage
import io.legado.app.core.host.searchblank.BlankState
import io.legado.app.core.host.searchblank.SearchblankStats
import io.legado.app.core.host.searchblank.SearchblankStatsRecorder

/** 重试次数达到该阈值后，空态降级为弱引导：仍给文案，但重试入口弱化。 */
private const val RETRY_DEGRADED: Int = 3

/**
 * 空态显式四态：Ready / Degraded / Empty / Failed。
 *
 * 为什么不用 null 或空列表代替状态：首次空态、多次重试后的弱引导、空闲未上报、
 * 未知场景码是四种交互分流，视觉层必须按态区分。
 */
sealed interface BlankHostState {

    /** 场景文案齐备，重试入口正常。 */
    data class Ready(
        val snapshot: BlankState,
    ) : BlankHostState

    /** 重试次数达到阈值；[attempts] 为累计重试次数，重试入口弱化。 */
    data class Degraded(
        val snapshot: BlankState,
        val attempts: Int,
    ) : BlankHostState

    /** 空闲态：尚未上报场景，无文案可装配。 */
    data class Empty(
        val snapshot: BlankState,
    ) : BlankHostState

    /** 未知场景码：携带可读原因码，等待下一次合法回执恢复。 */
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

/** 宿主显式状态枚举，供视觉层按态分流；与 [BlankHostState] 一一对应。 */
enum class BlankStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 搜索空结果装配状态机（纯 JVM，无网络、无渲染、不读系统时钟）。
 *
 * 迁移口径：
 * - [BlankEvent.Report] 按场景映射固定文案键与重试建议；同场景重复上报重置重试计数。
 * - [BlankEvent.ReportRaw] 识别登记码；未登记码进入 Failed 并计 rejected。
 * - [BlankEvent.Retry] 在空闲态或不可重试场景被拦截；次数达 [RETRY_DEGRADED] 落 Degraded。
 * - [BlankEvent.Dismiss] 回到空闲态；[BlankEvent.Reset] 复位且统计不清零。
 */
class SearchblankHost {

    private var scenarioCode: String = ""
    private var copyKey: String = ""
    private var retryKey: String = ""
    private var retryable: Boolean = false
    private var attempts: Int = 0
    private var nowMs: Long = 0L
    private var failed: Boolean = false
    private var failureCode: String = ""
    private var state: BlankHostState = BlankHostState.Empty(
        BlankState("", "", "", retryable = false, attemptCount = 0, nowMs = 0L),
    )
    private val recorder = SearchblankStatsRecorder()

    /** 投递一个空态事件，返回迁移回执。 */
    fun accept(event: BlankEvent): BlankResult {
        recorder.recordEvent()
        return when (event) {
            is BlankEvent.Report -> onReport(event.scenario, event.nowMs)
            is BlankEvent.ReportRaw -> onReportRaw(event.code, event.nowMs)
            is BlankEvent.Retry -> onRetry()
            is BlankEvent.Dismiss -> onDismiss()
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
    fun stats(): SearchblankStats = recorder.snapshot()

    private fun onReport(scenario: BlankScenario, nowMsIn: Long): BlankResult {
        val copy = copyFor(scenario)
        scenarioCode = codeFor(scenario)
        copyKey = copy.copyKey
        retryKey = copy.retryKey
        retryable = copy.retryable
        attempts = 0
        this.nowMs = nowMsIn
        failed = false
        failureCode = ""
        recordScenario(scenario)
        rebuild()
        return BlankResult(state, BlankMark.OK, "")
    }

    private fun onReportRaw(code: String, nowMs: Long): BlankResult {
        val normalized = code.trim()
        val scenario = when (normalized) {
            "no_result" -> BlankScenario.NoResult
            "offline" -> BlankScenario.Offline
            "timeout" -> BlankScenario.Timeout
            else -> null
        }
        if (scenario == null) {
            recorder.recordRejected()
            failed = true
            failureCode = normalized
            rebuild()
            return BlankResult(state, BlankMark.INVALID, "unknownScenario")
        }
        return onReport(scenario, nowMs)
    }

    private fun onRetry(): BlankResult {
        if (scenarioCode.isEmpty() || !retryable) {
            recorder.recordRejected()
            return BlankResult(state, BlankMark.INVALID, "retryNotAllowed")
        }
        attempts++
        recorder.recordRetry()
        rebuild()
        return BlankResult(state, BlankMark.OK, "")
    }

    private fun onDismiss(): BlankResult {
        scenarioCode = ""
        copyKey = ""
        retryKey = ""
        retryable = false
        attempts = 0
        failed = false
        failureCode = ""
        rebuild()
        return BlankResult(state, BlankMark.OK, "")
    }

    private fun onReset(): BlankResult {
        scenarioCode = ""
        copyKey = ""
        retryKey = ""
        retryable = false
        attempts = 0
        failed = false
        failureCode = ""
        rebuild()
        return BlankResult(state, BlankMark.OK, "")
    }

    private fun copyFor(scenario: BlankScenario): BlankCopy = when (scenario) {
        BlankScenario.NoResult -> BlankCopy(
            copyKey = "search.blank.no_result",
            retryKey = "search.blank.retry.edit_keyword",
            retryable = true,
        )
        BlankScenario.Offline -> BlankCopy(
            copyKey = "search.blank.offline",
            retryKey = "search.blank.retry.check_network",
            retryable = true,
        )
        BlankScenario.Timeout -> BlankCopy(
            copyKey = "search.blank.timeout",
            retryKey = "search.blank.retry.again",
            retryable = true,
        )
    }

    private fun codeFor(scenario: BlankScenario): String = when (scenario) {
        BlankScenario.NoResult -> "no_result"
        BlankScenario.Offline -> "offline"
        BlankScenario.Timeout -> "timeout"
    }

    private fun recordScenario(scenario: BlankScenario) {
        when (scenario) {
            BlankScenario.NoResult -> recorder.recordNoResult()
            BlankScenario.Offline -> recorder.recordOffline()
            BlankScenario.Timeout -> recorder.recordTimeout()
        }
    }

    private fun rebuild() {
        val snapshot = BlankState(scenarioCode, copyKey, retryKey, retryable, attempts, nowMs)
        val next = when {
            failed -> BlankHostState.Failed(failureCode, snapshot)
            scenarioCode.isEmpty() -> BlankHostState.Empty(snapshot)
            attempts >= RETRY_DEGRADED -> BlankHostState.Degraded(snapshot, attempts)
            else -> BlankHostState.Ready(snapshot)
        }
        state = next
    }
}
